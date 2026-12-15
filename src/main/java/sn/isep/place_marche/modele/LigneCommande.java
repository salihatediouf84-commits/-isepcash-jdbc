package sn.isep.place_marche.modele;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record LigneCommande(long offreId, int quantite, BigDecimal prixUnitaire) {
    public LigneCommande {
        if (offreId < 1 || quantite < 1 || prixUnitaire == null || prixUnitaire.signum() < 0) {
            throw new IllegalArgumentException("Ligne de commande invalide.");
        }
    }

    public BigDecimal sousTotal() {
        return prixUnitaire.multiply(BigDecimal.valueOf(quantite)).setScale(2, RoundingMode.HALF_UP);
    }
}
