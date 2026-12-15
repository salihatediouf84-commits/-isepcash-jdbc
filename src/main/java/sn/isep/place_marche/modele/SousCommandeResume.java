package sn.isep.place_marche.modele;

import java.math.BigDecimal;

public record SousCommandeResume(long id, long commandeId, String numero,
                                 StatutSousCommande statut, BigDecimal total) {
}
