package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.dao.AvisDaoJdbc;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;

import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class AvisService {
    private final ConnexionProvider connexions;
    private final AvisDaoJdbc avis = new AvisDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();

    public AvisService(ConnexionProvider connexions) {
        this.connexions = connexions;
    }

    public void laisser(Utilisateur client, long ligneCommandeId, int note, String commentaire) {
        BoutiqueService.exigerRole(client, RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
        if (note < 1 || note > 5) throw new ErreurMetierException("La note doit etre comprise entre 1 et 5.");
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, client.id(), RoleUtilisateur.CLIENT, RoleUtilisateur.VENDEUR);
            avis.creer(cx, client.id(), ligneCommandeId, note, commentaire);
            return null;
        });
    }
}
