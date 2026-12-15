package sn.isep.isepcash;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

public class Main {
    public static void main(String[] args) throws Exception {
        ConnexionBD bd = ConnexionBD.depuisFichier("db.properties");
        try (Connection cx = bd.ouvrir()) {
            DatabaseMetaData meta = cx.getMetaData();
            System.out.println("Connecte a " + meta.getDatabaseProductName()
                    + " " + meta.getDatabaseProductVersion());
        }

        GestionComptes gestion = new GestionComptes(bd);
        gestion.creerTable();
        for (String colonne : gestion.colonnes()) {
            System.out.println(colonne);
        }

        Compte[] comptes = {
                new Compte("771234567", "Awa Diop", "STD", 200000),
                new Compte("781112233", "Moussa Fall", "PRM", 300000),
                new Compte("701234500", "Fatou Sarr", "MAR", 15000),
                new Compte("761010101", "Ibrahima Ndiaye", "STD", 0),
                new Compte("751112222", "Khady Ba", "PRM", 0),
                new Compte("771234567", "Doublon", "STD", 0)
        };
        for (Compte compte : comptes) {
            System.out.println(gestion.ajouter(compte));
        }

        for (Compte compte : gestion.lister()) {
            System.out.println(compte);
        }

        System.out.println("Recherche 781112233 : " + gestion.trouver("781112233"));
        System.out.println("Recherche 700000000 : " + gestion.trouver("700000000"));

        System.out.println("Comptes STD :");
        for (Compte compte : gestion.listerParType("STD")) {
            System.out.println(compte);
        }

        System.out.println("Solde >= 100000 :");
        for (Compte compte : gestion.soldeAuMoins(100000)) {
            System.out.println(compte);
        }

        for (Map.Entry<String, long[]> entree : gestion.statistiquesParType().entrySet()) {
            long[] valeurs = entree.getValue();
            System.out.println(entree.getKey() + " : " + valeurs[0]
                    + " compte(s), " + valeurs[1] + " FCFA");
        }

        System.out.println("Depot sur 761010101 : "
                + gestion.deposer("761010101", 50000) + " ligne(s)");
        System.out.println("Depot sur 700000000 : "
                + gestion.deposer("700000000", 50000) + " ligne(s)");
        System.out.println("Nouveau titulaire : "
                + gestion.changerTitulaire("701234500", "Fatou Sarr Diallo") + " ligne(s)");
        System.out.println("Bonus PRM : " + gestion.bonusParType("PRM", 1000) + " ligne(s)");

        for (Compte compte : gestion.lister()) {
            System.out.println(compte);
        }

        System.out.println("Suppression 751112222 : "
                + gestion.supprimer("751112222") + " ligne(s)");
        System.out.println("Suppression 751112222 : "
                + gestion.supprimer("751112222") + " ligne(s)");
        gestion.deposer("701234500", -15000);
        System.out.println("Soldes nuls supprimes : " + gestion.supprimerSoldesNuls());

        for (Compte compte : gestion.lister()) {
            System.out.println(compte);
        }

        gestion.ajouterColonne("email VARCHAR(100)");
        gestion.ajouterColonne("ville VARCHAR(40) NOT NULL DEFAULT 'Dakar'");
        gestion.modifierColonne("titulaire VARCHAR(120) NOT NULL");
        gestion.renommerColonne("email", "courriel");

        for (String colonne : gestion.colonnes()) {
            System.out.println(colonne);
        }

        try (Connection cx = bd.ouvrir();
             Statement st = cx.createStatement()) {
            st.executeUpdate("UPDATE compte SET ville = 'Thies', courriel = 'awa.diop@isep.sn'"
                    + " WHERE numero = '771234567'");
            try (var rs = st.executeQuery("SELECT numero, titulaire, ville, courriel FROM compte")) {
                while (rs.next()) {
                    System.out.println(rs.getString("numero") + " "
                            + rs.getString("titulaire") + " "
                            + rs.getString("ville") + " "
                            + rs.getString("courriel"));
                }
            }
        }

        gestion.supprimerColonne("courriel");
        System.out.println("Apres DROP COLUMN :");
        for (String colonne : gestion.colonnes()) {
            System.out.println(colonne);
        }
        for (Compte compte : gestion.lister()) {
            System.out.println(compte);
        }
    }
}
