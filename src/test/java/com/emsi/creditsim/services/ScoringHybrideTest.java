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

/**
 * Scoring hybride : le moteur de règles calcule le score, la décision et le taux ;
 * l'IA ne sert qu'à rédiger la justification (elle reçoit le score et la décision du moteur).
 */
class ScoringHybrideTest {

    private ParametreScoringService parametres;
    private AnalyseIAService ia;
    private ScoringHybride scoring;

    @BeforeEach
    void preparer() {
        parametres = mock(ParametreScoringService.class);
        when(parametres.getDouble(anyString(), anyDouble())).thenAnswer(invocation -> (Double) invocation.getArgument(1));
        ia = mock(AnalyseIAService.class);
        scoring = new ScoringHybride(new MoteurRegleScoring(parametres), ia, parametres);
    }

    private void iaRepond(AvisIA avis) {
        when(ia.analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), anyDouble(), anyDouble(), anyInt(), anyString()))
                .thenReturn(Optional.of(avis));
    }

    private ResultatScoring evaluer(int age) {
        return scoring.evaluer(new BigDecimal("50000"), 60, new BigDecimal("15000"), new BigDecimal("2000"), age, "CDI");
    }

    @Test
    void leScoreVientDuMoteurDeReglesEtPasDeLIA() {
        iaRepond(new AvisIA(82, "ACCORD", "Profil stable.", null, null, new BigDecimal("7.00")));
        ResultatScoring r = evaluer(35);
        // Avec les nouvelles règles, ce dossier obtient 100 (endettement très bas, CDI)
        assertThat(r.score()).isEqualTo(100);
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.tauxPropose()).isEqualByComparingTo("7.00");
        assertThat(r.motif()).contains("Analyse de l'IA : Profil stable.");
    }

    @Test
    void laMensualiteDeLIAEstIgnoreeParLeMoteurDeRegles() {
        iaRepond(new AvisIA(80, "ACCORD", "Ok.", new BigDecimal("500.00"), new BigDecimal("10.00"), new BigDecimal("7.00")));
        ResultatScoring r = evaluer(35);
        assertThat(r.tauxEndettement()).isEqualByComparingTo("19.93");
        assertThat(r.motif()).doesNotContain("mensualité corrigée");
        assertThat(r.motif()).contains("Analyse de l'IA : Ok.");
    }

    @Test
    void leTauxProposeVientDuMoteurDeReglesEtPasDeLIA() {
        iaRepond(new AvisIA(70, "ACCORD", "", null, null, new BigDecimal("25.00")));
        ResultatScoring r = evaluer(35);
        assertThat(r.tauxPropose()).isEqualByComparingTo("7.00");
    }

    @Test
    void unRefusDeLIANeForcePasLeRefusDuMoteurDeRegles() {
        iaRepond(new AvisIA(30, "REFUS", "Risque élevé.", null, null, null));
        ResultatScoring r = evaluer(35);
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.motif()).contains("Analyse de l'IA : Risque élevé.");
    }

    @Test
    void uneEtudeDeLIANeForcePasENEtude() {
        iaRepond(new AvisIA(55, "ETUDE", "À revoir.", null, null, new BigDecimal("9.50")));
        ResultatScoring r = evaluer(35);
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.motif()).contains("Analyse de l'IA : À revoir.");
    }

    @Test
    void ageHorsLimitesResteUnRefusDuMoteurDeReglesMemeSiLIAAccorde() {
        iaRepond(new AvisIA(90, "ACCORD", "Très bon dossier.", null, null, new BigDecimal("7.00")));
        ResultatScoring r = evaluer(70);
        assertThat(r.statut()).isEqualTo(StatutDemande.REFUSEE);
        assertThat(r.tauxPropose()).isNull();
        assertThat(r.motif()).contains("Analyse de l'IA : Très bon dossier.");
    }

    @Test
    void iaIndisponibleLesReglesDecidentSeules() {
        when(ia.analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), anyDouble(), anyDouble(), anyInt(), anyString()))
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
        verify(ia, never()).analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), anyDouble(), anyDouble(), anyInt(), anyString());
    }
}