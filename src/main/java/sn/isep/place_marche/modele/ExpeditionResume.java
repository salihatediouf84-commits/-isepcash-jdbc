package sn.isep.place_marche.modele;

import java.time.LocalDateTime;

public record ExpeditionResume(long id, long sousCommandeId, String transporteur,
                               String numeroSuivi, LocalDateTime expedieeLe) {
}
