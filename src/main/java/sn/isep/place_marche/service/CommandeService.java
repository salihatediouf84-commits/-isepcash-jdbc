package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.CommandeDaoJdbc;
import sn.isep.place_marche.dao.CommissionDaoJdbc;
import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.dao.PanierDaoJdbc;
import sn.isep.place_marche.dao.StockDaoJdbc;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.LigneAchat;
import sn.isep.place_marche.modele.LignePanier;
import sn.isep.place_marche.modele.CommandeResume;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.StockInsuffisantException;
import sn.isep.place_marche.modele.SousCommandeResume;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class CommandeService {
    private final ConnexionProvider connexions;
    private final PanierDaoJdbc paniers = new PanierDaoJdbc();
    private final StockDaoJdbc stock = new StockDaoJdbc();
    private final CommandeDaoJdbc commandes = new CommandeDaoJdbc();
    private final CommissionDaoJdbc commissions = new CommissionDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();

    public CommandeService(ConnexionProvider connexions) {
        this.connexions = connexions;
    }

    public long validerPanier(Utilisateur client, long adresseId) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        return executer(connexions, cx -> {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            List<LignePanier> lignes = paniers.lister(cx, client.id()).stream()
                    .sorted(Comparator.comparingLong(LignePanier::offreId)).toList();
            if (lignes.isEmpty()) throw new ErreurMetierException("Le panier est vide.");
            LocalDateTime maintenant = LocalDateTime.now();
            long commandeId = commandes.creer(cx, client.id(), adresseId, maintenant);
            Map<Long, Long> sousCommandes = new HashMap<>();
            for (LignePanier ligne : lignes) {
                StockDaoJdbc.OffreVerrouillee offre = stock.verrouiller(cx, ligne.offreId());
                if (offre.boutiqueId() != ligne.boutiqueId()
                        || !offre.active()
                        || !"VALIDEE".equals(offre.statutBoutique())
                        || offre.stockPhysique() - offre.stockReserve() < ligne.quantite()) {
                    throw new StockInsuffisantException(ligne.offreId());
                }
                var prix = commandes.prixVerrouille(cx, ligne.offreId());
                var taux = commissions.tauxApplicable(cx, ligne.offreId());
                stock.reserver(cx, ligne.offreId(), ligne.quantite(), "commande:" + commandeId);
                long sousCommandeId = sousCommandes.computeIfAbsent(ligne.boutiqueId(), boutiqueId -> {
                    try {
                        return commandes.creerSousCommande(cx, commandeId, boutiqueId);
                    } catch (java.sql.SQLException ex) {
                        throw new ErreurMetierException("Creation de sous-commande impossible.", ex);
                    }
                });
                commandes.ajouterLigne(cx, sousCommandeId,
                        new LigneAchat(ligne.offreId(), ligne.boutiqueId(), ligne.quantite(), prix, taux));
            }
            paniers.vider(cx, client.id());
            return commandeId;
        });
    }

    public void annuler(Utilisateur client, long commandeId) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            CommandeDaoJdbc.EtatCommande commande = commandes.verrouiller(cx, commandeId);
            if (commande.clientId() != client.id()) {
                throw new ErreurMetierException("Cette commande ne vous appartient pas.");
            }
            if (!"EN_ATTENTE_PAIEMENT".equals(commande.statut())) {
                throw new ErreurMetierException(
                        "A ce jalon, seule une commande en attente de paiement peut etre annulee.");
            }
            List<CommandeDaoJdbc.LigneCommandeReservee> lignes = commandes.lignesReservees(cx, commandeId);
            if (lignes.stream().anyMatch(l -> "EXPEDIEE".equals(l.statutSousCommande())
                    || "LIVREE".equals(l.statutSousCommande()))) {
                throw new ErreurMetierException("Une sous-commande est deja expediee.");
            }
            for (CommandeDaoJdbc.LigneCommandeReservee ligne : lignes) {
                stock.liberer(cx, ligne.offreId(), ligne.quantite(), "annulation:" + commandeId);
            }
            commandes.changerStatut(cx, commandeId, "ANNULEE");
            commandes.marquerSousCommandes(cx, commandeId, "ANNULEE");
            return null;
        });
    }

    public int expirerCommandesEnAttente() {
        List<Long> ids;
        try (var cx = connexions.ouvrir()) {
            ids = commandes.commandesExpirees(cx, LocalDateTime.now());
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("Recherche des commandes expirees impossible.", ex);
        }
        int expirees = 0;
        for (long id : ids) {
            boolean modifiee = executer(connexions, cx -> {
                CommandeDaoJdbc.EtatCommande commande = commandes.verrouiller(cx, id);
                if (!"EN_ATTENTE_PAIEMENT".equals(commande.statut())) return false;
                for (CommandeDaoJdbc.LigneCommandeReservee ligne : commandes.lignesReservees(cx, id)) {
                    stock.liberer(cx, ligne.offreId(), ligne.quantite(), "expiration:" + id);
                }
                commandes.changerStatut(cx, id, "EXPIREE");
                commandes.marquerSousCommandes(cx, id, "EXPIREE");
                return true;
            });
            if (modifiee) expirees++;
        }
        return expirees;
    }

    public List<CommandeResume> historiqueClient(Utilisateur client) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        try (var cx = connexions.ouvrir()) {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            return commandes.historiqueClient(cx, client.id());
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("Lecture de l'historique des commandes impossible.", ex);
        }
    }

    public List<SousCommandeResume> commandesDuVendeur(Utilisateur vendeur) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        try (var cx = connexions.ouvrir()) {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            return commandes.sousCommandesVendeur(cx, vendeur.id());
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("Lecture des sous-commandes impossible.", ex);
        }
    }
}
