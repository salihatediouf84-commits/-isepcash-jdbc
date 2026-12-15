package sn.isep.place_marche.outil;

import sn.isep.isepcash.ConnexionBD;
import sn.isep.place_marche.util.HachageMotsDePasse;

import java.io.Console;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

public final class PeuplementDemo {
    private static final String DOMAINE_DEMO = "@place-marche.local";
    private static final int STOCK_INITIAL = 5_000;

    private PeuplementDemo() {
    }

    public static void main(String[] args) throws IOException, SQLException {
        int nombreClients = lireNombreClients(args);
        char[] motDePasse = lireMotDePasse();
        try {
            Resultat resultats;
            try (Connection cx = ConnexionBD.depuisFichier("db.properties").ouvrir()) {
                cx.setAutoCommit(false);
                try {
                    utilisateur(cx, "Administrateur demo",
                            "admin.demo" + DOMAINE_DEMO, "770000000", "ADMIN", motDePasse);
                    long vendeurAId = utilisateur(cx, "Vendeur demo A",
                            "vendeur.a.demo" + DOMAINE_DEMO, "770000001", "VENDEUR", motDePasse);
                    long vendeurBId = utilisateur(cx, "Vendeur demo B",
                            "vendeur.b.demo" + DOMAINE_DEMO, "770000002", "VENDEUR", motDePasse);

                    long boutiqueAId = boutique(cx, vendeurAId, "Boutique demo A");
                    long boutiqueBId = boutique(cx, vendeurBId, "Boutique demo B");
                    long informatiqueId = categorie(cx, "Informatique");
                    long maisonId = categorie(cx, "Maison");
                    long sportId = categorie(cx, "Sport");
                    long casqueId = produit(cx, informatiqueId, "Casque audio demo", "DemoSound");
                    long clavierId = produit(cx, informatiqueId, "Clavier mecanique demo", "DemoKeys");
                    long lampeId = produit(cx, maisonId, "Lampe de bureau demo", "DemoHome");
                    long gourdeId = produit(cx, sportId, "Gourde de sport demo", "DemoSport");

                    List<OffreDemo> offres = List.of(
                            offre(cx, boutiqueAId, casqueId, "Casque audio demo", new BigDecimal("24900.00")),
                            offre(cx, boutiqueBId, casqueId, "Casque audio demo", new BigDecimal("25900.00")),
                            offre(cx, boutiqueAId, clavierId, "Clavier mecanique demo",
                                    new BigDecimal("32900.00")),
                            offre(cx, boutiqueBId, lampeId, "Lampe de bureau demo", new BigDecimal("14900.00")),
                            offre(cx, boutiqueBId, gourdeId, "Gourde de sport demo", new BigDecimal("7900.00")));

                    for (int numero = 1; numero <= nombreClients; numero++) {
                        String email = String.format(Locale.ROOT, "client.%04d%s", numero, DOMAINE_DEMO);
                        long clientId = utilisateur(cx, "Client demo " + numero, email,
                                String.format(Locale.ROOT, "771%06d", numero), "CLIENT", motDePasse);
                        adresse(cx, clientId);
                        panier(cx, clientId);
                    }
                    cx.commit();
                    resultats = new Resultat(boutiqueAId, boutiqueBId, offres, nombreClients);
                } catch (SQLException | RuntimeException ex) {
                    try {
                        cx.rollback();
                    } catch (SQLException rollbackErreur) {
                        ex.addSuppressed(rollbackErreur);
                    }
                    throw ex;
                }
            }

            System.out.println("Peuplement de demonstration termine.");
            System.out.println("Comptes provisionnes: admin.demo" + DOMAINE_DEMO
                    + ", vendeur.a.demo" + DOMAINE_DEMO + ", vendeur.b.demo" + DOMAINE_DEMO
                    + " et " + resultats.nombreClients() + " client(s) client.0001"
                    + DOMAINE_DEMO + " a client." + String.format(Locale.ROOT, "%04d",
                    resultats.nombreClients()) + DOMAINE_DEMO + ".");
            System.out.println("Mot de passe commun: celui saisi pour ce lancement.");
            System.out.println("Boutiques: " + resultats.boutiqueAId() + ", " + resultats.boutiqueBId());
            System.out.println("Offres pour l'injecteur de charge:");
            for (OffreDemo offre : resultats.offres()) {
                System.out.println("  offreId=" + offre.id() + " | " + offre.produit()
                        + " | " + offre.prix() + " FCFA");
            }
        } finally {
            java.util.Arrays.fill(motDePasse, '\0');
        }
    }

