package sn.isep.place_marche.modele;

import java.math.BigDecimal;

public record OffreRecherchee(long offreId, long produitId, String nomProduit,
                              String marque, String categorie, long boutiqueId,
                              String boutique, BigDecimal prix, int stockDisponible,
                              BigDecimal noteMoyenne) {
}
