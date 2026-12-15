package sn.isep.place_marche.service;

import sn.isep.place_marche.dao.UtilisateurDaoJdbc;
import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.RoleUtilisateur;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.util.ConnexionProvider;
import sn.isep.place_marche.util.HachageMotsDePasse;

import java.util.Locale;
import java.util.regex.Pattern;

import static sn.isep.place_marche.util.TransactionsJdbc.executer;

public class CompteService {
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private final ConnexionProvider connexions;
    private final UtilisateurDaoJdbc utilisateurs;

    public CompteService(ConnexionProvider connexions) {
        this(connexions, new UtilisateurDaoJdbc());
    }

    CompteService(ConnexionProvider connexions, UtilisateurDaoJdbc utilisateurs) {
        this.connexions = connexions;
        this.utilisateurs = utilisateurs;
    }

    public long inscrireClient(String nom, String email, char[] motDePasse, String telephone) {
        validerTexte(nom, "Le nom");
        validerTexte(telephone, "Le telephone");
        String emailNormalise = normaliserEmail(email);
        String hash = HachageMotsDePasse.hacher(motDePasse);
        return executer(connexions, cx -> utilisateurs.creer(cx, nom.trim(), emailNormalise,
                telephone.trim(), hash, RoleUtilisateur.CLIENT));
    }

    public Utilisateur connecter(String email, char[] motDePasse) {
        String emailNormalise = normaliserEmail(email);
        if (motDePasse == null || motDePasse.length == 0) {
            throw new ErreurMetierException("Saisissez votre mot de passe.");
        }
        try (var cx = connexions.ouvrir()) {
            UtilisateurDaoJdbc.UtilisateurParMotDePasse resultat =
                    utilisateurs.trouverParEmail(cx, emailNormalise);
            if (resultat == null || !HachageMotsDePasse.verifier(motDePasse, resultat.hash())) {
                throw new ErreurMetierException("Adresse e-mail ou mot de passe incorrect.");
            }
            return resultat.utilisateur();
        } catch (java.sql.SQLException ex) {
            throw new ErreurMetierException("La connexion au service de comptes a echoue.", ex);
        }
    }

    private static String normaliserEmail(String email) {
        if (email == null || !EMAIL.matcher(email.trim()).matches()) {
            throw new ErreurMetierException("Adresse e-mail invalide.");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static void validerTexte(String valeur, String champ) {
        if (valeur == null || valeur.trim().isEmpty()) {
            throw new ErreurMetierException(champ + " est obligatoire.");
        }
    }
}
