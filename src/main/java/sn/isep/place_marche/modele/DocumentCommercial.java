package sn.isep.place_marche.modele;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record DocumentCommercial(String titre, String numero, LocalDateTime date,
                                 String destinataire, List<LigneDocument> lignes,
                                 BigDecimal total, BigDecimal totalCommissions,
                                 BigDecimal totalNet) {
    public DocumentCommercial {
        lignes = List.copyOf(lignes);
    }
}