    private static int lireNombreClients(String[] args) {
        if (args.length == 0) return 20;
        if (args.length != 2 || !"--clients".equals(args[0])) {
            throw new IllegalArgumentException("Usage: PeuplementDemo [--clients nombre]");
        }
        try {
            int nombre = Integer.parseInt(args[1]);
            if (nombre < 1 || nombre > 500) throw new NumberFormatException();
            return nombre;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Le nombre de clients doit etre compris entre 1 et 500.", ex);
        }
    }

    private static char[] lireMotDePasse() {
        Console console = System.console();
        char[] motDePasse = console == null
                ? motDePasseDepuisEnvironnement()
                : console.readPassword("Mot de passe demo (8 caracteres minimum): ");
        if (motDePasse == null || motDePasse.length < 8) {
            if (motDePasse != null) java.util.Arrays.fill(motDePasse, '\0');
            throw new IllegalArgumentException(
                    "Saisissez un mot de passe demo d'au moins 8 caracteres "
                            + "ou definissez PLACE_MARCHE_DEMO_PASSWORD.");
        }
        return motDePasse;
    }

    private static char[] motDePasseDepuisEnvironnement() {
        String valeur = System.getenv("PLACE_MARCHE_DEMO_PASSWORD");
        return valeur == null ? null : valeur.toCharArray();
    }

