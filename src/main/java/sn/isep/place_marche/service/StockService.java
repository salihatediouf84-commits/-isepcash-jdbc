package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.StockDaoJdbc;
import sn.isep.place_marche.dao.AutorisationDaoJdbc;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;

import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class StockService {
    private final ConnexionProvider connexions;
    private final StockDaoJdbc stock = new StockDaoJdbc();
    private final AutorisationDaoJdbc autorisations = new AutorisationDaoJdbc();

    public StockService(ConnexionProvider connexions) {
        this.connexions = connexions;
    }

    public void ajuster(Utilisateur vendeur, long offreId, int nouveauStock) {
        BoutiqueService.exigerRole(vendeur, RoleUtilisateur.VENDEUR);
        if (nouveauStock < 0) throw new ErreurMetierException("Le stock ne peut pas etre negatif.");
        executer(connexions, cx -> {
            autorisations.exigerRole(cx, vendeur.id(), RoleUtilisateur.VENDEUR);
            stock.ajuster(cx, offreId, vendeur.id(), nouveauStock);
            return null;
        });
    }
}
