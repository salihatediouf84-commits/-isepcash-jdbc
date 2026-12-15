package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.EtatOffre;
import sn.isep.place_marche.modele.ErreurMetierException;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class CatalogueDaoJdbc {
    public long creerCategorie(Connection cx, String nom, Long parentId) throws SQLException {
        String sql = "INSERT INTO categorie (nom,categorie_parente_id) VALUES (?,?)";
        try (PreparedStatement ps = cx.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, nom);
            if (parentId == null) ps.setNull(2, java.sql.Types.BIGINT);
            else ps.setLong(2, parentId);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Identifiant categorie absent apres insertion.");
                return rs.getLong(1);
            }
        }
    }

    public long creerProduit(Connection cx, long categorieId, String nom,
                             String description, String marque) throws SQLException {
        String sql = "INSERT INTO produit (categorie_id,nom,description,marque) VALUES (?,?,?,?)";
        try (PreparedStatement ps = cx.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, categorieId);
            ps.setString(2, nom);
            ps.setString(3, description);
            ps.setString(4, marque);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Identifiant produit absent apres insertion.");
                return rs.getLong(1);
            }
        }
    }

    public long creerOffre(Connection cx, long produitId, long boutiqueId, BigDecimal prix,
                           int stock, int seuilAlerte, EtatOffre etat) throws SQLException {
        String shopSql = "SELECT statut FROM boutique WHERE id=? FOR UPDATE";
        try (PreparedStatement ps = cx.prepareStatement(shopSql)) {
            ps.setLong(1, boutiqueId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Boutique introuvable.");
                if (!"VALIDEE".equals(rs.getString(1))) {
                    throw new ErreurMetierException("Seule une boutique validee peut publier une offre.");
                }
            }
        }
        String sql = "INSERT INTO offre (produit_id,boutique_id,prix,stock_physique,"
                + "seuil_alerte,etat,active) VALUES (?,?,?,?,?,?,TRUE)";
        try (PreparedStatement ps = cx.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, produitId);
            ps.setLong(2, boutiqueId);
            ps.setBigDecimal(3, prix);
            ps.setInt(4, stock);
            ps.setInt(5, seuilAlerte);
            ps.setString(6, etat.name());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Identifiant offre absent apres insertion.");
                long offreId = rs.getLong(1);
                if (stock > 0) {
                    try (PreparedStatement mouvement = cx.prepareStatement(
                            "INSERT INTO mouvement_stock (offre_id,type,quantite,reference) "
                                    + "VALUES (?,'ENTREE',?,'stock initial')")) {
                        mouvement.setLong(1, offreId);
                        mouvement.setInt(2, stock);
                        mouvement.executeUpdate();
                    }
                }
                return offreId;
            }
        }
    }

    public int activer(Connection cx, long offreId, long boutiqueId, boolean active) throws SQLException {
        String sql = "UPDATE offre o JOIN boutique b ON b.id=o.boutique_id "
                + "SET o.active=? WHERE o.id=? AND o.boutique_id=? AND b.statut='VALIDEE'";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            ps.setLong(2, offreId);
            ps.setLong(3, boutiqueId);
            return ps.executeUpdate();
        }
    }
}
