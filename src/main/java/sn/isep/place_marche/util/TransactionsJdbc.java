package sn.isep.place_marche.util;

import sn.isep.place_marche.modele.ErreurMetierException;

import java.sql.Connection;
import java.sql.SQLException;

public final class TransactionsJdbc {
    private TransactionsJdbc() {
    }

    @FunctionalInterface
    public interface Travail<T> {
        T executer(Connection cx) throws SQLException;
    }

    public static <T> T executer(ConnexionProvider fournisseur, Travail<T> travail) {
        try (Connection cx = fournisseur.ouvrir()) {
            cx.setAutoCommit(false);
            try {
                T resultat = travail.executer(cx);
                cx.commit();
                return resultat;
            } catch (SQLException | RuntimeException ex) {
                try {
                    cx.rollback();
                } catch (SQLException rollbackError) {
                    ex.addSuppressed(rollbackError);
                }
                if (ex instanceof RuntimeException runtime) throw runtime;
                throw new ErreurMetierException("Echec de la transaction JDBC.", ex);
            }
        } catch (SQLException ex) {
            throw new ErreurMetierException("Impossible d'ouvrir ou fermer la connexion JDBC.", ex);
        }
    }
}
