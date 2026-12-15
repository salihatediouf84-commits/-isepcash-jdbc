package sn.isep.place_marche.modele;

import java.math.BigDecimal;

public record LigneDocument(String description, int quantite, BigDecimal prixUnitaire,
                            BigDecimal total, BigDecimal commission, BigDecimal netVendeur) {
}
