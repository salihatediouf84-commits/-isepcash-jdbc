package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.EvenementLivraison;
import sn.isep.place_marche.modele.ExpeditionResume;
import sn.isep.place_marche.modele.StatutSuivi;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ExpeditionDaoJdbc {
    public void preparer(Connection cx, long vendeurId, long sousCommandeId) throws SQLException {
        SousCommande verrou = verrouillerSousCommande(cx, sousCommandeId);
        verifierVendeur(verrou, vendeurId);
        if (!"PAYEE".equals(verrou.statut) || !"PAYEE".equals(verrou.statutCommande)) {
            throw new ErreurMetierException("Seule une sous-commande payee peut etre preparee.");
        }
        modifierStatutSousCommande(cx, sousCommandeId, "EN_PREPARATION");
    }

    public ExpeditionResume trouverPourVendeur(Connection cx, long vendeurId, long expeditionId)
            throws SQLException {
        String sql = "SELECT e.id,e.sous_commande_id,e.transporteur,e.numero_suivi,e.expediee_le "
                + "FROM expedition e JOIN sous_commande sc ON sc.id=e.sous_commande_id "
                + "JOIN boutique b ON b.id=sc.boutique_id WHERE e.id=? AND b.utilisateur_id=?";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, expeditionId);
            ps.setLong(2, vendeurId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Expedition inconnue ou non autorisee.");
                return mapperExpedition(rs);
            }
        }
    }

    public ExpeditionResume creer(Connection cx, long vendeurId, long sousCommandeId,
                                  String transporteur) throws SQLException {
        SousCommande verrou = verrouillerSousCommande(cx, sousCommandeId);
        verifierVendeur(verrou, vendeurId);
        if (!"EN_PREPARATION".equals(verrou.statut)
                || !"PAYEE".equals(verrou.statutCommande)) {
            throw new ErreurMetierException("La sous-commande doit etre en preparation avant expedition.");
        }
        String suivi = "TRK-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        long expeditionId;
        try (PreparedStatement ps = cx.prepareStatement(
                "INSERT INTO expedition (sous_commande_id,transporteur,numero_suivi) VALUES (?,?,?)",
                PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, sousCommandeId);
            ps.setString(2, transporteur);
            ps.setString(3, suivi);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Identifiant expedition absent.");
                expeditionId = rs.getLong(1);
            }
        }
        insererEvenement(cx, expeditionId,
                new EvenementLivraison(StatutSuivi.PREPAREE, LocalDateTime.now(), "Commande preparee."));
        insererEvenement(cx, expeditionId,
                new EvenementLivraison(StatutSuivi.EXPEDIEE, LocalDateTime.now(), "Colis remis au transporteur."));
        modifierStatutSousCommande(cx, sousCommandeId, "EXPEDIEE");
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT expediee_le FROM expedition WHERE id=?")) {
            ps.setLong(1, expeditionId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new ExpeditionResume(expeditionId, sousCommandeId, transporteur,
                        suivi, rs.getTimestamp(1).toLocalDateTime());
            }
        }
    }

    public ExpeditionResume trouverPourSuivi(Connection cx, long utilisateurId, long expeditionId)
            throws SQLException {
        String sql = "SELECT e.id,e.sous_commande_id,e.transporteur,e.numero_suivi,e.expediee_le "
                + "FROM expedition e JOIN sous_commande sc ON sc.id=e.sous_commande_id "
                + "JOIN commande c ON c.id=sc.commande_id WHERE e.id=? AND c.utilisateur_id=?";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, expeditionId);
            ps.setLong(2, utilisateurId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Colis introuvable pour ce client.");
                return mapperExpedition(rs);
            }
        }
    }

    public List<ExpeditionResume> expeditionsClient(Connection cx, long utilisateurId) throws SQLException {
        List<ExpeditionResume> expeditions = new ArrayList<>();
        String sql = "SELECT e.id,e.sous_commande_id,e.transporteur,e.numero_suivi,e.expediee_le "
                + "FROM expedition e JOIN sous_commande sc ON sc.id=e.sous_commande_id "
                + "JOIN commande c ON c.id=sc.commande_id WHERE c.utilisateur_id=? ORDER BY e.id DESC";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, utilisateurId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) expeditions.add(mapperExpedition(rs));
            }
        }
        return expeditions;
    }

    public List<EvenementLivraison> historique(Connection cx, long utilisateurId, long expeditionId)
            throws SQLException {
        trouverPourSuivi(cx, utilisateurId, expeditionId);
        List<EvenementLivraison> evenements = new ArrayList<>();
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT statut,horodatage,commentaire FROM evenement_suivi "
                        + "WHERE expedition_id=? ORDER BY horodatage,id")) {
            ps.setLong(1, expeditionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    evenements.add(new EvenementLivraison(StatutSuivi.valueOf(rs.getString(1)),
                            rs.getTimestamp(2).toLocalDateTime(), rs.getString(3)));
                }
            }
        }
        return evenements;
    }

    public EvenementLivraison ajouterProchainEvenement(Connection cx, long expeditionId,
                                                        EvenementLivraison evenement)
            throws SQLException {
        ExpeditionVerrouillee expedition = verrouillerExpedition(cx, expeditionId);
        if (!"EXPEDIEE".equals(expedition.statutSousCommande)) {
            throw new ErreurMetierException("Le colis n'est pas dans un etat suivable.");
        }
        StatutSuivi dernier = dernierStatut(cx, expeditionId);
        if (dernier == StatutSuivi.LIVREE || dernier == StatutSuivi.ECHEC) {
            throw new ErreurMetierException("Le suivi de ce colis est termine.");
        }
        if (evenement.statut() != StatutSuivi.EN_TRANSIT && evenement.statut() != StatutSuivi.LIVREE
                && evenement.statut() != StatutSuivi.ECHEC) {
            throw new ErreurMetierException("Transition de suivi invalide.");
        }
        insererEvenement(cx, expeditionId, evenement);
        if (evenement.statut() == StatutSuivi.LIVREE) {
            modifierStatutSousCommande(cx, expedition.sousCommandeId, "LIVREE");
            marquerCommandeLivreeSiComplete(cx, expedition.commandeId);
        }
        return evenement;
    }

    private SousCommande verrouillerSousCommande(Connection cx, long sousCommandeId) throws SQLException {
        String sql = "SELECT sc.boutique_id,sc.statut,c.statut AS statut_commande,"
                + "b.utilisateur_id AS vendeur_id "
                + "FROM sous_commande sc JOIN boutique b ON b.id=sc.boutique_id "
                + "JOIN commande c ON c.id=sc.commande_id WHERE sc.id=? FOR UPDATE";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, sousCommandeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Sous-commande introuvable.");
                return new SousCommande(rs.getLong("boutique_id"), rs.getString("statut"),
                        rs.getString("statut_commande"), rs.getLong("vendeur_id"));
            }
        }
    }

    private ExpeditionVerrouillee verrouillerExpedition(Connection cx, long expeditionId)
            throws SQLException {
        String sql = "SELECT e.sous_commande_id,sc.commande_id,sc.statut "
                + "FROM expedition e JOIN sous_commande sc ON sc.id=e.sous_commande_id "
                + "JOIN commande c ON c.id=sc.commande_id WHERE e.id=? FOR UPDATE";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, expeditionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Expedition introuvable.");
                return new ExpeditionVerrouillee(rs.getLong(1), rs.getLong(2), rs.getString(3));
            }
        }
    }

    private void verifierVendeur(SousCommande commande, long vendeurId) throws SQLException {
        if (commande.vendeurId != vendeurId) throw new ErreurMetierException("Cette sous-commande ne vous appartient pas.");
    }

    private void modifierStatutSousCommande(Connection cx, long id, String statut) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE sous_commande SET statut=? WHERE id=?")) {
            ps.setString(1, statut);
            ps.setLong(2, id);
            if (ps.executeUpdate() != 1) throw new ErreurMetierException("Sous-commande introuvable.");
        }
    }

    private void insererEvenement(Connection cx, long expeditionId, EvenementLivraison evenement)
            throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "INSERT INTO evenement_suivi (expedition_id,statut,horodatage,commentaire) "
                        + "VALUES (?,?,?,?)")) {
            ps.setLong(1, expeditionId);
            ps.setString(2, evenement.statut().name());
            ps.setObject(3, evenement.horodatage());
            ps.setString(4, evenement.commentaire());
            ps.executeUpdate();
        }
    }

    private StatutSuivi dernierStatut(Connection cx, long expeditionId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT statut FROM evenement_suivi WHERE expedition_id=? "
                        + "ORDER BY horodatage DESC,id DESC LIMIT 1 FOR UPDATE")) {
            ps.setLong(1, expeditionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Historique de suivi absent.");
                return StatutSuivi.valueOf(rs.getString(1));
            }
        }
    }

    private void marquerCommandeLivreeSiComplete(Connection cx, long commandeId) throws SQLException {
        String sql = "UPDATE commande SET statut='LIVREE' WHERE id=? AND statut='PAYEE' "
                + "AND NOT EXISTS (SELECT 1 FROM sous_commande WHERE commande_id=? AND statut<>'LIVREE')";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, commandeId);
            ps.setLong(2, commandeId);
            ps.executeUpdate();
        }
    }

    private ExpeditionResume mapperExpedition(ResultSet rs) throws SQLException {
        return new ExpeditionResume(rs.getLong("id"), rs.getLong("sous_commande_id"),
                rs.getString("transporteur"), rs.getString("numero_suivi"),
                rs.getTimestamp("expediee_le").toLocalDateTime());
    }

    private record SousCommande(long boutiqueId, String statut, String statutCommande, long vendeurId) {
    }
    private record ExpeditionVerrouillee(long sousCommandeId, long commandeId, String statutSousCommande) {
    }
}
