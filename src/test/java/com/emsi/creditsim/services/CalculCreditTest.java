package com.emsi.creditsim.services;

import com.emsi.creditsim.services.impl.CalculCredit;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class CalculCreditTest {

    @Test
    void mensualiteSansInteretsEstLeCapitalDiviseParLaDuree() {
        BigDecimal m = CalculCredit.mensualite(new BigDecimal("12000"), 12, BigDecimal.ZERO);
        assertThat(m).isEqualByComparingTo("1000.00");
    }

    @Test
    void mensualiteAvecInteretsSuitLaFormuleDuPret() {
        // 100 000 DH sur 20 ans (240 mois) à 6 % par an : 716,43 DH par mois
        BigDecimal m = CalculCredit.mensualite(new BigDecimal("100000"), 240, new BigDecimal("6"));
        assertThat(m).isEqualByComparingTo("716.43");
    }
}
