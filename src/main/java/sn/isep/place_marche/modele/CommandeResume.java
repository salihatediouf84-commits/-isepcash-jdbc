package sn.isep.place_marche.modele;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CommandeResume(long id, String numero, StatutCommande statut,
                             BigDecimal total, LocalDateTime creeLe) {
}
