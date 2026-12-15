package sn.isep.place_marche.outil;

import sn.isep.isepcash.ConnexionBD;
import sn.isep.place_marche.dao.StockDaoJdbc;
import sn.isep.place_marche.modele.StockInsuffisantException;
import sn.isep.place_marche.util.ConnexionProvider;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;

public final class InjecteurCharge {
    private static final int MAX_THREADS = 64;
    private static final int MAX_OPERATIONS = 200_000;
    private static final int MAX_QUANTITE = 1_000;

    private InjecteurCharge() {
    }

    public static void main(String[] args) throws Exception {
        if (java.util.Arrays.asList(args).contains("--help")) {
            afficherUsage();
            return;
        }
        Configuration configuration = lireArguments(args);
        injecter(ConnexionBD.depuisFichier("db.properties"), configuration);
    }

    static Configuration lireArguments(String[] args) {
        Set<String> connus = Set.of("--offer-id", "--threads", "--operations", "--quantity");
        Set<String> vus = new HashSet<>();
        long offreId = -1;
        int threads = 8;
        int operationsParThread = 100;
        int quantite = 1;
        for (int index = 0; index < args.length; index += 2) {
            String option = args[index];
            if (!connus.contains(option)) {
                throw new IllegalArgumentException("Option inconnue: " + option);
            }
            if (!vus.add(option)) {
                throw new IllegalArgumentException("Option repetee: " + option);
            }
            if (index + 1 >= args.length) {
                throw new IllegalArgumentException("Valeur manquante pour " + option);
            }
            String valeur = args[index + 1];
            try {
                switch (option) {
                    case "--offer-id" -> offreId = Long.parseLong(valeur);
                    case "--threads" -> threads = Integer.parseInt(valeur);
                    case "--operations" -> operationsParThread = Integer.parseInt(valeur);
                    case "--quantity" -> quantite = Integer.parseInt(valeur);
                    default -> throw new IllegalArgumentException("Option inconnue: " + option);
                }
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Valeur numerique invalide pour " + option, ex);
            }
        }
        if (offreId < 1) {
            throw new IllegalArgumentException("--offer-id est obligatoire et doit etre positif.");
        }
        if (threads < 1 || threads > MAX_THREADS) {
            throw new IllegalArgumentException("--threads doit etre compris entre 1 et " + MAX_THREADS + ".");
        }
        if (operationsParThread < 1) {
            throw new IllegalArgumentException("--operations doit etre positif.");
        }
        long nombreOperations = (long) threads * operationsParThread;
        if (nombreOperations > MAX_OPERATIONS) {
            throw new IllegalArgumentException("La charge est plafonnee a " + MAX_OPERATIONS + " operations.");
        }
        if (quantite < 1 || quantite > MAX_QUANTITE) {
            throw new IllegalArgumentException("--quantity doit etre compris entre 1 et " + MAX_QUANTITE + ".");
        }
        return new Configuration(offreId, threads, operationsParThread, quantite);
    }

