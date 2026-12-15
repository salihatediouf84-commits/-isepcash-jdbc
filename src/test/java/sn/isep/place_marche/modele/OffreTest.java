package sn.isep.place_marche.modele;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OffreTest {
    @Test
    void stockDisponibleEstPhysiqueMoinsReserve() {
        Offre offre = new Offre(1, 2, 3, new BigDecimal("1250.00"),
                8, 3, true, EtatOffre.NEUF);

        assertEquals(5, offre.stockDisponible());
    }

    @Test
    void refuseUnStockReserveSuperieurAuStockPhysique() {
        assertThrows(IllegalArgumentException.class, () -> new Offre(1, 2, 3,
                BigDecimal.ONE, 2, 3, true, EtatOffre.NEUF));
    }

    @Test
    void verrouillageMetierEmpecheLaSurventeConcurrente() throws Exception {
        StockDisponible stock = new StockDisponible(1, 0);
        java.util.concurrent.CountDownLatch depart = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger reservations = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var premiere = pool.submit(() -> reserverApresDepart(stock, depart, reservations));
            var deuxieme = pool.submit(() -> reserverApresDepart(stock, depart, reservations));
            depart.countDown();
            premiere.get();
            deuxieme.get();
            assertEquals(1, reservations.get());
            assertEquals(0, stock.disponible());
        } finally {
            pool.shutdownNow();
        }
    }

    private static void reserverApresDepart(StockDisponible stock,
                                            java.util.concurrent.CountDownLatch depart,
                                            java.util.concurrent.atomic.AtomicInteger reservations)
    {
        try {
            depart.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError(ex);
        }
        try {
            stock.reserver(1);
            reservations.incrementAndGet();
        } catch (StockInsuffisantException attendu) {
            // La deuxieme reservation de l'unique unite doit etre refusee.
        }
    }
}
