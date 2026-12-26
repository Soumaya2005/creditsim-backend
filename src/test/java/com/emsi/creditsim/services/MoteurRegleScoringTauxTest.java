package com.emsi.creditsim.services;

import com.emsi.creditsim.services.impl.MoteurRegleScoring;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Taux proposé selon le score, et prise en compte des paramètres modifiés par l'administrateur. */
class MoteurRegleScoringTauxTest {

    private ParametreScoringService parametres;
    private MoteurRegleScoring moteur;

    @BeforeEach
    void preparer() {
        parametres = mock(ParametreScoringService.class);
        when(parametres.getDouble(anyString(), anyDouble())).thenAnswer(invocation -> (Double) invocation.getArgument(1));
        moteur = new MoteurRegleScoring(parametres);
    }

    @Test
    void leTauxAugmenteQuandLeScoreBaisse() {
        assertThat(moteur.tauxPourScore(100)).isEqualByComparingTo("7.00");
        assertThat(moteur.tauxPourScore(80)).isEqualByComparingTo("7.00");
        assertThat(moteur.tauxPourScore(79)).isEqualByComparingTo("8.00");
        assertThat(moteur.tauxPourScore(60)).isEqualByComparingTo("8.00");
        assertThat(moteur.tauxPourScore(59)).isEqualByComparingTo("9.50");
        assertThat(moteur.tauxPourScore(0)).isEqualByComparingTo("9.50");
    }

    @Test
    void leTauxDeBaseModifieParLAdministrateurEstUtilise() {
        when(parametres.getDouble(ParametreScoringService.TAUX_BASE, 7.0)).thenReturn(5.0);

        assertThat(moteur.tauxPourScore(90)).isEqualByComparingTo("5.00");
        assertThat(moteur.tauxPourScore(50)).isEqualByComparingTo("7.50");
    }

    @Test
    void unSeuilDEndettementPlusBasRefuseUnDossierQuiEtaitAccepte() {
        BigDecimal montant = new BigDecimal("50000");
        BigDecimal revenus = new BigDecimal("5000");
        BigDecimal charges = new BigDecimal("500");

        // Mensualité d'environ 990 DH : endettement d'environ 30 % avec ces charges.
        ResultatScoring parDefaut = moteur.evaluer(montant, 60, revenus, charges, 35, "CDI");
        when(parametres.getDouble(ParametreScoringService.SEUIL_ENDETTEMENT_MAX, 40.0)).thenReturn(20.0);
        ResultatScoring seuilStrict = moteur.evaluer(montant, 60, revenus, charges, 35, "CDI");

        assertThat(seuilStrict.score()).isLessThan(parDefaut.score());
        assertThat(seuilStrict.motif()).contains("supérieur au seuil");
    }

    @Test
    void lesLimitesDAgeModifieesParLAdministrateurSontRespectees() {
        BigDecimal montant = new BigDecimal("50000");
        BigDecimal revenus = new BigDecimal("15000");

        ResultatScoring avant = moteur.evaluer(montant, 60, revenus, BigDecimal.ZERO, 22, "CDI");
        when(parametres.getDouble(ParametreScoringService.AGE_MIN, 21.0)).thenReturn(25.0);
        ResultatScoring apres = moteur.evaluer(montant, 60, revenus, BigDecimal.ZERO, 22, "CDI");

        assertThat(avant.motif()).doesNotContain("hors des limites");
        assertThat(apres.motif()).contains("hors des limites");
        assertThat(apres.tauxPropose()).isNull();
    }
}
