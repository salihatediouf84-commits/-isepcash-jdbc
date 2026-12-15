package sn.isep.place_marche.modele;

public final class StockInsuffisantException extends ErreurMetierException {
    public StockInsuffisantException(long offreId) {
        super("Le stock disponible est insuffisant pour l'offre " + offreId + ".");
    }

    public StockInsuffisantException() {
        super("Le stock disponible est insuffisant.");
    }
}
