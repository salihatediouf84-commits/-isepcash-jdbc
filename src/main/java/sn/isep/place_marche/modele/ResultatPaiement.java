package sn.isep.place_marche.modele;

import java.math.BigDecimal;

public record ResultatPaiement(String transactionId, BigDecimal montant, StatutPaiement statut,
                               String reference) {
}
