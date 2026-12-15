package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.LigneAchat;
import sn.isep.place_marche.modele.CommandeResume;
import sn.isep.place_marche.modele.StatutCommande;
import sn.isep.place_marche.modele.SousCommandeResume;
import sn.isep.place_marche.modele.StatutSousCommande;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class CommandeDaoJdbc {
    public long creer(Connection cx, long clientId, long adresseId, LocalDateTime maintenant)
            throws SQLException {
        verifierAdresse(cx, clientId, adresseId);
        String numero = "CMD-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        String sql = "INSERT INTO commande (utilisateur_id,adresse_id,numero,statut,sous_total,expire_le) "
                + "VALUES (?,?,?,'EN_ATTENTE_PAIEMENT',0,?)";
        try (PreparedStatement ps = cx.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, clientId);
            ps.setLong(2, adresseId);
            ps.setString(3, numero);
            ps.setObject(4, maintenant.plusMinutes(15));
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Identifiant commande absent apres insertion.");
                return rs.getLong(1);
            }
        }
    }

    public long creerSousCommande(Connection cx, long commandeId, long boutiqueId)
            throws SQLException {
        String numero = "SC-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        try (PreparedStatement ps = cx.prepareStatement(
                "INSERT INTO sous_commande (commande_id,boutique_id,numero,statut,sous_total) "
                        + "VALUES (?,?,?,'EN_ATTENTE',0)", PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, commandeId);
            ps.setLong(2, boutiqueId);
            ps.setString(3, numero);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Identifiant sous-commande absent.");
                return rs.getLong(1);
            }
        }
    }

    public void ajouterLigne(Connection cx, long sousCommandeId, LigneAchat achat) throws SQLException {
        BigDecimal sousTotal = achat.prix().multiply(BigDecimal.valueOf(achat.quantite()))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal taux = achat.tauxCommission();
        BigDecimal commission = sousTotal.multiply(taux).setScale(2, RoundingMode.HALF_UP);
        String sql = "INSERT INTO ligne_commande (sous_commande_id,offre_id,quantite,prix_unitaire,"
                + "sous_total,taux_commission,commission,montant_vendeur) VALUES (?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, sousCommandeId);
            ps.setLong(2, achat.offreId());
            ps.setInt(3, achat.quantite());
            ps.setBigDecimal(4, achat.prix());
            ps.setBigDecimal(5, sousTotal);
            ps.setBigDecimal(6, taux);
            ps.setBigDecimal(7, commission);
            ps.setBigDecimal(8, sousTotal.subtract(commission));
            ps.executeUpdate();
        }
        majTotalSousCommande(cx, sousCommandeId, sousTotal);
    }

    private void majTotalSousCommande(Connection cx, long sousCommandeId, BigDecimal montant)
            throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE sous_commande SET sous_total=sous_total+? WHERE id=?")) {
            ps.setBigDecimal(1, montant);
            ps.setLong(2, sousCommandeId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE commande c JOIN sous_commande sc ON sc.commande_id=c.id "
                        + "SET c.sous_total=c.sous_total+? WHERE sc.id=?")) {
            ps.setBigDecimal(1, montant);
            ps.setLong(2, sousCommandeId);
            ps.executeUpdate();
        }
    }

    public BigDecimal prixVerrouille(Connection cx, long offreId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement("SELECT prix FROM offre WHERE id=? FOR UPDATE")) {
            ps.setLong(1, offreId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Offre introuvable.");
                return rs.getBigDecimal(1);
            }
        }
    }

    public List<Long> commandesExpirees(Connection cx, LocalDateTime maintenant) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT id FROM commande WHERE statut='EN_ATTENTE_PAIEMENT' AND expire_le<=?")) {
            ps.setObject(1, maintenant);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) ids.add(rs.getLong(1));
            }
        }
        return ids;
    }

    public EtatCommande verrouiller(Connection cx, long commandeId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT utilisateur_id,statut FROM commande WHERE id=? FOR UPDATE")) {
            ps.setLong(1, commandeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Commande introuvable.");
                return new EtatCommande(rs.getLong(1), rs.getString(2));
            }
        }
    }

    public InfoPaiement infoPaiement(Connection cx, long commandeId) throws SQLException {
        String sql = "SELECT utilisateur_id,numero,statut,sous_total,expire_le FROM commande WHERE id=?";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, commandeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Commande introuvable.");
                return new InfoPaiement(rs.getLong("utilisateur_id"), rs.getString("numero"),
                        rs.getString("statut"), rs.getBigDecimal("sous_total"),
                        rs.getTimestamp("expire_le").toLocalDateTime());
            }
        }
    }

    public void annulerSousCommandes(Connection cx, long commandeId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE sous_commande SET statut='ANNULEE' WHERE commande_id=? "
                        + "AND statut IN ('EN_ATTENTE','PAYEE','EN_PREPARATION')")) {
            ps.setLong(1, commandeId);
            ps.executeUpdate();
        }
    }

    public List<LigneCommandeReservee> lignesReservees(Connection cx, long commandeId) throws SQLException {
        List<LigneCommandeReservee> lignes = new ArrayList<>();
        String sql = "SELECT lc.offre_id,lc.quantite,sc.statut FROM ligne_commande lc "
                + "JOIN sous_commande sc ON sc.id=lc.sous_commande_id WHERE sc.commande_id=?";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, commandeId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lignes.add(new LigneCommandeReservee(rs.getLong(1), rs.getInt(2), rs.getString(3)));
                }
            }
        }
        return lignes;
    }

    public void changerStatut(Connection cx, long commandeId, String statut) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement("UPDATE commande SET statut=? WHERE id=?")) {
            ps.setString(1, statut);
            ps.setLong(2, commandeId);
            if (ps.executeUpdate() != 1) throw new ErreurMetierException("Commande introuvable.");
        }
    }

    public void marquerSousCommandes(Connection cx, long commandeId, String statut) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE sous_commande SET statut=? WHERE commande_id=? AND statut='EN_ATTENTE'")) {
            ps.setString(1, statut);
            ps.setLong(2, commandeId);
            ps.executeUpdate();
        }
    }

    public List<CommandeResume> historiqueClient(Connection cx, long clientId) throws SQLException {
        List<CommandeResume> historique = new ArrayList<>();
        String sql = "SELECT id,numero,statut,sous_total,cree_le FROM commande "
                + "WHERE utilisateur_id=? ORDER BY cree_le DESC,id DESC";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, clientId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    historique.add(new CommandeResume(rs.getLong("id"), rs.getString("numero"),
                            StatutCommande.valueOf(rs.getString("statut")),
                            rs.getBigDecimal("sous_total"),
                            rs.getTimestamp("cree_le").toLocalDateTime()));
                }
            }
        }
        return historique;
    }

    public List<SousCommandeResume> sousCommandesVendeur(Connection cx, long utilisateurId)
            throws SQLException {
        List<SousCommandeResume> sousCommandes = new ArrayList<>();
        String sql = "SELECT sc.id,sc.commande_id,sc.numero,sc.statut,sc.sous_total "
                + "FROM sous_commande sc JOIN boutique b ON b.id=sc.boutique_id "
                + "WHERE b.utilisateur_id=? ORDER BY sc.id DESC";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, utilisateurId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    sousCommandes.add(new SousCommandeResume(rs.getLong("id"),
                            rs.getLong("commande_id"), rs.getString("numero"),
                            StatutSousCommande.valueOf(rs.getString("statut")),
                            rs.getBigDecimal("sous_total")));
                }
            }
        }
        return sousCommandes;
    }

    private void verifierAdresse(Connection cx, long clientId, long adresseId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT id FROM adresse WHERE id=? AND utilisateur_id=?")) {
            ps.setLong(1, adresseId);
            ps.setLong(2, clientId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Adresse inexistante ou non associee au client.");
            }
        }
    }

    public record EtatCommande(long clientId, String statut) {
    }
    public record InfoPaiement(long clientId, String numero, String statut,
                               BigDecimal montant, LocalDateTime expireLe) {
    }
    public record LigneCommandeReservee(long offreId, int quantite, String statutSousCommande) {
    }
}
