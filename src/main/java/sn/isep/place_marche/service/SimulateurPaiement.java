package sn.isep.place_marche.service;

import sn.isep.place_marche.modele.ErreurMetierException;
import sn.isep.place_marche.modele.ResultatPaiement;
import sn.isep.place_marche.modele.StatutPaiement;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public class SimulateurPaiement implements PasserellePaiement {
    private final ConcurrentMap<String, ResultatPaiement> parCle = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, String> cleParTransaction = new ConcurrentHashMap<>();

    @Override
    public ResultatPaiement initier(String cleIdempotence, BigDecimal montant) {
        if (cleIdempotence == null || cleIdempotence.isBlank()
                || montant == null || montant.signum() <= 0) {
            throw new ErreurMetierException("Reference ou montant de paiement invalide.");
        }
        return parCle.compute(cleIdempotence, (cle, existant) -> {
            if (existant != null) {
                if (existant.montant().compareTo(montant) != 0) {
                    throw new ErreurMetierException("La cle de paiement est deja associee a un autre montant.");
                }
                return existant;
            }
            String transactionId = "SIM-" + UUID.randomUUID();
            cleParTransaction.put(transactionId, cle);
            return new ResultatPaiement(transactionId, montant, StatutPaiement.ACCEPTE, cle);
        });
    }

    @Override
    public ResultatPaiement verifier(String transactionId) {
        String cle = cleParTransaction.get(transactionId);
        if (cle == null) throw new ErreurMetierException("Transaction de paiement inconnue.");
        return parCle.get(cle);
    }

    @Override
    public ResultatPaiement rembourser(String transactionId, BigDecimal montant) {
        String cle = cleParTransaction.get(transactionId);
        if (cle == null) throw new ErreurMetierException("Transaction de paiement inconnue.");
        return parCle.compute(cle, (key, precedent) -> {
            if (precedent.montant().compareTo(montant) != 0) {
                throw new ErreurMetierException("Le montant du remboursement ne correspond pas au paiement.");
            }
            if (precedent.statut() == StatutPaiement.REMBOURSE) return precedent;
            if (precedent.statut() != StatutPaiement.ACCEPTE) {
                throw new ErreurMetierException("Seul un paiement accepte peut etre rembourse.");
            }
            return new ResultatPaiement(transactionId, montant, StatutPaiement.REMBOURSE,
                    precedent.reference());
        });
    }
}
