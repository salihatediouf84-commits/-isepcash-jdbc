package sn.isep.place_marche.service;

import sn.isep.place_marche.modele.EvenementLivraison;
import sn.isep.place_marche.modele.StatutSuivi;

import java.time.LocalDateTime;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class SimulateurTransporteur implements Transporteur {
    private static final StatutSuivi[] ETAPES = {StatutSuivi.EN_TRANSIT, StatutSuivi.LIVREE};
    private final ConcurrentHashMap<String, AtomicInteger> progression = new ConcurrentHashMap<>();

    @Override
    public EvenementLivraison prochainEvenement(String numeroSuivi) {
        int index = progression.computeIfAbsent(numeroSuivi, cle -> new AtomicInteger()).getAndUpdate(
                valeur -> Math.min(valeur + 1, ETAPES.length - 1));
        StatutSuivi statut = ETAPES[index];
        return new EvenementLivraison(statut, LocalDateTime.now(),
                statut == StatutSuivi.LIVREE ? "Colis livre (simulation)." : "Colis en transit (simulation).");
    }
}