    private static long utilisateur(Connection cx, String nom, String email, String telephone,
                                    String role, char[] motDePasse) throws SQLException {
        Long id = null;
        String roleExistant = null;
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT id,role FROM utilisateur WHERE email=?")) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    id = rs.getLong("id");
                    roleExistant = rs.getString("role");
                }
            }
        }
        if (id != null && !role.equals(roleExistant)) {
            throw new SQLException("Le compte demo " + email + " existe avec un role inattendu.");
        }

        String hash = HachageMotsDePasse.hacher(motDePasse);
        if (id == null) {
            try (PreparedStatement ps = cx.prepareStatement(
                    "INSERT INTO utilisateur (nom,email,mot_de_passe_hash,telephone,role) "
                            + "VALUES (?,?,?,?,?)",
                    PreparedStatement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, nom);
                ps.setString(2, email);
                ps.setString(3, hash);
                ps.setString(4, telephone);
                ps.setString(5, role);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (!rs.next()) throw new SQLException("Identifiant utilisateur non retourne.");
                    id = rs.getLong(1);
                }
            }
        } else {
            try (PreparedStatement ps = cx.prepareStatement(
                    "UPDATE utilisateur SET nom=?,mot_de_passe_hash=?,telephone=? WHERE id=?")) {
                ps.setString(1, nom);
                ps.setString(2, hash);
                ps.setString(3, telephone);
                ps.setLong(4, id);
                ps.executeUpdate();
            }
        }
        return id;
    }

    private static long boutique(Connection cx, long vendeurId, String nom) throws SQLException {
        Long id = null;
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT id FROM boutique WHERE utilisateur_id=?")) {
            ps.setLong(1, vendeurId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) id = rs.getLong(1);
            }
        }
        if (id == null) {
            try (PreparedStatement ps = cx.prepareStatement(
                    "INSERT INTO boutique (utilisateur_id,nom,description,coordonnees_reversement,statut) "
                            + "VALUES (?,?,?,?,'VALIDEE')",
                    PreparedStatement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, vendeurId);
                ps.setString(2, nom);
                ps.setString(3, "Boutique creee pour les essais locaux.");
                ps.setString(4, "DEMO-" + vendeurId);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (!rs.next()) throw new SQLException("Identifiant boutique non retourne.");
                    id = rs.getLong(1);
                }
            }
        } else {
            try (PreparedStatement ps = cx.prepareStatement(
                    "UPDATE boutique SET nom=?,description=?,statut='VALIDEE' WHERE id=?")) {
                ps.setString(1, nom);
                ps.setString(2, "Boutique creee pour les essais locaux.");
                ps.setLong(3, id);
                ps.executeUpdate();
            }
        }
        return id;
    }

    private static long categorie(Connection cx, String nom) throws SQLException {
        Long id = trouverId(cx, "SELECT id FROM categorie WHERE nom=? "
                + "AND categorie_parente_id IS NULL ORDER BY id LIMIT 1", nom);
        if (id != null) return id;
        try (PreparedStatement ps = cx.prepareStatement(
                "INSERT INTO categorie (nom,categorie_parente_id) VALUES (?,NULL)",
                PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, nom);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Identifiant categorie non retourne.");
                return rs.getLong(1);
            }
        }
    }

    private static long produit(Connection cx, long categorieId, String nom, String marque)
            throws SQLException {
        Long id = null;
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT id FROM produit WHERE categorie_id=? AND nom=? AND marque=? ORDER BY id LIMIT 1")) {
            ps.setLong(1, categorieId);
            ps.setString(2, nom);
            ps.setString(3, marque);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) id = rs.getLong(1);
            }
        }
        if (id != null) return id;
        try (PreparedStatement ps = cx.prepareStatement(
                "INSERT INTO produit (categorie_id,nom,description,marque) VALUES (?,?,?,?)",
                PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, categorieId);
            ps.setString(2, nom);
            ps.setString(3, "Produit de demonstration pour tests locaux.");
            ps.setString(4, marque);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Identifiant produit non retourne.");
                return rs.getLong(1);
            }
        }
    }

    private static OffreDemo offre(Connection cx, long boutiqueId, long produitId, String nom,
                                   BigDecimal prix) throws SQLException {
        Long id = null;
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT id FROM offre WHERE boutique_id=? AND produit_id=? AND etat='NEUF'")) {
            ps.setLong(1, boutiqueId);
            ps.setLong(2, produitId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) id = rs.getLong(1);
            }
        }
        if (id == null) {
            try (PreparedStatement ps = cx.prepareStatement(
                    "INSERT INTO offre (produit_id,boutique_id,prix,stock_physique,seuil_alerte,etat,active) "
                            + "VALUES (?,?,?,?,?,'NEUF',TRUE)",
                    PreparedStatement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, produitId);
                ps.setLong(2, boutiqueId);
                ps.setBigDecimal(3, prix);
                ps.setInt(4, STOCK_INITIAL);
                ps.setInt(5, 10);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (!rs.next()) throw new SQLException("Identifiant offre non retourne.");
                    id = rs.getLong(1);
                }
            }
            try (PreparedStatement ps = cx.prepareStatement(
                    "INSERT INTO mouvement_stock (offre_id,type,quantite,reference) "
                            + "VALUES (?,'ENTREE',?,'peuplement-demo')")) {
                ps.setLong(1, id);
                ps.setInt(2, STOCK_INITIAL);
                ps.executeUpdate();
            }
        } else {
            try (PreparedStatement ps = cx.prepareStatement(
                    "UPDATE offre SET prix=?,seuil_alerte=10,active=TRUE WHERE id=?")) {
                ps.setBigDecimal(1, prix);
                ps.setLong(2, id);
                ps.executeUpdate();
            }
        }
        return new OffreDemo(id, nom, prix);
    }

    private static void adresse(Connection cx, long utilisateurId) throws SQLException {
        Long id = null;
        try (PreparedStatement ps = cx.prepareStatement(
                "SELECT id FROM adresse WHERE utilisateur_id=? AND libelle='Adresse demo' ORDER BY id LIMIT 1")) {
            ps.setLong(1, utilisateurId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) id = rs.getLong(1);
            }
        }
        try (PreparedStatement ps = cx.prepareStatement(
                "UPDATE adresse SET par_defaut=FALSE WHERE utilisateur_id=?")) {
            ps.setLong(1, utilisateurId);
            ps.executeUpdate();
        }
        if (id == null) {
            try (PreparedStatement ps = cx.prepareStatement(
                    "INSERT INTO adresse (utilisateur_id,libelle,ligne1,ville,code_postal,par_defaut) "
                            + "VALUES (?,'Adresse demo','1 rue de la Demo','Dakar','00000',TRUE)")) {
                ps.setLong(1, utilisateurId);
                ps.executeUpdate();
            }
        } else {
            try (PreparedStatement ps = cx.prepareStatement(
                    "UPDATE adresse SET ligne1='1 rue de la Demo',ville='Dakar',"
                            + "code_postal='00000',par_defaut=TRUE WHERE id=?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
        }
    }

    private static void panier(Connection cx, long utilisateurId) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(
                "INSERT INTO panier (utilisateur_id) VALUES (?) "
                        + "ON DUPLICATE KEY UPDATE utilisateur_id=VALUES(utilisateur_id)")) {
            ps.setLong(1, utilisateurId);
            ps.executeUpdate();
        }
    }

    private static Long trouverId(Connection cx, String sql, String parametre) throws SQLException {
        try (PreparedStatement ps = cx.prepareStatement(sql)) {
            ps.setString(1, parametre);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    private record OffreDemo(long id, String produit, BigDecimal prix) {
    }

    private record Resultat(long boutiqueAId, long boutiqueBId,
                            List<OffreDemo> offres, int nombreClients) {
    }
}
