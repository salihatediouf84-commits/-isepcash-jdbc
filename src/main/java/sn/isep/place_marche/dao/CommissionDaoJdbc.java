package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.ReleveVendeur;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

public class CommissionDaoJdbc {
    public BigDecimal tauxApplicable(Connection cx, long offreId) throws SQLException {
        String sql = "SELECT COALESCE(v.taux,c.taux,p.taux,0.1000) "
                + "FROM offre o JOIN produit pr ON pr.id=o.produit_id "
                + "LEFT JOIN taux_commission v ON v.boutique_id=o.boutique_id "
                + "LEFT JOIN taux_commission c ON c.categorie_id=pr.categorie_id "
                + "LEFT JOIN taux_commission p ON p.boutique_id IS NULL AND p.categorie_id IS NULL "
                + "WHERE o.id=?";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, offreId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Offre inconnue lors du calcul de commission.");
                return rs.getBigDecimal(1);
            }
        }
    }

    public void definirTauxDefaut(Connection cx, BigDecimal taux) throws SQLException {
        String sql = "INSERT INTO taux_commission (boutique_id,categorie_id,taux) "
                + "VALUES (NULL,NULL,?) ON DUPLICATE KEY UPDATE taux=VALUES(taux)";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setBigDecimal(1, taux);
            ps.executeUpdate();
        }
    }

    public void definirTauxBoutique(Connection cx, long boutiqueId, BigDecimal taux)
            throws SQLException {
        String sql = "INSERT INTO taux_commission (boutique_id,categorie_id,taux) "
                + "VALUES (?,NULL,?) ON DUPLICATE KEY UPDATE taux=VALUES(taux)";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, boutiqueId);
            ps.setBigDecimal(2, taux);
            ps.executeUpdate();
        }
    }

    public void definirTauxCategorie(Connection cx, long categorieId, BigDecimal taux)
            throws SQLException {
        String sql = "INSERT INTO taux_commission (boutique_id,categorie_id,taux) "
                + "VALUES (NULL,?,?) ON DUPLICATE KEY UPDATE taux=VALUES(taux)";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, categorieId);
            ps.setBigDecimal(2, taux);
            ps.executeUpdate();
        }
    }

    public ReleveVendeur releveVendeur(Connection cx, long vendeurId, LocalDate debut,
                                       LocalDate fin) throws SQLException {
        String sql = "SELECT COALESCE(SUM(lc.sous_total),0),COALESCE(SUM(lc.commission),0),"
                + "COALESCE(SUM(lc.montant_vendeur),0) "
                + "FROM ligne_commande lc JOIN sous_commande sc ON sc.id=lc.sous_commande_id "
                + "JOIN boutique b ON b.id=sc.boutique_id "
                + "JOIN commande c ON c.id=sc.commande_id "
                + "WHERE b.utilisateur_id=? AND c.statut IN ('PAYEE','LIVREE') "
                + "AND c.cree_le>=? AND c.cree_le<?";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, vendeurId);
            ps.setObject(2, debut.atStartOfDay());
            ps.setObject(3, fin.plusDays(1).atStartOfDay());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new ReleveVendeur(debut, fin,
                        rs.getBigDecimal(1).setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal(2).setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP));
            }
        }
    }
}
