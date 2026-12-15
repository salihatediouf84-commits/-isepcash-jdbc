package sn.isep.place_marche.modele;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReleveVendeur(LocalDate debut, LocalDate fin,
                            BigDecimal chiffreAffairesBrut,
                            BigDecimal commissions, BigDecimal montantNet) {
}
