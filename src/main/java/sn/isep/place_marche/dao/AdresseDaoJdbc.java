package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.Adresse;
import sn.isep.place_marche.modele.ErreurMetierException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class AdresseDaoJdbc {
    public long ajouter(Connection cx, long utilisateurId, String libelle, String ligne1,
                        String ville, String codePostal, boolean parDefaut) throws SQLException {
        verrouillerUtilisateur(cx, utilisateurId);
        boolean definirParDefaut = parDefaut || !aDesAdresses(cx, utilisateurId);
        if (definirParDefaut) {
            try (PreparedStatement ps = cx.prepareStatement(
                    "UPDATE adresse SET par_defaut=FALSE WHERE utilisateur_id=?")) {
                ps.setLong(1, utilisateurId);
                ps.executeUpdate();
            }
        }
        String sql = "INSERT INTO adresse (utilisateur_id,libelle,ligne1,ville,code_postal,par_defaut) "
                + "VALUES (?,?,?,?,?,?)";
        try (PreparedStatement ps = cx.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, utilisateurId);
            ps.setString(2, libelle);
            ps.setString(3, ligne1);
            ps.setString(4, ville);
            ps.setString(5, codePostal);
            ps.setBoolean(6, definirParDefaut);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Identifiant adresse absent apres insertion.");
                return rs.getLong(1);
            }
        }
    }

    public void definirParDefaut(Connection cx, long utilisateurId, long adresseId) throws SQLException {
        verrouillerUtilisateur(cx, utilisateurId);
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE adresse SET par_defaut=FALSE WHERE utilisateur_id=?")) {
            ps.setLong(1, utilisateurId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE adresse SET par_defaut=TRUE WHERE utilisateur_id=? AND id=?")) {
            ps.setLong(1, utilisateurId);
            ps.setLong(2, adresseId);
            if (ps.executeUpdate() != 1) {
                throw new ErreurMetierException("Adresse inconnue ou non associee a cet utilisateur.");
            }
        }
    }

    public List<Adresse> lister(Connection cx, long utilisateurId) throws SQLException {
        List<Adresse> adresses = new ArrayList<>();
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT id,libelle,ligne1,ville,code_postal,par_defaut FROM adresse "
                        + "WHERE utilisateur_id=? ORDER BY par_defaut DESC,id")) {
            ps.setLong(1, utilisateurId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    adresses.add(new Adresse(rs.getLong("id"), rs.getString("libelle"),
                            rs.getString("ligne1"), rs.getString("ville"),
                            rs.getString("code_postal"), rs.getBoolean("par_defaut")));
                }
            }
        }
        return adresses;
    }

    private boolean aDesAdresses(Connection cx, long utilisateurId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT 1 FROM adresse WHERE utilisateur_id=? LIMIT 1")) {
            ps.setLong(1, utilisateurId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void verrouillerUtilisateur(Connection cx, long utilisateurId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT id FROM utilisateur WHERE id=? FOR UPDATE")) {
            ps.setLong(1, utilisateurId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Utilisateur introuvable.");
            }
        }
    }
}
