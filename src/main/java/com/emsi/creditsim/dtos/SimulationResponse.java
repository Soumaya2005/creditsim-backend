package com.emsi.creditsim.dtos;

import java.math.BigDecimal;

/** Résultat d'une simulation : mensualité, coût total et coût du crédit au taux de base. */
public record SimulationResponse(
        BigDecimal montant,
        Integer dureeMois,
        BigDecimal tauxAnnuel,
        BigDecimal mensualite,
        BigDecimal coutTotal,
        BigDecimal coutCredit) {
}
