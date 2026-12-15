package sn.isep.place_marche.modele;

import java.math.BigDecimal;

public record LigneAchat(long offreId, long boutiqueId, int quantite,
                         BigDecimal prix, BigDecimal tauxCommission) {
    public LigneAchat {
        if (offreId < 1 || boutiqueId < 1 || quantite < 1
                || prix == null || prix.signum() < 0
                || tauxCommission == null || tauxCommission.signum() < 0
                || tauxCommission.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Ligne d'achat invalide.");
        }
    }
}
