package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.StatutPaiement;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;

public class PaiementDaoJdbc {
    public TransactionPaiement trouverTransaction(Connection cx, String transactionId)
            throws SQLException {
        String sql = "SELECT id,commande_id,montant,statut FROM paiement WHERE transaction_id=?";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setString(1, transactionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return new TransactionPaiement(rs.getLong("id"), rs.getLong("commande_id"),
                        rs.getBigDecimal("montant"), StatutPaiement.valueOf(rs.getString("statut")));
            }
        }
    }

    public void enregistrer(Connection cx, long commandeId, String transactionId,
                            BigDecimal montant, StatutPaiement statut) throws SQLException {
        String sql = "INSERT INTO paiement (commande_id,transaction_id,montant,statut,confirme_le) "
                + "VALUES (?,?,?,?,?)";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, commandeId);
            ps.setString(2, transactionId);
            ps.setBigDecimal(3, montant);
            ps.setString(4, statut.name());
            if (statut == StatutPaiement.ACCEPTE) ps.setObject(5, LocalDateTime.now());
            else ps.setNull(5, java.sql.Types.TIMESTAMP);
            ps.executeUpdate();
        }
    }

    public TransactionPaiement paiementAccepte(Connection cx, long commandeId) throws SQLException {
        String sql = "SELECT id,transaction_id,montant FROM paiement "
                + "WHERE commande_id=? AND statut='ACCEPTE' ORDER BY id DESC LIMIT 1 FOR UPDATE";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, commandeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Aucun paiement accepte pour cette commande.");
                return new TransactionPaiement(rs.getLong("id"), commandeId,
                        rs.getBigDecimal("montant"), StatutPaiement.ACCEPTE, rs.getString("transaction_id"));
            }
        }
    }

    public void marquerRembourse(Connection cx, long paiementId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE paiement SET statut='REMBOURSE' WHERE id=? AND statut='ACCEPTE'")) {
            ps.setLong(1, paiementId);
            if (ps.executeUpdate() != 1) {
                throw new ErreurMetierException("Le paiement n'est plus remboursable.");
            }
        }
    }

    public record TransactionPaiement(long id, long commandeId, BigDecimal montant,
                                      StatutPaiement statut, String transactionId) {
        public TransactionPaiement(long id, long commandeId, BigDecimal montant, StatutPaiement statut) {
            this(id, commandeId, montant, statut, null);
        }
    }
}
