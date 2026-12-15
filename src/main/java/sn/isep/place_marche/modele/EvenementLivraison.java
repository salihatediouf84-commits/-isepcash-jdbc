package sn.isep.place_marche.modele;

import java.time.LocalDateTime;

public record EvenementLivraison(StatutSuivi statut, LocalDateTime horodatage,
                                 String commentaire) {
}
