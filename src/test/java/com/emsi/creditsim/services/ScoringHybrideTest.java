package com.emsi.creditsim.services;

import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.services.impl.MoteurRegleScoring;
import com.emsi.creditsim.services.impl.ScoringHybride;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Scoring piloté par l'IA (simulée avec Mockito) avec vérification de ses calculs. */
class ScoringHybrideTest {

    // 50 000 DH sur 60 mois à 7 % : mensualité exacte = 990,06 DH
    private static final BigDecimal MENSUALITE_EXACTE = new BigDecimal("990.06");

    private ParametreScoringService parametres;
    private AnalyseIAService ia;
    private ScoringHybride scoring;

    @BeforeEach
    void preparer() {
        parametres = mock(ParametreScoringService.class);
        // Valeurs par défaut : seuil 40 %, taux 7 %, âges 21-65, IA activée (1)
        when(parametres.getDouble(anyString(), anyDouble())).thenAnswer(invocation -> (Double) invocation.getArgument(1));
        ia = mock(AnalyseIAService.class);
        scoring = new ScoringHybride(new MoteurRegleScoring(parametres), ia, parametres);
    }

    private void iaRepond(AvisIA avis) {
        when(ia.analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), anyDouble(), anyDouble()))
                .thenReturn(Optional.of(avis));
    }

    private ResultatScoring evaluer(int age) {
        return scoring.evaluer(new BigDecimal("50000"), 60, new BigDecimal("15000"), new BigDecimal("2000"), age, "CDI");
    }

    @Test
    void lIADecideEtSesCalculsCorrectsSontRetenus() {
        iaRepond(new AvisIA(82, "ACCORD", "Profil stable.", MENSUALITE_EXACTE, new BigDecimal("19.93"), new BigDecimal("7.00")));
        ResultatScoring r = evaluer(35);
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.score()).isEqualTo(82);
        assertThat(r.tauxPropose()).isEqualByComparingTo("7.00");
        assertThat(r.tauxEndettement()).isEqualByComparingTo("19.93");
        assertThat(r.motif()).contains("vérifiée").contains("Profil stable.");
    }

    @Test
    void uneMensualiteFausseDeLIAEstCorrigeeParLeCode() {
        iaRepond(new AvisIA(80, "ACCORD", "Ok.", new BigDecimal("500.00"), new BigDecimal("10.00"), new BigDecimal("7.00")));
        ResultatScoring r = evaluer(35);
        assertThat(r.motif()).contains("mensualité corrigée").contains("500,00");
        // endettement recalculé avec la mensualité exacte : (2000 + 990,06) / 15000
        assertThat(r.tauxEndettement()).isEqualByComparingTo("19.93");
    }

    @Test
    void leTauxProposeParLIAEstBorne() {
        iaRepond(new AvisIA(70, "ACCORD", "", null, null, new BigDecimal("25.00")));
        assertThat(evaluer(35).tauxPropose()).isEqualByComparingTo("12.00");   // taux de base 7 + 5 points au maximum
    }

    @Test
    void refusDeLIAPasDeTaux() {
        iaRepond(new AvisIA(30, "REFUS", "Risque élevé.", MENSUALITE_EXACTE, null, null));
        ResultatScoring r = evaluer(35);
        assertThat(r.statut()).isEqualTo(StatutDemande.REFUSEE);
        assertThat(r.tauxPropose()).isNull();
    }

    @Test
    void etudeDeLIAEnvoieAuGestionnaire() {
        iaRepond(new AvisIA(55, "ETUDE", "À revoir.", MENSUALITE_EXACTE, null, new BigDecimal("9.50")));
        assertThat(evaluer(35).statut()).isEqualTo(StatutDemande.EN_ETUDE);
    }

    @Test
    void ageHorsLimitesResteUnRefusMemeSiLIAAccorde() {
        iaRepond(new AvisIA(90, "ACCORD", "Très bon dossier.", MENSUALITE_EXACTE, null, new BigDecimal("7.00")));
        ResultatScoring r = evaluer(70);
        assertThat(r.statut()).isEqualTo(StatutDemande.REFUSEE);
        assertThat(r.tauxPropose()).isNull();
        assertThat(r.motif()).contains("hors des limites");
    }

    @Test
    void iaIndisponibleLesReglesDecidentSeules() {
        when(ia.analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), anyDouble(), anyDouble()))
                .thenReturn(Optional.empty());
        ResultatScoring r = evaluer(35);
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.motif()).contains("Analyse IA indisponible");
    }

    @Test
    void iaDesactiveeParLAdministrateurNEstPasAppelee() {
        when(parametres.getDouble(eq(ParametreScoringService.IA_ACTIVEE), anyDouble())).thenReturn(0.0);
        ResultatScoring r = evaluer(35);
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        verify(ia, never()).analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), anyDouble(), anyDouble());
    }
}
