package sn.isep.place_marche.modele;

import java.math.BigDecimal;
import java.util.Map;

public record CritereRecherche(
        String texte,
        Long categorieId,
        BigDecimal prixMinimum,
        BigDecimal prixMaximum,
        Long boutiqueId,
        String marque,
        Map<String, String> attributs,
        boolean disponible,
        BigDecimal noteMinimum,
        TriCatalogue tri,
        int page,
        int taillePage) {

    public CritereRecherche {
        texte = texte == null ? "" : texte.trim();
        marque = marque == null || marque.isBlank() ? null : marque.trim();
        attributs = attributs == null ? Map.of() : Map.copyOf(attributs);
        tri = tri == null ? TriCatalogue.PERTINENCE : tri;
        if (categorieId != null && categorieId < 1
                || boutiqueId != null && boutiqueId < 1) {
            throw new IllegalArgumentException("La categorie ou le vendeur est invalide.");
        }
        if (prixMinimum != null && prixMinimum.signum() < 0
                || prixMaximum != null && prixMaximum.signum() < 0
                || prixMinimum != null && prixMaximum != null
                && prixMinimum.compareTo(prixMaximum) > 0) {
            throw new IllegalArgumentException("Fourchette de prix invalide.");
        }
        if (noteMinimum != null
                && (noteMinimum.signum() < 0 || noteMinimum.compareTo(BigDecimal.valueOf(5)) > 0)) {
            throw new IllegalArgumentException("La note minimum doit etre comprise entre 0 et 5.");
        }
        if (page < 0 || taillePage < 1 || taillePage > 50) {
            throw new IllegalArgumentException("Pagination invalide (taille autorisee : 1 a 50).");
        }
        Math.multiplyExact(page, taillePage);
        for (Map.Entry<String, String> attribut : attributs.entrySet()) {
            if (attribut.getKey().isBlank() || attribut.getValue().isBlank()) {
                throw new IllegalArgumentException("Les attributs de recherche ne doivent pas etre vides.");
            }
        }
    }

    public int offset() {
        return Math.multiplyExact(page, taillePage);
    }
}
