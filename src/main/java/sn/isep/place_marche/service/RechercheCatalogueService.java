package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.RechercheCatalogueDaoJdbc;
import sn.isep.place_marche.modele.CritereRecherche;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.ResultatRecherche;
import sn.isep.place_marche.util.ConnexionProvider;

public class RechercheCatalogueService {
    private final ConnexionProvider connexions;
    private final RechercheCatalogueDaoJdbc recherche = new RechercheCatalogueDaoJdbc();

    public RechercheCatalogueService(ConnexionProvider connexions) {
        this.connexions = connexions;
    }

    public ResultatRecherche rechercher(CritereRecherche criteres) {
        if (criteres == null) throw new IllegalArgumentException("Les criteres de recherche sont requis.");
        try (var cx = connexions.ouvrir()) {
            return recherche.rechercher(cx, criteres);
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("La recherche catalogue a echoue.", ex);
        }
    }
}
