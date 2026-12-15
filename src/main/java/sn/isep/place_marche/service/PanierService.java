package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.PanierDaoJdbc;
import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.modele.LignePanier;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;

import java.util.List;

import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class PanierService {
    private final ConnexionProvider connexions;
    private final PanierDaoJdbc paniers = new PanierDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();

    public PanierService(ConnexionProvider connexions) {
        this.connexions = connexions;
    }

    public void ajouter(Utilisateur client, long offreId, int quantite) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            paniers.ajouter(cx, client.id(), offreId, quantite);
            return null;
        });
    }

    public void modifier(Utilisateur client, long offreId, int quantite) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            paniers.modifier(cx, client.id(), offreId, quantite);
            return null;
        });
    }

    public void retirer(Utilisateur client, long offreId) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            paniers.retirer(cx, client.id(), offreId);
            return null;
        });
    }

    public List<LignePanier> consulter(Utilisateur client) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        try (var cx = connexions.ouvrir()) {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            return paniers.lister(cx, client.id());
        } catch (java.sql.SQLException ex) {
            throw new sn.isep.place_marche.modele.ErreurMetierException("Lecture du panier impossible.", ex);
        }
    }
}
