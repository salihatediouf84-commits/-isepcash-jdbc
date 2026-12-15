package sn.isep.place_marche.modele;

public final class StockDisponible {
    private int physique;
    private int reserve;

    public StockDisponible(int physique, int reserve) {
        if (physique < 0 || reserve < 0 || reserve > physique) {
            throw new IllegalArgumentException("Quantites de stock invalides.");
        }
        this.physique = physique;
        this.reserve = reserve;
    }

    public synchronized int disponible() {
        return physique - reserve;
    }

    public synchronized void reserver(int quantite) {
        if (quantite < 1 || quantite > disponible()) {
            throw new StockInsuffisantException();
        }
        reserve += quantite;
    }

    public synchronized void liberer(int quantite) {
        if (quantite < 1 || quantite > reserve) {
            throw new ErreurMetierException("Quantite de liberation invalide.");
        }
        reserve -= quantite;
    }

    public synchronized void ajuster(int nouveauStockPhysique) {
        if (nouveauStockPhysique < reserve) {
            throw new ErreurMetierException("Le stock physique ne peut pas etre inferieur au stock reserve.");
        }
        physique = nouveauStockPhysique;
    }
}
