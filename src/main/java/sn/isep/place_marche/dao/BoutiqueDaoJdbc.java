package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.StatutBoutique;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class BoutiqueDaoJdbc {
    public long creerEnAttente(Connection cx, long utilisateurId, String nom,
                               String description, String reversement) throws SQLException {
        String sql = "INSERT INTO boutique (utilisateur_id,nom,description,coordonnees_reversement) "
                + "VALUES (?,?,?,?)";
        try (PreparedStatement ps = cx.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, utilisateurId);
            ps.setString(2, nom);
            ps.setString(3, description);
            ps.setString(4, reversement);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Identifiant boutique absent apres insertion.");
                return rs.getLong(1);
            }
        }
    }

    public int modifierStatut(Connection cx, long boutiqueId, StatutBoutique statut) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement("UPDATE boutique SET statut=? WHERE id=?")) {
            ps.setString(1, statut.name());
            ps.setLong(2, boutiqueId);
            return ps.executeUpdate();
        }
    }

    public long vendeurDeBoutique(Connection cx, long boutiqueId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT utilisateur_id FROM boutique WHERE id=?")) {
            ps.setLong(1, boutiqueId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Boutique introuvable.");
                return rs.getLong(1);
            }
        }
    }

    public void marquerVendeur(Connection cx, long utilisateurId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE utilisateur SET role='VENDEUR' WHERE id=?")) {
            ps.setLong(1, utilisateurId);
            if (ps.executeUpdate() != 1) throw new SQLException("Utilisateur introuvable.");
        }
    }

    public void desactiverOffres(Connection cx, long boutiqueId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE offre SET active=FALSE,version=version+1 WHERE boutique_id=?")) {
            ps.setLong(1, boutiqueId);
            ps.executeUpdate();
        }
    }
}
