package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.LignePanier;
import sn.isep.place_marche.modele.StockInsuffisantException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class PanierDaoJdbc {
    private final StockDaoJdbc stockDao = new StockDaoJdbc();

    public long panierId(Connection cx, long clientId, boolean creer) throws SQLException {
        if (creer) {
            try (PreparedStatement ps = cx.prepareStatement(
                    "INSERT IGNORE INTO panier (utilisateur_id) VALUES (?)")) {
                ps.setLong(1, clientId);
                ps.executeUpdate();
            }
        }
        try (PreparedStatement ps = cx.prepareStatement("SELECT id FROM panier WHERE utilisateur_id=?")) {
            ps.setLong(1, clientId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    if (creer) throw new SQLException("Le panier n'a pas pu etre cree.");
                    return 0;
                }
                return rs.getLong(1);
            }
        }
    }

    public void ajouter(Connection cx, long clientId, long offreId, int increment) throws SQLException {
        if (increment < 1) throw new ErreurMetierException("La quantite ajoutee doit etre positive.");
        long panierId = panierId(cx, clientId, true);
        StockDaoJdbc.OffreVerrouillee offre = stockDao.verrouiller(cx, offreId);
        if (!offre.active() || !"VALIDEE".equals(offre.statutBoutique())) {
            throw new ErreurMetierException("Cette offre n'est pas disponible.");
        }
        int actuelle = quantite(cx, panierId, offreId);
        int demandee = Math.addExact(actuelle, increment);
        if (demandee > offre.stockPhysique() - offre.stockReserve()) {
            throw new StockInsuffisantException(offreId);
        }
        if (actuelle == 0) {
            try (PreparedStatement ps = cx.prepareStatement(
                    "INSERT INTO ligne_panier (panier_id,offre_id,quantite) VALUES (?,?,?)")) {
                ps.setLong(1, panierId);
                ps.setLong(2, offreId);
                ps.setInt(3, demandee);
                ps.executeUpdate();
            }
        } else {
            try (PreparedStatement ps = cx.prepareStatement(
                    "UPDATE ligne_panier SET quantite=? WHERE panier_id=? AND offre_id=?")) {
                ps.setInt(1, demandee);
                ps.setLong(2, panierId);
                ps.setLong(3, offreId);
                ps.executeUpdate();
            }
        }
    }

    public void modifier(Connection cx, long clientId, long offreId, int quantite) throws SQLException {
        if (quantite < 1) throw new ErreurMetierException("La quantite doit etre positive.");
        long panierId = panierId(cx, clientId, false);
        if (panierId == 0) throw new ErreurMetierException("Le panier est vide.");
        StockDaoJdbc.OffreVerrouillee offre = stockDao.verrouiller(cx, offreId);
        if (!offre.active() || !"VALIDEE".equals(offre.statutBoutique())
                || quantite > offre.stockPhysique() - offre.stockReserve()) {
            throw new StockInsuffisantException(offreId);
        }
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE ligne_panier SET quantite=? WHERE panier_id=? AND offre_id=?")) {
            ps.setInt(1, quantite);
            ps.setLong(2, panierId);
            ps.setLong(3, offreId);
            if (ps.executeUpdate() != 1) throw new ErreurMetierException("Article absent du panier.");
        }
    }

    public void retirer(Connection cx, long clientId, long offreId) throws SQLException {
        long panierId = panierId(cx, clientId, false);
        if (panierId == 0) return;
        try (PreparedStatement ps = cx.prepareStatement(
                "DELETE FROM ligne_panier WHERE panier_id=? AND offre_id=?")) {
            ps.setLong(1, panierId);
            ps.setLong(2, offreId);
            ps.executeUpdate();
        }
    }

    public List<LignePanier> lister(Connection cx, long clientId) throws SQLException {
        long panierId = panierId(cx, clientId, false);
        List<LignePanier> lignes = new ArrayList<>();
        if (panierId == 0) return lignes;
        String sql = "SELECT lp.offre_id,o.boutique_id,lp.quantite FROM ligne_panier lp "
                + "JOIN offre o ON o.id=lp.offre_id WHERE lp.panier_id=? "
                + "ORDER BY lp.offre_id FOR UPDATE";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, panierId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lignes.add(new LignePanier(rs.getLong(1), rs.getLong(2), rs.getInt(3)));
                }
            }
        }
        return lignes;
    }

    public void vider(Connection cx, long clientId) throws SQLException {
        long panierId = panierId(cx, clientId, false);
        if (panierId == 0) return;
        try (PreparedStatement ps = cx.prepareStatement("DELETE FROM ligne_panier WHERE panier_id=?")) {
            ps.setLong(1, panierId);
            ps.executeUpdate();
        }
    }

    private int quantite(Connection cx, long panierId, long offreId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT quantite FROM ligne_panier WHERE panier_id=? AND offre_id=? FOR UPDATE")) {
            ps.setLong(1, panierId);
            ps.setLong(2, offreId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }
}
