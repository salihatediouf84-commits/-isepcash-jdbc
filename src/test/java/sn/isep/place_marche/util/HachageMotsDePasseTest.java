package sn.isep.place_marche.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HachageMotsDePasseTest {
    @Test
    void hachageAvecSelEtVerification() {
        char[] secret = "mot-de-passe-solide".toCharArray();
        String premier = HachageMotsDePasse.hacher(secret);
        String second = HachageMotsDePasse.hacher(secret);

        assertNotEquals(premier, second);
        assertTrue(HachageMotsDePasse.verifier(secret, premier));
        assertFalse(HachageMotsDePasse.verifier("incorrect".toCharArray(), premier));
    }
}
