package sn.isep.place_marche.modele;

import java.math.BigDecimal;
import java.util.Objects;

public final class Offre {
    private final long id;
    private final long produitId;
    private final long boutiqueId;
    private final BigDecimal prix;
    private final int stockPhysique;
    private final int stockReserve;
    private final boolean active;
    private final EtatOffre etat;

    public Offre(long id, long produitId, long boutiqueId, BigDecimal prix,
                 int stockPhysique, int stockReserve, boolean active, EtatOffre etat) {
        if (id < 0 || produitId < 1 || boutiqueId < 1 || stockPhysique < 0
                || stockReserve < 0 || stockReserve > stockPhysique) {
            throw new IllegalArgumentException("Identifiants ou quantites de stock invalides.");
        }
        this.id = id;
        this.produitId = produitId;
        this.boutiqueId = boutiqueId;
        this.prix = Objects.requireNonNull(prix, "prix");
        if (prix.signum() < 0) {
            throw new IllegalArgumentException("Le prix ne peut pas etre negatif.");
        }
        this.stockPhysique = stockPhysique;
        this.stockReserve = stockReserve;
        this.active = active;
        this.etat = Objects.requireNonNull(etat, "etat");
    }

    public int stockDisponible() {
        return stockPhysique - stockReserve;
    }

    public long id() { return id; }
    public long produitId() { return produitId; }
    public long boutiqueId() { return boutiqueId; }
    public BigDecimal prix() { return prix; }
    public int stockPhysique() { return stockPhysique; }
    public int stockReserve() { return stockReserve; }
    public boolean active() { return active; }
    public EtatOffre etat() { return etat; }
}
