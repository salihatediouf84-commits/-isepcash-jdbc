package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.dao.ExpeditionDaoJdbc;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.EvenementLivraison;
import sn.isep.place_marche.modele.ExpeditionResume;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;

import java.util.List;

import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class ExpeditionService {
    private final ConnexionProvider connexions;
    private final ExpeditionDaoJdbc expeditions = new ExpeditionDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();
    private final Transporteur transporteur;

    public ExpeditionService(ConnexionProvider connexions, Transporteur transporteur) {
        this.connexions = connexions;
        this.transporteur = transporteur;
    }

    public void preparer(Utilisateur vendeur, long sousCommandeId) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            expeditions.preparer(cx, vendeur.id(), sousCommandeId);
            return null;
        });
    }

    public ExpeditionResume expedier(Utilisateur vendeur, long sousCommandeId, String nomTransporteur) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        if (nomTransporteur == null || nomTransporteur.isBlank()) {
            throw new ErreurMetierException("Le transporteur est obligatoire.");
        }
        return executer(connexions, cx -> {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            return expeditions.creer(cx, vendeur.id(), sousCommandeId, nomTransporteur.trim());
        });
    }

    public EvenementLivraison simulerProchaineMiseAJour(Utilisateur vendeur, long expeditionId) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        ExpeditionResume expedition;
        try (var cx = connexions.ouvrir()) {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            expedition = expeditions.trouverPourVendeur(cx, vendeur.id(), expeditionId);
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("Lecture de l'expedition impossible.", ex);
        }
        EvenementLivraison evenement = transporteur.prochainEvenement(expedition.numeroSuivi());
        return executer(connexions, cx -> {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            expeditions.trouverPourVendeur(cx, vendeur.id(), expeditionId);
            return expeditions.ajouterProchainEvenement(cx, expeditionId, evenement);
        });
    }

    public List<ExpeditionResume> colisClient(Utilisateur client) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        try (var cx = connexions.ouvrir()) {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            return expeditions.expeditionsClient(cx, client.id());
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("Lecture des colis impossible.", ex);
        }
    }

    public List<EvenementLivraison> historiqueClient(Utilisateur client, long expeditionId) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        try (var cx = connexions.ouvrir()) {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            return expeditions.historique(cx, client.id(), expeditionId);
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("Lecture du suivi impossible.", ex);
        }
    }
}
