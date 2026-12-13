package com.emsi.creditsim.services;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Analyse d'un dossier par un modèle d'IA : mensualité, taux d'endettement, score, décision et taux proposé.
 * Renvoie un résultat vide si l'IA est indisponible ou répond mal.
 */
public interface AnalyseIAService {

    Optional<AvisIA> analyser(BigDecimal montant, int dureeMois, BigDecimal revenusMensuels,
                              BigDecimal chargesMensuelles, int age, String situationPro,
                              double tauxBase, double seuilEndettement);
}
