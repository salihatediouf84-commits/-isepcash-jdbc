package sn.isep.place_marche.modele;

public class ErreurMetierException extends RuntimeException {
    public ErreurMetierException(String message) {
        super(message);
    }

    public ErreurMetierException(String message, Throwable cause) {
        super(message, cause);
    }
}
