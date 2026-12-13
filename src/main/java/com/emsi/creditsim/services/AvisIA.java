package com.emsi.creditsim.services;

/**
 * Avis rendu par le modèle d'IA sur un dossier.
 *
 * @param score         de 0 (risque très élevé) à 100 (risque très faible)
 * @param decision      ACCORD, REFUS ou ETUDE
 * @param justification explication courte en français
 */
public record AvisIA(int score, String decision, String justification) {
}
