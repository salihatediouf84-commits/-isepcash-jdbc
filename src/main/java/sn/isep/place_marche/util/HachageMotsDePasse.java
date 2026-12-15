package sn.isep.place_marche.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

public final class HachageMotsDePasse {
    private static final int ITERATIONS = 210_000;
    private static final int TAILLE_BITS = 256;
    private static final int TAILLE_SEL = 16;
    private static final SecureRandom ALEATOIRE = new SecureRandom();

    private HachageMotsDePasse() {
    }

    public static String hacher(char[] motDePasse) {
        if (motDePasse == null || motDePasse.length < 8) {
            throw new IllegalArgumentException("Le mot de passe doit contenir au moins 8 caracteres.");
        }
        byte[] sel = new byte[TAILLE_SEL];
        ALEATOIRE.nextBytes(sel);
        byte[] cle = derive(motDePasse, sel, ITERATIONS);
        return "pbkdf2-sha256$" + ITERATIONS + "$"
                + Base64.getEncoder().encodeToString(sel) + "$"
                + Base64.getEncoder().encodeToString(cle);
    }

    public static boolean verifier(char[] motDePasse, String format) {
        if (motDePasse == null || format == null) {
            return false;
        }
        String[] parties = format.split("\\$", -1);
        if (parties.length != 4 || !"pbkdf2-sha256".equals(parties[0])) {
            return false;
        }
        try {
            int iterations = Integer.parseInt(parties[1]);
            if (iterations < 100_000 || iterations > 2_000_000) {
                return false;
            }
            byte[] sel = Base64.getDecoder().decode(parties[2]);
            byte[] attendu = Base64.getDecoder().decode(parties[3]);
            byte[] obtenu = derive(motDePasse, sel, iterations);
            return java.security.MessageDigest.isEqual(attendu, obtenu);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static byte[] derive(char[] motDePasse, byte[] sel, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(motDePasse, sel, iterations, TAILLE_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("PBKDF2 indisponible.", ex);
        } finally {
            spec.clearPassword();
        }
    }
}
