package sn.isep.place_marche.service;

import sn.isep.place_marche.modele.EvenementLivraison;

public interface Transporteur {
    EvenementLivraison prochainEvenement(String numeroSuivi);
}
