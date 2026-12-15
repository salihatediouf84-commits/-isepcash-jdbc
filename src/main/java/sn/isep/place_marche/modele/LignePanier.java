package sn.isep.place_marche.modele;

public record LignePanier(long offreId, long boutiqueId, int quantite) {
    public LignePanier {
        if (offreId < 1 || boutiqueId < 1 || quantite < 1) {
            throw new IllegalArgumentException("Ligne de panier invalide.");
        }
    }
}
