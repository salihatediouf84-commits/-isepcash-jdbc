package sn.isep.place_marche.modele;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CritereRechercheTest {
    @Test
    void borneLaTaillePageEtCalculeLeDecalage() {
        CritereRecherche criteres = new CritereRecherche("", null, null, null,
                null, null, Map.of(), false, null, TriCatalogue.PERTINENCE, 2, 50);

        assertEquals(100, criteres.offset());
        assertThrows(IllegalArgumentException.class, () -> new CritereRecherche("", null,
                null, null, null, null, Map.of(), false, null, TriCatalogue.PERTINENCE, 0, 51));
    }

    @Test
    void rejetteUneFourchetteDePrixInversee() {
        assertThrows(IllegalArgumentException.class, () -> new CritereRecherche("", null,
                new BigDecimal("20"), new BigDecimal("10"), null, null, Map.of(),
                false, null, TriCatalogue.PERTINENCE, 0, 20));
    }
}