    private static void injecter(ConnexionProvider connexions, Configuration config) throws Exception {
        StockAvant stockAvant = lireStock(connexions, config.offreId());
        String identifiantRun = UUID.randomUUID().toString();
        String prefixeReference = "loadtest:" + identifiantRun + ":";
        Mesures mesures = new Mesures();
        CountDownLatch prets = new CountDownLatch(config.threads());
        CountDownLatch depart = new CountDownLatch(1);
        ExecutorService executeurs = Executors.newFixedThreadPool(config.threads());
        List<Future<?>> taches = new ArrayList<>();
        long debutNanos = 0;
        long dureeNanos = 0;
        Throwable erreurExecution = null;
        boolean termine = false;

        try {
            for (int worker = 0; worker < config.threads(); worker++) {
                int numeroWorker = worker;
                taches.add(executeurs.submit(() -> executerWorker(connexions, config, numeroWorker,
                        prefixeReference, prets, depart, mesures)));
            }
            prets.await();
            debutNanos = System.nanoTime();
            depart.countDown();
            for (Future<?> tache : taches) tache.get();
            dureeNanos = System.nanoTime() - debutNanos;
            termine = true;
        } catch (Exception ex) {
            erreurExecution = ex;
        } finally {
            depart.countDown();
            if (termine) executeurs.shutdown();
            else executeurs.shutdownNow();
            try {
                if (!executeurs.awaitTermination(30, TimeUnit.SECONDS)) {
                    IllegalStateException attente = new IllegalStateException(
                            "Les workers JDBC ne se sont pas arretes; nettoyage non lance.");
                    if (erreurExecution == null) erreurExecution = attente;
                    else erreurExecution.addSuppressed(attente);
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                if (erreurExecution == null) erreurExecution = ex;
                else erreurExecution.addSuppressed(ex);
            }
        }

        long reservationsNettes = 0;
        Throwable erreurNettoyage = null;
        if (executeurs.isTerminated()) {
            try {
                reservationsNettes = nettoyerReservations(connexions, config.offreId(),
                        prefixeReference, identifiantRun);
            } catch (Exception ex) {
                erreurNettoyage = ex;
            }
        }

        StockAvant stockApres = null;
        if (erreurNettoyage == null) {
            try {
                stockApres = lireStock(connexions, config.offreId());
            } catch (Exception ex) {
                erreurNettoyage = ex;
            }
        }
        afficherResultats(config, mesures, dureeNanos, stockAvant, stockApres, reservationsNettes);

        if (erreurNettoyage != null) {
            if (erreurExecution != null) erreurNettoyage.addSuppressed(erreurExecution);
            throw new IllegalStateException("Le nettoyage des reservations de charge a echoue.", erreurNettoyage);
        }
        if (erreurExecution != null) {
            throw new IllegalStateException("L'injection de charge n'a pas pu se terminer normalement.",
                    erreurExecution);
        }
        if (mesures.erreurs.sum() > 0) {
            throw new IllegalStateException("Une ou plusieurs operations JDBC ont echoue.",
                    mesures.premiereErreur.get());
        }
    }

    private static void executerWorker(ConnexionProvider connexions, Configuration config,
                                       int numeroWorker, String prefixeReference,
                                       CountDownLatch prets, CountDownLatch depart, Mesures mesures) {
        boolean signalPret = false;
        try (Connection cx = connexions.ouvrir()) {
            cx.setAutoCommit(false);
            prets.countDown();
            signalPret = true;
            depart.await();
            StockDaoJdbc stock = new StockDaoJdbc();
            for (int operation = 0; operation < config.operationsParThread(); operation++) {
                long sequence = (long) numeroWorker * config.operationsParThread() + operation;
                String reference = prefixeReference + sequence;
                long debut = System.nanoTime();
                mesures.operations.increment();
                try {
                    stock.reserver(cx, config.offreId(), config.quantite(), reference);
                    cx.commit();
                    mesures.reussites.increment();
                } catch (StockInsuffisantException ex) {
                    annuler(cx, ex, mesures);
                    mesures.stocksInsuffisants.increment();
                } catch (SQLException | RuntimeException ex) {
                    annuler(cx, ex, mesures);
                    mesures.enregistrerErreur(ex);
                    break;
                } finally {
                    mesures.latenceTotaleNanos.add(System.nanoTime() - debut);
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            mesures.enregistrerErreur(ex);
        } catch (SQLException ex) {
            mesures.enregistrerErreur(ex);
        } finally {
            if (!signalPret) prets.countDown();
        }
    }

    private static void annuler(Connection cx, Throwable cause, Mesures mesures) {
        try {
            cx.rollback();
        } catch (SQLException ex) {
            cause.addSuppressed(ex);
            mesures.enregistrerErreur(ex);
        }
    }

    private static long nettoyerReservations(ConnexionProvider connexions, long offreId,
                                             String prefixeReference, String identifiantRun)
            throws SQLException {
        try (Connection cx = connexions.ouvrir()) {
            long quantite = quantiteReserveeParRun(cx, offreId, prefixeReference);
            if (quantite < 0 || quantite > Integer.MAX_VALUE) {
                throw new SQLException("Quantite de reservations de charge incoherente: " + quantite);
            }
            if (quantite == 0) return 0;
            cx.setAutoCommit(false);
            try {
                new StockDaoJdbc().liberer(cx, offreId, (int) quantite,
                        "loadtest-cleanup:" + identifiantRun);
                cx.commit();
                return quantite;
            } catch (SQLException | RuntimeException ex) {
                try {
                    cx.rollback();
                } catch (SQLException rollbackErreur) {
                    ex.addSuppressed(rollbackErreur);
                }
                throw ex;
            }
        }
    }

    private static long quantiteReserveeParRun(Connection cx, long offreId, String prefixeReference)
            throws SQLException {
        String sql = "SELECT COALESCE(SUM(CASE WHEN type='RESERVATION' THEN quantite "
                + "WHEN type='LIBERATION' THEN -quantite ELSE 0 END),0) "
                + "FROM mouvement_stock WHERE offre_id=? AND reference LIKE ?";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, offreId);
            ps.setString(2, prefixeReference + "%");
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Calcul du stock reserve par le test impossible.");
                return rs.getLong(1);
            }
        }
    }

