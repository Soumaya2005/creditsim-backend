package com.emsi.creditsim.services;

import java.math.BigDecimal;

/**
 * Résultat de l'analyse faite par le modèle d'IA : ses calculs et son jugement.
 *
 * @param score           de 0 (risque très élevé) à 100 (risque très faible)
 * @param decision        ACCORD, REFUS ou ETUDE
 * @param justification   explication courte en français
 * @param mensualite      mensualité calculée par l'IA (null si absente de sa réponse)
 * @param tauxEndettement taux d'endettement calculé par l'IA, en % (null si absent)
 * @param tauxPropose     taux annuel proposé par l'IA, en % (null si absent ou en cas de refus)
 */
public record AvisIA(int score, String decision, String justification,
                     BigDecimal mensualite, BigDecimal tauxEndettement, BigDecimal tauxPropose) {
}
