package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.dao.CommandeDaoJdbc;
import sn.isep.place_marche.dao.PaiementDaoJdbc;
import sn.isep.place_marche.dao.StockDaoJdbc;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.ResultatPaiement;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.StatutPaiement;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;

import java.time.LocalDateTime;

import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class PaiementService {
    private final ConnexionProvider connexions;
    private final PasserellePaiement passerelle;
    private final CommandeDaoJdbc commandes = new CommandeDaoJdbc();
    private final PaiementDaoJdbc paiements = new PaiementDaoJdbc();
    private final StockDaoJdbc stock = new StockDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();
    private final CommandeService serviceCommandes;

    public PaiementService(ConnexionProvider connexions, PasserellePaiement passerelle) {
        this.connexions = connexions;
        this.passerelle = passerelle;
        this.serviceCommandes = new CommandeService(connexions);
    }

    public ResultatPaiement payer(Utilisateur client, long commandeId) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        CommandeDaoJdbc.InfoPaiement commande = lireCommande(client, commandeId);
        validerCommandePayable(commande, client.id());
        ResultatPaiement resultat = passerelle.initier(commande.numero(), commande.montant());
        if (resultat.statut() != StatutPaiement.ACCEPTE) {
            enregistrerRefus(client, commandeId, resultat);
            return resultat;
        }
        ResultatPaiement verifie = passerelle.verifier(resultat.transactionId());
        if (verifie.statut() != StatutPaiement.ACCEPTE) {
            enregistrerRefus(client, commandeId, verifie);
            return verifie;
        }
        if (verifie.montant() == null
                || verifie.montant().compareTo(commande.montant()) != 0
                || !commande.numero().equals(verifie.reference())) {
            if (verifie.montant() != null) {
                ResultatPaiement remboursement = passerelle.rembourser(
                        verifie.transactionId(), verifie.montant());
                if (remboursement.statut() != StatutPaiement.REMBOURSE) {
                    throw new ErreurMetierException(
                            "Paiement incoherent accepte; la passerelle n'a pas confirme le remboursement.");
                }
            }
            throw new ErreurMetierException(
                    "Le paiement accepte ne correspond pas au montant ou a la reference de la commande.");
        }
        try {
            confirmer(client, commandeId, verifie);
            return verifie;
        } catch (RuntimeException ex) {
            try {
                passerelle.rembourser(verifie.transactionId(), verifie.montant());
            } catch (RuntimeException remboursementErreur) {
                ex.addSuppressed(remboursementErreur);
            }
            throw ex;
        }
    }

    public void confirmer(Utilisateur client, long commandeId, String transactionId) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        ResultatPaiement verifie = passerelle.verifier(transactionId);
        if (verifie.statut() != StatutPaiement.ACCEPTE) {
            throw new ErreurMetierException("La passerelle ne confirme pas le paiement.");
        }
        confirmer(client, commandeId, verifie);
    }

    private void confirmer(Utilisateur client, long commandeId, ResultatPaiement resultat) {
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            CommandeDaoJdbc.EtatCommande verrou = commandes.verrouiller(cx, commandeId);
            if (verrou.clientId() != client.id()) {
                throw new ErreurMetierException("Cette commande ne vous appartient pas.");
            }
            PaiementDaoJdbc.TransactionPaiement dejaVu =
                    paiements.trouverTransaction(cx, resultat.transactionId());
            if (dejaVu != null) {
                if (dejaVu.commandeId() != commandeId) {
                    throw new ErreurMetierException("Transaction deja associee a une autre commande.");
                }
                if (dejaVu.statut() == StatutPaiement.ACCEPTE) return null;
                throw new ErreurMetierException("Cette transaction a deja ete traitee.");
            }
            CommandeDaoJdbc.InfoPaiement info = commandes.infoPaiement(cx, commandeId);
            validerCommandePayable(info, client.id());
            if (!info.numero().equals(resultat.reference())) {
                throw new ErreurMetierException("La transaction ne correspond pas a cette commande.");
            }
            if (!"EN_ATTENTE_PAIEMENT".equals(verrou.statut())) {
                throw new ErreurMetierException("La commande n'est plus en attente de paiement.");
            }
            if (resultat.montant() == null || info.montant().compareTo(resultat.montant()) != 0) {
                throw new ErreurMetierException("Le montant confirme ne correspond pas au total commande.");
            }
            var lignes = commandes.lignesReservees(cx, commandeId);
            if (lignes.isEmpty() || lignes.stream().anyMatch(
                    ligne -> !"EN_ATTENTE".equals(ligne.statutSousCommande()))) {
                throw new ErreurMetierException("Les sous-commandes ne sont pas dans un etat payable.");
            }
            paiements.enregistrer(cx, commandeId, resultat.transactionId(),
                    resultat.montant(), StatutPaiement.ACCEPTE);
            for (CommandeDaoJdbc.LigneCommandeReservee ligne : lignes) {
                stock.finaliserVente(cx, ligne.offreId(), ligne.quantite(),
                        "paiement:" + resultat.transactionId());
            }
            commandes.changerStatut(cx, commandeId, "PAYEE");
            commandes.marquerSousCommandes(cx, commandeId, "PAYEE");
            return null;
        });
    }

    public void annuler(Utilisateur client, long commandeId) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        CommandeDaoJdbc.InfoPaiement info = lireCommande(client, commandeId);
        if ("EN_ATTENTE_PAIEMENT".equals(info.statut())) {
            serviceCommandes.annuler(client, commandeId);
            return;
        }
        if ("ANNULEE".equals(info.statut())) return;
        if (!"PAYEE".equals(info.statut()) && !"REMBOURSEMENT_EN_COURS".equals(info.statut())) {
            throw new ErreurMetierException("La commande ne peut pas etre annulee dans son etat actuel.");
        }
        PaiementDaoJdbc.TransactionPaiement transaction = executer(connexions, cx -> {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            CommandeDaoJdbc.EtatCommande verrou = commandes.verrouiller(cx, commandeId);
            if (verrou.clientId() != client.id()) {
                throw new ErreurMetierException("Cette commande ne vous appartient pas.");
            }
            if ("ANNULEE".equals(verrou.statut())) return null;
            if (!"PAYEE".equals(verrou.statut())
                    && !"REMBOURSEMENT_EN_COURS".equals(verrou.statut())) {
                throw new ErreurMetierException("La commande ne peut pas etre annulee.");
            }
            verifierAucuneExpeditionEnCours(cx, commandeId);
            PaiementDaoJdbc.TransactionPaiement paiement = paiements.paiementAccepte(cx, commandeId);
            if ("PAYEE".equals(verrou.statut())) {
                commandes.changerStatut(cx, commandeId, "REMBOURSEMENT_EN_COURS");
            }
            return paiement;
        });
        if (transaction == null) return;

        try {
            ResultatPaiement remboursement = passerelle.rembourser(
                    transaction.transactionId(), transaction.montant());
            if (remboursement.statut() != StatutPaiement.REMBOURSE) {
                throw new ErreurMetierException("La passerelle n'a pas confirme le remboursement.");
            }
        } catch (RuntimeException ex) {
            try {
                executer(connexions, cx -> {
                    CommandeDaoJdbc.EtatCommande etat = commandes.verrouiller(cx, commandeId);
                    if ("REMBOURSEMENT_EN_COURS".equals(etat.statut())) {
                        commandes.changerStatut(cx, commandeId, "PAYEE");
                    }
                    return null;
                });
            } catch (RuntimeException restaurationErreur) {
                ex.addSuppressed(restaurationErreur);
            }
            throw ex;
        }

        executer(connexions, cx -> {
            CommandeDaoJdbc.EtatCommande etat = commandes.verrouiller(cx, commandeId);
            if ("ANNULEE".equals(etat.statut())) return null;
            if (!"REMBOURSEMENT_EN_COURS".equals(etat.statut())) {
                throw new ErreurMetierException("Etat inattendu pendant la finalisation du remboursement.");
            }
            verifierAucuneExpeditionEnCours(cx, commandeId);
            paiements.marquerRembourse(cx, transaction.id());
            for (CommandeDaoJdbc.LigneCommandeReservee ligne : commandes.lignesReservees(cx, commandeId)) {
                stock.restaurerVente(cx, ligne.offreId(), ligne.quantite(),
                        "remboursement:" + transaction.transactionId());
            }
            commandes.changerStatut(cx, commandeId, "ANNULEE");
            commandes.annulerSousCommandes(cx, commandeId);
            return null;
        });
    }

    private void enregistrerRefus(Utilisateur client, long commandeId, ResultatPaiement resultat) {
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            CommandeDaoJdbc.EtatCommande verrou = commandes.verrouiller(cx, commandeId);
            if (verrou.clientId() != client.id()
                    || !"EN_ATTENTE_PAIEMENT".equals(verrou.statut())) {
                throw new ErreurMetierException("La commande n'est plus payable.");
            }
            PaiementDaoJdbc.TransactionPaiement dejaVu =
                    paiements.trouverTransaction(cx, resultat.transactionId());
            if (dejaVu == null) {
                paiements.enregistrer(cx, commandeId, resultat.transactionId(),
                        resultat.montant(), StatutPaiement.REFUSE);
            } else if (dejaVu.commandeId() != commandeId) {
                throw new ErreurMetierException("Transaction deja associee a une autre commande.");
            }
            return null;
        });
    }

    private CommandeDaoJdbc.InfoPaiement lireCommande(Utilisateur client, long commandeId) {
        try (var cx = connexions.ouvrir()) {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            CommandeDaoJdbc.InfoPaiement info = commandes.infoPaiement(cx, commandeId);
            if (info.clientId() != client.id()) {
                throw new ErreurMetierException("Cette commande ne vous appartient pas.");
            }
            return info;
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("Lecture du paiement impossible.", ex);
        }
    }

    private void validerCommandePayable(CommandeDaoJdbc.InfoPaiement commande, long clientId) {
        if (commande.clientId() != clientId) {
            throw new ErreurMetierException("Cette commande ne vous appartient pas.");
        }
        if (!"EN_ATTENTE_PAIEMENT".equals(commande.statut())) {
            throw new ErreurMetierException("La commande n'est pas en attente de paiement.");
        }
        if (!commande.expireLe().isAfter(LocalDateTime.now())) {
            throw new ErreurMetierException("Le delai de paiement de la commande est expire.");
        }
    }

    private void verifierAucuneExpeditionEnCours(java.sql.Connection cx, long commandeId)
            throws java.sql.SQLException {
        if (commandes.lignesReservees(cx, commandeId).stream().anyMatch(ligne ->
                "EXPEDIEE".equals(ligne.statutSousCommande())
                        || "LIVREE".equals(ligne.statutSousCommande()))) {
            throw new ErreurMetierException("Une sous-commande est deja expediee.");
        }
    }
}
