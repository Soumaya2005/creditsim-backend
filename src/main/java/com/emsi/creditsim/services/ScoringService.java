package com.emsi.creditsim.services;

import java.math.BigDecimal;

/** Évaluation du risque d'une demande de crédit. L'implémentation actuelle est un moteur de règles. */
public interface ScoringService {

    ResultatScoring evaluer(BigDecimal montant, int dureeMois, BigDecimal revenusMensuels,
                            BigDecimal chargesMensuelles, int age, String situationPro);
}
