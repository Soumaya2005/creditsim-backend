package com.emsi.creditsim.controllers;

import com.emsi.creditsim.dtos.SimulationRequest;
import com.emsi.creditsim.dtos.SimulationResponse;
import com.emsi.creditsim.services.ParametreScoringService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Simulateur public : le taux vient des paramètres, les montants sont cohérents entre eux. */
class SimulationControllerTest {

    @Test
    void laSimulationUtiliseLeTauxDeBaseDesParametres() {
        ParametreScoringService parametres = mock(ParametreScoringService.class);
        when(parametres.getDouble(eq(ParametreScoringService.TAUX_BASE), anyDouble())).thenReturn(8.0);
        SimulationController controleur = new SimulationController(parametres);

        SimulationResponse reponse = controleur.simuler(new SimulationRequest(new BigDecimal("100000"), 120));

        assertThat(reponse.tauxAnnuel().doubleValue()).isEqualTo(8.0);
        assertThat(reponse.montant()).isEqualByComparingTo("100000");
        assertThat(reponse.dureeMois()).isEqualTo(120);
        assertThat(reponse.mensualite()).isPositive();
    }

    @Test
    void leCoutTotalEstLaMensualiteMultipliee_parLaDuree_etLeCoutDuCreditEnDecoule() {
        ParametreScoringService parametres = mock(ParametreScoringService.class);
        when(parametres.getDouble(eq(ParametreScoringService.TAUX_BASE), anyDouble())).thenReturn(7.0);
        SimulationController controleur = new SimulationController(parametres);

        SimulationResponse reponse = controleur.simuler(new SimulationRequest(new BigDecimal("50000"), 60));

        BigDecimal attenduTotal = reponse.mensualite().multiply(BigDecimal.valueOf(60));
        assertThat(reponse.coutTotal()).isEqualByComparingTo(attenduTotal);
        assertThat(reponse.coutCredit()).isEqualByComparingTo(attenduTotal.subtract(new BigDecimal("50000")));
        assertThat(reponse.coutCredit()).isPositive();
    }
}
