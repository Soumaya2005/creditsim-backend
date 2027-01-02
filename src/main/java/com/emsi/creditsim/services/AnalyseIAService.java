package com.emsi.creditsim.services;

import java.math.BigDecimal;
import java.util.Optional;

public interface AnalyseIAService {

    Optional<AvisIA> analyser(BigDecimal montant, int dureeMois, BigDecimal revenusMensuels,
                              BigDecimal chargesMensuelles, int age, String situationPro,
                              double tauxBase, double seuilEndettement,
                              int scoreMoteur, String decisionMoteur);
}