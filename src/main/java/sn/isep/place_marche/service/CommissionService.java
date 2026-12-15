package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.dao.CommissionDaoJdbc;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.ReleveVendeur;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;

import java.math.BigDecimal;
import java.time.LocalDate;

import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class CommissionService {
    private final ConnexionProvider connexions;
    private final CommissionDaoJdbc commissions = new CommissionDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();

    public CommissionService(ConnexionProvider connexions) {
        this.connexions = connexions;
    }

    public void definirTauxDefaut(Utilisateur admin, BigDecimal taux) {
        BoutiqueService.exigerRole(admin, RoleUtilisateur.ADMIN);
        validerTaux(taux);
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, admin.id(), RoleUtilisateur.ADMIN);
            commissions.definirTauxDefaut(cx, taux);
            return null;
        });
    }

    public void definirTauxBoutique(Utilisateur admin, long boutiqueId, BigDecimal taux) {
        BoutiqueService.exigerRole(admin, RoleUtilisateur.ADMIN);
        validerCible(boutiqueId, taux);
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, admin.id(), RoleUtilisateur.ADMIN);
            commissions.definirTauxBoutique(cx, boutiqueId, taux);
            return null;
        });
    }

    public void definirTauxCategorie(Utilisateur admin, long categorieId, BigDecimal taux) {
        BoutiqueService.exigerRole(admin, RoleUtilisateur.ADMIN);
        validerCible(categorieId, taux);
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, admin.id(), RoleUtilisateur.ADMIN);
            commissions.definirTauxCategorie(cx, categorieId, taux);
            return null;
        });
    }

    public ReleveVendeur releve(Utilisateur vendeur, LocalDate debut, LocalDate fin) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        if (debut == null || fin == null || fin.isBefore(debut)) {
            throw new ErreurMetierException("Periode de releve invalide.");
        }
        try (var cx = connexions.ouvrir()) {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            return commissions.releveVendeur(cx, vendeur.id(), debut, fin);
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("Calcul du releve vendeur impossible.", ex);
        }
    }

    private static void validerCible(long id, BigDecimal taux) {
        if (id < 1) throw new ErreurMetierException("Identifiant de cible invalide.");
        validerTaux(taux);
    }

    private static void validerTaux(BigDecimal taux) {
        if (taux == null || taux.signum() < 0 || taux.compareTo(BigDecimal.ONE) > 0) {
            throw new ErreurMetierException("Le taux de commission doit etre compris entre 0 et 1.");
        }
    }
}
