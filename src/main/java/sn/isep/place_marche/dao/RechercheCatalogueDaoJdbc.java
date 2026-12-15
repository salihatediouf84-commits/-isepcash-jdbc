package sn.isep.place_marche.dao;

import sn.isep.place_marche.modele.CritereRecherche;
import sn.isep.place_marche.modele.OffreRecherchee;
import sn.isep.place_marche.modele.ResultatRecherche;
import sn.isep.place_marche.modele.TriCatalogue;
import sn.isep.place_marche.modele.ValeurFacette;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RechercheCatalogueDaoJdbc {
    private static final String FROM = " FROM offre o "
            + "JOIN produit p ON p.id=o.produit_id "
            + "JOIN boutique b ON b.id=o.boutique_id "
            + "JOIN categorie c ON c.id=p.categorie_id "
            + "LEFT JOIN (SELECT lc.offre_id,AVG(a.note) AS note_moyenne "
            + "FROM avis a JOIN ligne_commande lc ON lc.id=a.ligne_commande_id "
            + "GROUP BY lc.offre_id) r ON r.offre_id=o.id ";

    public ResultatRecherche rechercher(Connection cx, CritereRecherche criteres) throws SQLException {
        Query filtre = filtrer(criteres, null, null);
        long total = compter(cx, filtre);
        List<OffreRecherchee> offres = lister(cx, criteres, filtre);
        Map<String, List<ValeurFacette>> facettes = facettes(cx, criteres);
        return new ResultatRecherche(offres, facettes, total, criteres.page(), criteres.taillePage());
    }

    private long compter(Connection cx, Query filtre) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement("SELECT COUNT(DISTINCT o.id)" + FROM + filtre.where)) {
            binder(ps, filtre.params);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private List<OffreRecherchee> lister(Connection cx, CritereRecherche c, Query filtre)
            throws SQLException {
        List<Object> params = new ArrayList<>();
        String score = "";
        if (!c.texte().isBlank()) {
            score = ",MATCH(p.nom,p.description) AGAINST (? IN BOOLEAN MODE) AS pertinence";
            params.add(c.texte());
        }
        params.addAll(filtre.params);
        String sql = "SELECT o.id AS offre_id,p.id AS produit_id,p.nom,p.marque,c.nom AS categorie,"
                + "b.id AS boutique_id,b.nom AS boutique,o.prix,"
                + "(o.stock_physique-o.stock_reserve) AS stock_disponible,"
                + "COALESCE(r.note_moyenne,0) AS note_moyenne" + score + FROM + filtre.where
                + " ORDER BY " + orderBy(c) + " LIMIT ? OFFSET ?";
        params.add(c.taillePage());
        params.add(c.offset());
        List<OffreRecherchee> offres = new ArrayList<>();
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            binder(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    offres.add(new OffreRecherchee(rs.getLong("offre_id"), rs.getLong("produit_id"),
                            rs.getString("nom"), rs.getString("marque"), rs.getString("categorie"),
                            rs.getLong("boutique_id"), rs.getString("boutique"),
                            rs.getBigDecimal("prix"), rs.getInt("stock_disponible"),
                            rs.getBigDecimal("note_moyenne")));
                }
            }
        }
        return offres;
    }

    private Map<String, List<ValeurFacette>> facettes(Connection cx, CritereRecherche c)
            throws SQLException {
        Map<String, List<ValeurFacette>> facettes = new LinkedHashMap<>();
        facettes.put("categorie", facetteSimple(cx, c, "categorie", null,
                "c.id,c.nom", "c.id,c.nom", "c.nom"));
        facettes.put("vendeur", facetteSimple(cx, c, "vendeur", null,
                "b.id,b.nom", "b.id,b.nom", "b.nom"));
        facettes.put("marque", facetteSimple(cx, c, "marque", null,
                "0,p.marque", "p.marque", "p.marque"));
        facettes.put("disponibilite", facetteDisponibilite(cx, c));
        facettes.put("prix", facettePrix(cx, c));
        facettes.put("note", facetteNote(cx, c));
        chargerFacettesAttributs(cx, c, facettes);
        return facettes;
    }

    private List<ValeurFacette> facetteSimple(Connection cx, CritereRecherche c, String ignorer,
                                               String attributIgnore, String colonnes,
                                               String groupBy, String orderBy) throws SQLException {
        Query filtre = filtrer(c, ignorer, attributIgnore);
        String sql = "SELECT " + colonnes + ",COUNT(DISTINCT o.id) AS compte" + FROM + filtre.where
                + " GROUP BY " + groupBy + " ORDER BY " + orderBy;
        List<ValeurFacette> valeurs = new ArrayList<>();
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            binder(ps, filtre.params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String valeur = rs.getString(2);
                    if (valeur != null) {
                        valeurs.add(new ValeurFacette(valeur, rs.getLong(1), rs.getLong(3)));
                    }
                }
            }
        }
        return valeurs;
    }

    private List<ValeurFacette> facetteDisponibilite(Connection cx, CritereRecherche c)
            throws SQLException {
        Query filtre = filtrer(c, "disponibilite", null);
        String sql = "SELECT CASE WHEN o.stock_physique>o.stock_reserve THEN 'Disponible' "
                + "ELSE 'Indisponible' END AS valeur,COUNT(DISTINCT o.id) AS compte"
                + FROM + filtre.where + " GROUP BY valeur ORDER BY valeur";
        List<ValeurFacette> valeurs = new ArrayList<>();
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            binder(ps, filtre.params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    valeurs.add(new ValeurFacette(rs.getString(1), 0, rs.getLong(2)));
                }
            }
        }
        return valeurs;
    }

    private List<ValeurFacette> facettePrix(Connection cx, CritereRecherche c) throws SQLException {
        Query filtre = filtrer(c, "prix", null);
        String sql = "SELECT FLOOR(o.prix/5000)*5000 AS debut, "
                + "CONCAT(FORMAT(FLOOR(o.prix/5000)*5000,0), ' - ', "
                + "FORMAT((FLOOR(o.prix/5000)+1)*5000,0)) AS plage, "
                + "COUNT(DISTINCT o.id) AS compte" + FROM + filtre.where
                + " GROUP BY debut,plage ORDER BY debut";
        List<ValeurFacette> valeurs = new ArrayList<>();
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            binder(ps, filtre.params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    valeurs.add(new ValeurFacette(rs.getString("plage"),
                            rs.getLong("debut"), rs.getLong("compte")));
                }
            }
        }
        return valeurs;
    }

    private List<ValeurFacette> facetteNote(Connection cx, CritereRecherche c) throws SQLException {
        Query filtre = filtrer(c, "note", null);
        String sql = "SELECT FLOOR(COALESCE(r.note_moyenne,0)) AS note, "
                + "COUNT(DISTINCT o.id) AS compte" + FROM + filtre.where
                + " GROUP BY note ORDER BY note DESC";
        List<ValeurFacette> valeurs = new ArrayList<>();
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            binder(ps, filtre.params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    valeurs.add(new ValeurFacette(rs.getString("note"),
                            rs.getLong("note"), rs.getLong("compte")));
                }
            }
        }
        return valeurs;
    }

    private void chargerFacettesAttributs(Connection cx, CritereRecherche c,
                                           Map<String, List<ValeurFacette>> facettes)
            throws SQLException {
        Query base = filtrer(c, "attribut", null);
        String sql = "SELECT DISTINCT ap.nom" + FROM
                + "JOIN produit_attribut pa ON pa.produit_id=p.id "
                + "JOIN attribut_produit ap ON ap.id=pa.attribut_id "
                + base.where + " ORDER BY ap.nom";
        List<String> noms = new ArrayList<>();
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            binder(ps, base.params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    noms.add(rs.getString(1));
                }
            }
        }
        for (String nom : noms) {
            Query filtre = filtrer(c, null, nom);
            String valeursSql = "SELECT pa.valeur,COUNT(DISTINCT o.id) AS compte" + FROM
                    + "JOIN produit_attribut pa ON pa.produit_id=p.id "
                    + "JOIN attribut_produit ap ON ap.id=pa.attribut_id "
                    + filtre.where + " AND ap.nom=? GROUP BY pa.valeur ORDER BY pa.valeur";
            List<ValeurFacette> valeurs = new ArrayList<>();
            List<Object> params = new ArrayList<>(filtre.params);
            params.add(nom);
            try (PreparedStatement ps = cx.prepareStatement(valeursSql)) {
                binder(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        valeurs.add(new ValeurFacette(rs.getString(1), 0, rs.getLong(2)));
                    }
                }
            }
            facettes.put("attribut:" + nom, valeurs);
        }
    }

    private Query filtrer(CritereRecherche c, String ignorer, String attributIgnore) {
        StringBuilder where = new StringBuilder("WHERE o.active=TRUE AND b.statut='VALIDEE'");
        List<Object> params = new ArrayList<>();
        if (!c.texte().isBlank()) {
            where.append(" AND MATCH(p.nom,p.description) AGAINST (? IN BOOLEAN MODE)");
            params.add(c.texte());
        }
        if (c.categorieId() != null && !"categorie".equals(ignorer)) {
            where.append(" AND p.categorie_id=?");
            params.add(c.categorieId());
        }
        if (c.prixMinimum() != null && !"prix".equals(ignorer)) {
            where.append(" AND o.prix>=?");
            params.add(c.prixMinimum());
        }
        if (c.prixMaximum() != null && !"prix".equals(ignorer)) {
            where.append(" AND o.prix<=?");
            params.add(c.prixMaximum());
        }
        if (c.boutiqueId() != null && !"vendeur".equals(ignorer)) {
            where.append(" AND o.boutique_id=?");
            params.add(c.boutiqueId());
        }
        if (c.marque() != null && !"marque".equals(ignorer)) {
            where.append(" AND p.marque=?");
            params.add(c.marque());
        }
        if (c.disponible() && !"disponibilite".equals(ignorer)) {
            where.append(" AND o.stock_physique>o.stock_reserve");
        }
        if (c.noteMinimum() != null && !"note".equals(ignorer)) {
            where.append(" AND COALESCE(r.note_moyenne,0)>=?");
            params.add(c.noteMinimum());
        }
        c.attributs().forEach((nom, valeur) -> {
            if (!"attribut".equals(ignorer) && !nom.equals(attributIgnore)) {
                where.append(" AND EXISTS (SELECT 1 FROM produit_attribut pa "
                        + "JOIN attribut_produit ap ON ap.id=pa.attribut_id "
                        + "WHERE pa.produit_id=p.id AND ap.nom=? AND pa.valeur=?)");
                params.add(nom);
                params.add(valeur);
            }
        });
        return new Query(where.toString(), params);
    }

    private String orderBy(CritereRecherche c) {
        return switch (c.tri()) {
            case PRIX_CROISSANT -> "o.prix ASC,o.id ASC";
            case PRIX_DECROISSANT -> "o.prix DESC,o.id DESC";
            case NOUVEAUTE -> "p.cree_le DESC,o.id DESC";
            case PERTINENCE -> c.texte().isBlank()
                    ? "p.cree_le DESC,o.id DESC"
                    : "pertinence DESC,o.id DESC";
        };
    }

    private void binder(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            ps.setObject(i + 1, params.get(i));
        }
    }

    private record Query(String where, List<Object> params) {
    }
}
