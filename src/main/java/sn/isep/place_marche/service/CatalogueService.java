package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.dao.BoutiqueDaoJdbc;
import sn.isep.place_marche.dao.CatalogueDaoJdbc;
import sn.isep.place_marche.modele.EtatOffre;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;

import java.math.BigDecimal;
import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class CatalogueService {
    private final ConnexionProvider connexions;
    private final CatalogueDaoJdbc catalogue = new CatalogueDaoJdbc();
    private final BoutiqueDaoJdbc boutiques = new BoutiqueDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();

    public CatalogueService(ConnexionProvider connexions) {
        this.connexions = connexions;
    }

    public long creerCategorie(Utilisateur acteur, String nom, Long parentId) {
        BoutiqueService.exigerRole(acteur, RoleUtilisateur.ADMIN);
        exigerTexte(nom, "Le nom de categorie");
        return executer(connexions, cx -> {
            autorisations.exigerRole(cx, acteur.id(), RoleUtilisateur.ADMIN);
            return catalogue.creerCategorie(cx, nom.trim(), parentId);
        });
    }

    public long creerProduit(Utilisateur acteur, long categorieId, String nom,
                             String description, String marque) {
        BoutiqueService.exigerRole(acteur, RoleUtilisateur.ADMIN);
        exigerTexte(nom, "Le nom du produit");
        return executer(connexions, cx -> {
            autorisations.exigerRole(cx, acteur.id(), RoleUtilisateur.ADMIN);
            return catalogue.creerProduit(cx, categorieId, nom.trim(), description, marque);
        });
    }

    public long publierOffre(Utilisateur vendeur, long produitId, long boutiqueId,
                             BigDecimal prix, int stock, int seuil, EtatOffre etat) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        if (prix == null || prix.signum() < 0 || stock < 0 || seuil < 0 || etat == null) {
            throw new ErreurMetierException("Prix, stock, seuil ou etat invalide.");
        }
        return executer(connexions, cx -> {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            if (boutiques.vendeurDeBoutique(cx, boutiqueId) != vendeur.id()) {
                throw new ErreurMetierException("Cette boutique ne vous appartient pas.");
            }
            return catalogue.creerOffre(cx, produitId, boutiqueId, prix, stock, seuil, etat);
        });
    }

    public void definirOffreActive(Utilisateur vendeur, long offreId, long boutiqueId, boolean active) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            if (boutiques.vendeurDeBoutique(cx, boutiqueId) != vendeur.id()
                    || catalogue.activer(cx, offreId, boutiqueId, active) != 1) {
                throw new ErreurMetierException("Offre inconnue ou non autorisee.");
            }
            return null;
        });
    }

    private static void exigerTexte(String valeur, String champ) {
        if (valeur == null || valeur.isBlank()) throw new ErreurMetierException(champ + " est obligatoire.");
    }
}
