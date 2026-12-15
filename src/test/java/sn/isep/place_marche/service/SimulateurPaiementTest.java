package sn.isep.place_marche.service;

import org.junit.jupiter.api.Test;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.StatutPaiement;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SimulateurPaiementTest {
    private final SimulateurPaiement simulateur = new SimulateurPaiement();

    @Test
    void initierEstIdempotentEtRefuserUnMontantDifferent() {
        BigDecimal montant = new BigDecimal("1250.00");
        var premier = simulateur.initier("CMD-001", montant);

        var reprise = simulateur.initier("CMD-001", new BigDecimal("1250.0"));

        assertEquals(premier, reprise);
        assertEquals("CMD-001", reprise.reference());
        assertThrows(ErreurMetierException.class,
                () -> simulateur.initier("CMD-001", new BigDecimal("1251.00")));
    }

    @Test
    void remboursementEstIdempotentEtMetAJourLeStatutVerifie() {
        BigDecimal montant = new BigDecimal("1250.00");
        var paiement = simulateur.initier("CMD-002", montant);

        var remboursement = simulateur.rembourser(paiement.transactionId(), montant);

        assertEquals(StatutPaiement.REMBOURSE, remboursement.statut());
        assertEquals(remboursement, simulateur.verifier(paiement.transactionId()));
        assertEquals(remboursement, simulateur.rembourser(paiement.transactionId(), montant));
    }
}
