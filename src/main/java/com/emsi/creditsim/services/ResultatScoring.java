package com.emsi.creditsim.services;

import com.emsi.creditsim.enums.StatutDemande;

import java.math.BigDecimal;

/**
 * Résultat du moteur de règles.
 *
 * @param score            de 0 (risque maximal) à 100
 * @param statut           ACCEPTEE (accord), REFUSEE (refus) ou EN_ETUDE (étude manuelle) : décision préliminaire
 * @param tauxPropose      taux annuel proposé en % (null en cas de refus)
 * @param tauxEndettement  (charges + mensualité) / revenus, en %
 * @param motif            explication lisible de la décision
 */
public record ResultatScoring(int score, StatutDemande statut, BigDecimal tauxPropose,
                              BigDecimal tauxEndettement, String motif) {
}
