package com.emsi.creditsim.services.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Formule de la mensualité d'un prêt à taux fixe : M = C * t / (1 - (1 + t)^-n). */
public final class CalculCredit {

    private CalculCredit() {
    }

    /**
     * @param montant       capital emprunté C
     * @param dureeMois     nombre de mensualités n
     * @param tauxAnnuelPct taux annuel en pourcentage (ex. 7.5 pour 7,5 %) ; t = taux / 100 / 12
     */
    public static BigDecimal mensualite(BigDecimal montant, int dureeMois, BigDecimal tauxAnnuelPct) {
        double c = montant.doubleValue();
        double t = tauxAnnuelPct.doubleValue() / 100.0 / 12.0;
        double m = t == 0 ? c / dureeMois : c * t / (1 - Math.pow(1 + t, -dureeMois));
        return BigDecimal.valueOf(m).setScale(2, RoundingMode.HALF_UP);
    }
}
