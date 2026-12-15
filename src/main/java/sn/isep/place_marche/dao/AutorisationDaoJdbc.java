package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.RoleUtilisateur;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;

public class AutorisationDaoJdbc {
    public void exigerRole(Connection cx, long utilisateurId, RoleUtilisateur... roles)
            throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement("SELECT role FROM utilisateur WHERE id=?")) {
            ps.setLong(1, utilisateurId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Utilisateur introuvable.");
                RoleUtilisateur role = RoleUtilisateur.valueOf(rs.getString(1));
                if (Arrays.stream(roles).noneMatch(role::equals)) {
                    throw new ErreurMetierException("Action non autorisee pour ce role.");
                }
            }
        }
    }
}
