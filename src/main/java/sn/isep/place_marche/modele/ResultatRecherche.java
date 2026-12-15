package sn.isep.place_marche.modele;

import java.util.List;
import java.util.Map;

public record ResultatRecherche(List<OffreRecherchee> offres,
                                Map<String, List<ValeurFacette>> facettes,
                                long total, int page, int taillePage) {
    public ResultatRecherche {
        offres = List.copyOf(offres);
        facettes = Map.copyOf(facettes);
    }
}
