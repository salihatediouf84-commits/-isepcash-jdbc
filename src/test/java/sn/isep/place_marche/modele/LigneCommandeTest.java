package sn.isep.place_marche.modele;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LigneCommandeTest {
    @Test
    void conserveLePrixUnitaireEtCalculeLeSousTotal() {
        LigneCommande ligne = new LigneCommande(12, 3, new BigDecimal("99.95"));

        assertEquals(new BigDecimal("299.85"), ligne.sousTotal());
    }
}
