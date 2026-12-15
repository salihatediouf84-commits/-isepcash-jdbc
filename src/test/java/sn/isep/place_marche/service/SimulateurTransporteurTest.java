package sn.isep.place_marche.service;

import org.junit.jupiter.api.Test;
import sn.isep.place_marche.modele.StatutSuivi;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SimulateurTransporteurTest {
    @Test
    void suiviProgresseJusquaLivraisonEtNeReculePas() {
        SimulateurTransporteur transporteur = new SimulateurTransporteur();

        assertEquals(StatutSuivi.EN_TRANSIT, transporteur.prochainEvenement("TRK-1").statut());
        assertEquals(StatutSuivi.LIVREE, transporteur.prochainEvenement("TRK-1").statut());
        assertEquals(StatutSuivi.LIVREE, transporteur.prochainEvenement("TRK-1").statut());
        assertEquals(StatutSuivi.EN_TRANSIT, transporteur.prochainEvenement("TRK-2").statut());
    }
}
