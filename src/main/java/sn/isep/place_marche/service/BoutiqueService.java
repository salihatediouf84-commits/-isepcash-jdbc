package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.BoutiqueDaoJdbc;
import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.StatutBoutique;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;

import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class BoutiqueService {
    private final ConnexionProvider connexions;
    private final BoutiqueDaoJdbc boutiques = new BoutiqueDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();

    public BoutiqueService(ConnexionProvider connexions) {
        this.connexions = connexions;
    }

    public long demanderOuverture(Utilisateur acteur, String nom, String description, String reversement) {
        exigerRole(acteur, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        if (nom == null || nom.isBlank() || reversement == null || reversement.isBlank()) {
            throw new ErreurMetierException("Nom et coordonnees de reversement obligatoires.");
        }
        return executer(connexions, cx -> {
            autorisations.exigerRole(cx, acteur.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            long id = boutiques.creerEnAttente(cx, acteur.id(), nom.trim(),
                    description == null ? "" : description.trim(), reversement.trim());
            boutiques.marquerVendeur(cx, acteur.id());
            return id;
        });
    }

    public void moderer(Utilisateur admin, long boutiqueId, StatutBoutique statut) {
        exigerRole(admin, RoleUtilisateur.ADMIN);
        if (statut == StatutBoutique.EN_ATTENTE) {
            throw new ErreurMetierException("Le statut EN_ATTENTE ne peut pas etre applique par moderation.");
        }
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, admin.id(), RoleUtilisateur.ADMIN);
            if (boutiques.modifierStatut(cx, boutiqueId, statut) != 1) {
                throw new ErreurMetierException("Boutique introuvable.");
            }
            if (statut == StatutBoutique.SUSPENDUE) {
                boutiques.desactiverOffres(cx, boutiqueId);
            }
            return null;
        });
    }

    static void exigerRole(Utilisateur acteur, RoleUtilisateur... roles) {
        if (acteur == null) throw new ErreurMetierException("Connexion requise.");
        for (RoleUtilisateur role : roles) {
            if (acteur.role() == role) return;
        }
        throw new ErreurMetierException("Action non autorisee pour ce role.");
    }
}
