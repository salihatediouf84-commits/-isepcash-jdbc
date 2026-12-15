package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.ErreurMetierException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class AvisDaoJdbc {
    public void creer(Connection cx, long clientId, long ligneCommandeId,
                      int note, String commentaire) throws SQLException {
        String sql = "SELECT lc.id FROM ligne_commande lc "
                + "JOIN sous_commande sc ON sc.id=lc.sous_commande_id "
                + "JOIN commande c ON c.id=sc.commande_id "
                + "WHERE lc.id=? AND c.utilisateur_id=? AND sc.statut='LIVREE' FOR UPDATE";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, ligneCommandeId);
            ps.setLong(2, clientId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ErreurMetierException("Un avis est autorise uniquement apres livraison.");
                }
            }
        }
        try (PreparedStatement ps = cx.prepareStatement(
                "INSERT INTO avis (utilisateur_id,ligne_commande_id,note,commentaire) VALUES (?,?,?,?)")) {
            ps.setLong(1, clientId);
            ps.setLong(2, ligneCommandeId);
            ps.setInt(3, note);
            ps.setString(4, commentaire);
            ps.executeUpdate();
        }
    }
}
