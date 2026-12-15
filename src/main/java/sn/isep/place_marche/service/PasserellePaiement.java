package sn.isep.place_marche.service;

import sn.isep.place_marche.modele.ResultatPaiement;

import java.math.BigDecimal;

public interface PasserellePaiement {
    ResultatPaiement initier(String cleIdempotence, BigDecimal montant);
    ResultatPaiement verifier(String transactionId);
    ResultatPaiement rembourser(String transactionId, BigDecimal montant);
}
