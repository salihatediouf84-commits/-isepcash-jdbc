package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.AdresseDaoJdbc;
import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.modele.Adresse;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;

import java.util.List;

import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class AdresseService {
    private final ConnexionProvider connexions;
    private final AdresseDaoJdbc adresses = new AdresseDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();

    public AdresseService(ConnexionProvider connexions) {
        this.connexions = connexions;
    }

    public long ajouter(Utilisateur utilisateur, String libelle, String ligne1,
                        String ville, String codePostal, boolean parDefaut) {
        BoutiqueService.exigerRole(utilisateur, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        if (libelle == null || libelle.isBlank() || ligne1 == null || ligne1.isBlank()
                || ville == null || ville.isBlank()) {
            throw new ErreurMetierException("Libelle, adresse et ville sont obligatoires.");
        }
        return executer(connexions, cx -> {
            autorisations.exigerRole(cx, utilisateur.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            return adresses.ajouter(cx, utilisateur.id(), libelle.trim(), ligne1.trim(),
                    ville.trim(), codePostal == null ? null : codePostal.trim(), parDefaut);
        });
    }

    public void definirParDefaut(Utilisateur utilisateur, long adresseId) {
        BoutiqueService.exigerRole(utilisateur, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, utilisateur.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            adresses.definirParDefaut(cx, utilisateur.id(), adresseId);
            return null;
        });
    }

    public List<Adresse> lister(Utilisateur utilisateur) {
        BoutiqueService.exigerRole(utilisateur, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        try (var cx = connexions.ouvrir()) {
            autorisations.exigerRole(cx, utilisateur.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            return adresses.lister(cx, utilisateur.id());
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("Lecture des adresses impossible.", ex);
        }
    }
}