    private static StockAvant lireStock(ConnexionProvider connexions, long offreId) throws SQLException {
        try (Connection cx = connexions.ouvrir();
             PreparedStatement ps = cx.prepareStatement(
                     "SELECT stock_physique,stock_reserve FROM offre WHERE id=?")) {
            ps.setLong(1, offreId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Offre inconnue: " + offreId);
                return new StockAvant(rs.getInt("stock_physique"), rs.getInt("stock_reserve"));
            }
        }
    }

    private static void afficherResultats(Configuration config, Mesures mesures, long dureeNanos,
                                          StockAvant avant, StockAvant apres, long reservationsNettes) {
        double dureeSecondes = dureeNanos / 1_000_000_000.0;
        double operationsParSeconde = dureeSecondes == 0 ? 0 : mesures.operations.sum() / dureeSecondes;
        double latenceMoyenneMs = mesures.operations.sum() == 0 ? 0
                : mesures.latenceTotaleNanos.sum() / (double) mesures.operations.sum() / 1_000_000.0;
        System.out.printf(Locale.ROOT,
                "Injecteur de charge: offre=%d, workers=%d, operations/worker=%d, quantite=%d%n",
                config.offreId(), config.threads(), config.operationsParThread(), config.quantite());
        System.out.printf(Locale.ROOT,
                "Tentatives=%d, reservees=%d, stock_insuffisant=%d, erreurs=%d, duree=%.3fs, "
                        + "debit=%.1f ops/s, latence_moyenne=%.2fms%n",
                mesures.operations.sum(), mesures.reussites.sum(), mesures.stocksInsuffisants.sum(),
                mesures.erreurs.sum(), dureeSecondes, operationsParSeconde, latenceMoyenneMs);
        System.out.printf(Locale.ROOT,
                "Stock physique/reserve avant=%d/%d, apres=%s, reservations test liberees=%d%n",
                avant.physique(), avant.reserve(),
                apres == null ? "indisponible" : apres.physique() + "/" + apres.reserve(),
                reservationsNettes);
        Throwable erreur = mesures.premiereErreur.get();
        if (erreur != null) {
            System.err.println("Premiere erreur worker: " + erreur.getMessage());
        }
    }

    private static void afficherUsage() {
        System.out.println("Usage: InjecteurCharge --offer-id ID [--threads N] "
                + "[--operations N] [--quantity N]");
        System.out.println("Chaque operation reserve du stock dans sa transaction; les reservations "
                + "creees par ce run sont ensuite liberees.");
    }

    record Configuration(long offreId, int threads, int operationsParThread, int quantite) {
    }

    private record StockAvant(int physique, int reserve) {
    }

    private static final class Mesures {
        private final LongAdder operations = new LongAdder();
        private final LongAdder reussites = new LongAdder();
        private final LongAdder stocksInsuffisants = new LongAdder();
        private final LongAdder erreurs = new LongAdder();
        private final LongAdder latenceTotaleNanos = new LongAdder();
        private final AtomicReference<Throwable> premiereErreur = new AtomicReference<>();

        private void enregistrerErreur(Throwable erreur) {
            erreurs.increment();
            premiereErreur.compareAndSet(null, erreur);
        }
    }
}
