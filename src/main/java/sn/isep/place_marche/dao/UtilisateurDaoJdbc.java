package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.Utilisateur;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class UtilisateurDaoJdbc {
    public long creer(Connection cx, String nom, String email, String telephone,
                      String hash, RoleUtilisateur role) throws SQLException {
        String sql = "INSERT INTO utilisateur (nom,email,telephone,mot_de_passe_hash,role) "
                + "VALUES (?,?,?,?,?)";
        try (PreparedStatement ps = cx.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, nom);
            ps.setString(2, email);
            ps.setString(3, telephone);
            ps.setString(4, hash);
            ps.setString(5, role.name());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) {
                    throw new SQLException("La creation du compte n'a retourne aucun identifiant.");
                }
                return rs.getLong(1);
            }
        }
    }

    public UtilisateurParMotDePasse trouverParEmail(Connection cx, String email) throws SQLException {
        String sql = "SELECT id,nom,email,telephone,role,mot_de_passe_hash "
                + "FROM utilisateur WHERE email=?";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Utilisateur u = new Utilisateur(rs.getLong("id"), rs.getString("nom"),
                        rs.getString("email"), rs.getString("telephone"),
                        RoleUtilisateur.valueOf(rs.getString("role")));
                return new UtilisateurParMotDePasse(u, rs.getString("mot_de_passe_hash"));
            }
        }
    }

    public record UtilisateurParMotDePasse(Utilisateur utilisateur, String hash) {
    }
}
