package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.DocumentCommercial;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.LigneDocument;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class DocumentDaoJdbc {
    public DocumentCommercial facture(Connection cx, long clientId, long commandeId) throws SQLException {
        String sql = "SELECT c.numero,c.cree_le,c.sous_total,u.nom,a.ligne1,a.ville,"
                + "p.nom AS produit,lc.quantite,lc.prix_unitaire,lc.sous_total AS ligne_total,"
                + "lc.commission,lc.montant_vendeur "
                + "FROM commande c JOIN utilisateur u ON u.id=c.utilisateur_id "
                + "JOIN adresse a ON a.id=c.adresse_id "
                + "JOIN sous_commande sc ON sc.commande_id=c.id "
                + "JOIN ligne_commande lc ON lc.sous_commande_id=sc.id "
                + "JOIN offre o ON o.id=lc.offre_id JOIN produit p ON p.id=o.produit_id "
                + "WHERE c.id=? AND c.utilisateur_id=? ORDER BY sc.id,lc.id";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, commandeId);
            ps.setLong(2, clientId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Facture introuvable pour ce client.");
                String numero = rs.getString("numero");
                LocalDateTime date = rs.getTimestamp("cree_le").toLocalDateTime();
                BigDecimal total = rs.getBigDecimal("sous_total");
                String destinataire = rs.getString("nom") + " — " + rs.getString("ligne1")
                        + ", " + rs.getString("ville");
                List<LigneDocument> lignes = new ArrayList<>();
                do {
                    lignes.add(ligne(rs));
                } while (rs.next());
                return document("Facture client", numero, date, destinataire, lignes, total);
            }
        }
    }

    public DocumentCommercial bonPreparation(Connection cx, long vendeurId, long sousCommandeId)
            throws SQLException {
        String sql = "SELECT sc.numero,c.numero AS commande,c.cree_le,u.nom,a.ligne1,a.ville,"
                + "p.nom AS produit,lc.quantite,lc.prix_unitaire,lc.sous_total AS ligne_total,"
                + "lc.commission,lc.montant_vendeur,sc.sous_total "
                + "FROM sous_commande sc JOIN boutique b ON b.id=sc.boutique_id "
                + "JOIN commande c ON c.id=sc.commande_id "
                + "JOIN utilisateur u ON u.id=c.utilisateur_id "
                + "JOIN adresse a ON a.id=c.adresse_id "
                + "JOIN ligne_commande lc ON lc.sous_commande_id=sc.id "
                + "JOIN offre o ON o.id=lc.offre_id JOIN produit p ON p.id=o.produit_id "
                + "WHERE sc.id=? AND b.utilisateur_id=? ORDER BY lc.id";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, sousCommandeId);
            ps.setLong(2, vendeurId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Bon de preparation introuvable.");
                String numero = rs.getString("numero");
                LocalDateTime date = rs.getTimestamp("cree_le").toLocalDateTime();
                String destinataire = "Commande " + rs.getString("commande") + " — "
                        + rs.getString("nom") + ", " + rs.getString("ligne1") + ", " + rs.getString("ville");
                BigDecimal total = rs.getBigDecimal("sous_total");
                List<LigneDocument> lignes = new ArrayList<>();
                do {
                    lignes.add(ligne(rs));
                } while (rs.next());
                return document("Bon de preparation", numero, date, destinataire, lignes, total);
            }
        }
    }

    public DocumentCommercial etiquette(Connection cx, long vendeurId, long expeditionId)
            throws SQLException {
        String sql = "SELECT e.numero_suivi,e.expediee_le,c.numero AS commande,"
                + "b.nom AS boutique,u.nom,a.ligne1,a.ville "
                + "FROM expedition e JOIN sous_commande sc ON sc.id=e.sous_commande_id "
                + "JOIN boutique b ON b.id=sc.boutique_id "
                + "JOIN commande c ON c.id=sc.commande_id "
                + "JOIN utilisateur u ON u.id=c.utilisateur_id "
                + "JOIN adresse a ON a.id=c.adresse_id "
                + "WHERE e.id=? AND b.utilisateur_id=?";
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, expeditionId);
            ps.setLong(2, vendeurId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ErreurMetierException("Etiquette introuvable ou non autorisee.");
                String tracking = rs.getString("numero_suivi");
                String destinat = rs.getString("nom") + " — " + rs.getString("ligne1")
                        + ", " + rs.getString("ville");
                String contenu = "Expediteur : " + rs.getString("boutique")
                        + " | Commande : " + rs.getString("commande");
                List<LigneDocument> lignes = List.of(new LigneDocument(contenu, 1,
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
                return new DocumentCommercial("Etiquette d'expedition", tracking,
                        rs.getTimestamp("expediee_le").toLocalDateTime(), destinat,
                        lignes, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
            }
        }
    }

    public DocumentCommercial releve(Connection cx, long vendeurId, LocalDate debut, LocalDate fin)
            throws SQLException {
        String sql = "SELECT c.numero AS numero_commande,c.cree_le,p.nom AS produit,lc.quantite,lc.prix_unitaire,"
                + "lc.sous_total AS ligne_total,lc.commission,lc.montant_vendeur "
                + "FROM ligne_commande lc JOIN sous_commande sc ON sc.id=lc.sous_commande_id "
                + "JOIN boutique b ON b.id=sc.boutique_id JOIN commande c ON c.id=sc.commande_id "
                + "JOIN offre o ON o.id=lc.offre_id JOIN produit p ON p.id=o.produit_id "
                + "WHERE b.utilisateur_id=? AND c.statut IN ('PAYEE','LIVREE') "
                + "AND c.cree_le>=? AND c.cree_le<? ORDER BY c.cree_le,lc.id";
        List<LigneDocument> lignes = new ArrayList<>();
        BigDecimal brut = BigDecimal.ZERO;
        BigDecimal commissions = BigDecimal.ZERO;
        BigDecimal net = BigDecimal.ZERO;
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setLong(1, vendeurId);
            ps.setObject(2, debut.atStartOfDay());
            ps.setObject(3, fin.plusDays(1).atStartOfDay());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LigneDocument ligne = ligne(rs);
                    lignes.add(new LigneDocument(rs.getString("numero_commande") + " - " + ligne.description(),
                            ligne.quantite(), ligne.prixUnitaire(), ligne.total(),
                            ligne.commission(), ligne.netVendeur()));
                    brut = brut.add(ligne.total());
                    commissions = commissions.add(ligne.commission());
                    net = net.add(ligne.netVendeur());
                }
            }
        }
        String numero = "RELEVE-" + debut + "-" + fin;
        return new DocumentCommercial("Releve vendeur", numero, LocalDateTime.now(),
                "Periode du " + debut + " au " + fin, lignes, brut, commissions, net);
    }

    private LigneDocument ligne(ResultSet rs) throws SQLException {
        return new LigneDocument(rs.getString("produit"), rs.getInt("quantite"),
                rs.getBigDecimal("prix_unitaire"), rs.getBigDecimal("ligne_total"),
                rs.getBigDecimal("commission"), rs.getBigDecimal("montant_vendeur"));
    }

    private DocumentCommercial document(String titre, String numero, LocalDateTime date,
                                        String destinataire, List<LigneDocument> lignes,
                                        BigDecimal total) {
        BigDecimal commissions = lignes.stream().map(LigneDocument::commission)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal net = lignes.stream().map(LigneDocument::netVendeur)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        return new DocumentCommercial(titre, numero, date, destinataire, lignes,
                total.setScale(2, RoundingMode.HALF_UP), commissions, net);
    }
}
