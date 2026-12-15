package sn.isep.place_marche.outil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InjecteurChargeTest {
    @Test
    void litLesParametresEtLeursValeursParDefaut() {
        InjecteurCharge.Configuration configuration = InjecteurCharge.lireArguments(
                new String[]{"--offer-id", "42", "--threads", "4", "--operations", "25"});

        assertEquals(42, configuration.offreId());
        assertEquals(4, configuration.threads());
        assertEquals(25, configuration.operationsParThread());
        assertEquals(1, configuration.quantite());
    }

    @Test
    void refuseLesChargesSansOffreOuAuDelaDeLaLimite() {
        assertThrows(IllegalArgumentException.class,
                () -> InjecteurCharge.lireArguments(new String[]{"--threads", "4"}));
        assertThrows(IllegalArgumentException.class,
                () -> InjecteurCharge.lireArguments(new String[]{
                        "--offer-id", "42", "--threads", "64", "--operations", "3126"}));
    }
}
