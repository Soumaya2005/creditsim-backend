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
 * Scoring hybride (nouvelle architecture) :
 *  - le moteur de règles calcule le score, la décision et le taux ;
 *  - l'IA ne sert qu'à rédiger la justification (elle ne peut plus modifier le score/statut/taux).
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
        when(ia.analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), anyDouble(), anyDouble()))
                .thenReturn(Optional.of(avis));
    }

    private ResultatScoring evaluer(int age) {
        return scoring.evaluer(new BigDecimal("50000"), 60, new BigDecimal("15000"), new BigDecimal("2000"), age, "CDI");
    }

    // ---------- Nouvelle logique : le moteur de règles décide ----------

    @Test
    void leScoreVientDuMoteurDeReglesEtPasDeLIA() {
        // L'IA propose 82, mais le moteur de règles calcule 90 pour ce dossier
        iaRepond(new AvisIA(82, "ACCORD", "Profil stable.", null, null, new BigDecimal("7.00")));
        ResultatScoring r = evaluer(35);
        assertThat(r.score()).isEqualTo(90);
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.tauxPropose()).isEqualByComparingTo("7.00");
        assertThat(r.motif()).contains("Analyse de l'IA : Profil stable.");
    }

    @Test
    void laMensualiteDeLIAEstIgnoreeParLeMoteurDeRegles() {
        // L'IA annonce une mensualité fausse, le moteur de règles l'ignore complètement
        iaRepond(new AvisIA(80, "ACCORD", "Ok.", new BigDecimal("500.00"), new BigDecimal("10.00"), new BigDecimal("7.00")));
        ResultatScoring r = evaluer(35);
        // Le taux d'endettement vient du moteur de règles : (2000 + mensualité exacte) / 15000 ≈ 19,93 %
        assertThat(r.tauxEndettement()).isEqualByComparingTo("19.93");
        assertThat(r.motif()).doesNotContain("mensualité corrigée");
        assertThat(r.motif()).contains("Analyse de l'IA : Ok.");
    }

    @Test
    void leTauxProposeVientDuMoteurDeReglesEtPasDeLIA() {
        // L'IA propose 25 %, mais le taux vient du moteur de règles (taux de base 7 % borné)
        iaRepond(new AvisIA(70, "ACCORD", "", null, null, new BigDecimal("25.00")));
        ResultatScoring r = evaluer(35);
        assertThat(r.tauxPropose()).isEqualByComparingTo("7.00");
    }

    @Test
    void unRefusDeLIANeForcePasLeRefusDuMoteurDeRegles() {
        // L'IA refuse, mais le moteur de règles accepte ce dossier
        iaRepond(new AvisIA(30, "REFUS", "Risque élevé.", null, null, null));
        ResultatScoring r = evaluer(35);
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.motif()).contains("Analyse de l'IA : Risque élevé.");
    }

    @Test
    void uneEtudeDeLIANeForcePasENEtude() {
        // L'IA demande une étude, mais le moteur de règles accepte
        iaRepond(new AvisIA(55, "ETUDE", "À revoir.", null, null, new BigDecimal("9.50")));
        ResultatScoring r = evaluer(35);
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.motif()).contains("Analyse de l'IA : À revoir.");
    }

    @Test
    void ageHorsLimitesResteUnRefusDuMoteurDeReglesMemeSiLIAAccorde() {
        // L'IA accorde, mais le moteur de règles refuse car l'âge est hors limites
        iaRepond(new AvisIA(90, "ACCORD", "Très bon dossier.", null, null, new BigDecimal("7.00")));
        ResultatScoring r = evaluer(70);
        assertThat(r.statut()).isEqualTo(StatutDemande.REFUSEE);
        assertThat(r.tauxPropose()).isNull();
        assertThat(r.motif()).contains("Analyse de l'IA : Très bon dossier.");
    }

    // ---------- Tests inchangés (ils passaient déjà) ----------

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