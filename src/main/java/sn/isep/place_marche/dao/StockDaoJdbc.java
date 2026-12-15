package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.StockInsuffisantException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class StockDaoJdbc {
    public OffreVerrouillee verrouiller(Connection cx, long offreId) throws SQLException {
        String sql = "SELECT o.boutique_id,o.stock_physique,o.stock_reserve,o.seuil_alerte,"
                + "o.active,o.version,b.statut,b.utilisateur_id AS vendeur_id "
                + "FROM offre o JOIN boutique b ON b.id=o.boutique_id "
                + "WHERE o.id=? FOR UPDATE";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, offreId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Offre introuvable.");
                return new OffreVerrouillee(rs.getLong("boutique_id"),
                        rs.getInt("stock_physique"), rs.getInt("stock_reserve"),
                        rs.getInt("seuil_alerte"), rs.getBoolean("active"),
                        rs.getString("statut"), rs.getInt("version"),
                        rs.getLong("vendeur_id"));
            }
        }
    }

    public void reserver(Connection cx, long offreId, int quantite, String reference) throws SQLException {
        OffreVerrouillee o = verrouiller(cx, offreId);
        if (!o.active || !"VALIDEE".equals(o.statutBoutique) || quantite < 1
                || o.stockPhysique - o.stockReserve < quantite) {
            throw new StockInsuffisantException(offreId);
        }
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE offre SET stock_reserve=stock_reserve+?,version=version+1 "
                        + "WHERE id=? AND version=?")) {
            ps.setInt(1, quantite);
            ps.setLong(2, offreId);
            ps.setInt(3, o.version);
            if (ps.executeUpdate() != 1) throw new StockInsuffisantException(offreId);
        }
        mouvement(cx, offreId, "RESERVATION", quantite, reference);
    }

    public void liberer(Connection cx, long offreId, int quantite, String reference) throws SQLException {
        OffreVerrouillee o = verrouiller(cx, offreId);
        if (quantite < 1 || o.stockReserve < quantite) {
            throw new ErreurMetierException("Quantite reservee incoherente pour l'offre " + offreId + ".");
        }
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE offre SET stock_reserve=stock_reserve-?,version=version+1 "
                        + "WHERE id=? AND version=?")) {
            ps.setInt(1, quantite);
            ps.setLong(2, offreId);
            ps.setInt(3, o.version);
            if (ps.executeUpdate() != 1) throw new ErreurMetierException("Conflit de mise a jour du stock.");
        }
        mouvement(cx, offreId, "LIBERATION", quantite, reference);
    }

    public void finaliserVente(Connection cx, long offreId, int quantite, String reference)
            throws SQLException {
        OffreVerrouillee o = verrouiller(cx, offreId);
        if (quantite < 1 || o.stockReserve() < quantite || o.stockPhysique() < quantite) {
            throw new ErreurMetierException("Reservation de stock absente lors de la confirmation du paiement.");
        }
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE offre SET stock_physique=stock_physique-?,"
                        + "stock_reserve=stock_reserve-?,version=version+1 WHERE id=? AND version=?")) {
            ps.setInt(1, quantite);
            ps.setInt(2, quantite);
            ps.setLong(3, offreId);
            ps.setInt(4, o.version());
            if (ps.executeUpdate() != 1) throw new ErreurMetierException("Conflit de mise a jour du stock.");
        }
        mouvement(cx, offreId, "SORTIE", quantite, reference);
    }

    public void restaurerVente(Connection cx, long offreId, int quantite, String reference)
            throws SQLException {
        OffreVerrouillee o = verrouiller(cx, offreId);
        if (quantite < 1) throw new ErreurMetierException("Quantite de retour invalide.");
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE offre SET stock_physique=stock_physique+?,version=version+1 "
                        + "WHERE id=? AND version=?")) {
            ps.setInt(1, quantite);
            ps.setLong(2, offreId);
            ps.setInt(3, o.version());
            if (ps.executeUpdate() != 1) throw new ErreurMetierException("Conflit de mise a jour du stock.");
        }
        mouvement(cx, offreId, "ENTREE", quantite, reference);
    }

    public void ajuster(Connection cx, long offreId, long vendeurId, int nouveauStock) throws SQLException {
        OffreVerrouillee o = verrouiller(cx, offreId);
        if (o.vendeurId != vendeurId) throw new ErreurMetierException("Cette offre ne vous appartient pas.");
        if (nouveauStock < o.stockReserve) {
            throw new ErreurMetierException("Le stock physique ne peut pas etre inferieur au stock reserve.");
        }
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE offre SET stock_physique=?,version=version+1 WHERE id=? AND version=?")) {
            ps.setInt(1, nouveauStock);
            ps.setLong(2, offreId);
            ps.setInt(3, o.version);
            if (ps.executeUpdate() != 1) throw new ErreurMetierException("Conflit de mise a jour du stock.");
        }
        mouvement(cx, offreId, "AJUSTEMENT", nouveauStock - o.stockPhysique, null);
        if (nouveauStock - o.stockReserve <= o.seuilAlerte) {
            java.util.logging.Logger.getLogger(StockDaoJdbc.class.getName()).warning(
                    "Stock sous le seuil d'alerte pour l'offre " + offreId);
        }
    }

    private void mouvement(Connection cx, long offreId, String type, int quantite,
                           String reference) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "INSERT INTO mouvement_stock (offre_id,type,quantite,reference) VALUES (?,?,?,?)")) {
            ps.setLong(1, offreId);
            ps.setString(2, type);
            ps.setInt(3, quantite);
            ps.setString(4, reference);
            ps.executeUpdate();
        }
    }

    public record OffreVerrouillee(long boutiqueId, int stockPhysique, int stockReserve,
                                   int seuilAlerte, boolean active, String statutBoutique,
                                   int version, long vendeurId) {
    }
}
