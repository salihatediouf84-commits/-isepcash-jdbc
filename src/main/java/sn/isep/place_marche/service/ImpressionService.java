package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.dao.DocumentDaoJdbc;
import sn.isep.place_marche.modele.DocumentCommercial;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.ui.ApercuImpression;
import sn.isep.place_marche.util.ConnexionProvider;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import java.time.LocalDate;
import java.util.concurrent.ExecutionException;

public class ImpressionService {
    private final ConnexionProvider connexions;
    private final DocumentDaoJdbc documents = new DocumentDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();

    public ImpressionService(ConnexionProvider connexions) {
        this.connexions = connexions;
    }

    public void previsualiserFacture(JFrame parent, Utilisateur client, long commandeId) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        afficher(parent, cx -> {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            return documents.facture(cx, client.id(), commandeId);
        });
    }

    public void previsualiserBonPreparation(JFrame parent, Utilisateur vendeur, long sousCommandeId) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        afficher(parent, cx -> {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            return documents.bonPreparation(cx, vendeur.id(), sousCommandeId);
        });
    }

    public void previsualiserEtiquette(JFrame parent, Utilisateur vendeur, long expeditionId) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        afficher(parent, cx -> {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            return documents.etiquette(cx, vendeur.id(), expeditionId);
        });
    }

    public void previsualiserReleve(JFrame parent, Utilisateur vendeur, LocalDate debut, LocalDate fin) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        if (debut == null || fin == null || fin.isBefore(debut)) {
            throw new ErreurMetierException("Periode de releve invalide.");
        }
        afficher(parent, cx -> {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            return documents.releve(cx, vendeur.id(), debut, fin);
        });
    }

    private void afficher(JFrame parent, LectureDocument lecture) {
        new SwingWorker<DocumentCommercial, Void>() {
            @Override
            protected DocumentCommercial doInBackground() throws Exception {
                try (var cx = connexions.ouvrir()) {
                    return lecture.lire(cx);
                }
            }

            @Override
            protected void done() {
                try {
                    ApercuImpression.afficher(parent, get());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    JOptionPane.showMessageDialog(parent, "Chargement du document interrompu.");
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    JOptionPane.showMessageDialog(parent,
                            "Chargement du document impossible : " + cause.getMessage(),
                            "Erreur", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    @FunctionalInterface
    private interface LectureDocument {
        DocumentCommercial lire(java.sql.Connection cx) throws java.sql.SQLException;
    }
}
