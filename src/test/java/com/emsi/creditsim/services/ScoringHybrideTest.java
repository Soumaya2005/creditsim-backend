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

/** Combinaison du moteur de règles et de l'avis de l'IA (l'IA est simulée avec Mockito). */
class ScoringHybrideTest {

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

    private void iaRepond(int score, String decision) {
        when(ia.analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), any()))
                .thenReturn(Optional.of(new AvisIA(score, decision, "Profil stable.")));
    }

    private ResultatScoring bonDossier() {
        return scoring.evaluer(new BigDecimal("50000"), 60, new BigDecimal("15000"), BigDecimal.ZERO, 35, "CDI");
    }

    @Test
    void accordQuandLesReglesEtLIAAccordent() {
        iaRepond(80, "ACCORD");
        ResultatScoring r = bonDossier();
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.score()).isBetween(85, 92);          // moyenne de ~97 (règles) et 80 (IA)
        assertThat(r.motif()).contains("Avis de l'IA : ACCORD").contains("Profil stable.");
    }

    @Test
    void desaccordEntreReglesEtIAEnvoieEnEtudeManuelle() {
        iaRepond(30, "REFUS");
        ResultatScoring r = bonDossier();
        assertThat(r.statut()).isEqualTo(StatutDemande.EN_ETUDE);
        assertThat(r.motif()).contains("étude manuelle");
        assertThat(r.tauxPropose()).isNotNull();
    }

    @Test
    void iaIndisponibleLesReglesDecidentSeules() {
        when(ia.analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), any())).thenReturn(Optional.empty());
        ResultatScoring r = bonDossier();
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.motif()).contains("Analyse IA indisponible");
    }

    @Test
    void iaDesactiveeParLAdministrateurNEstPasAppelee() {
        when(parametres.getDouble(eq(ParametreScoringService.IA_ACTIVEE), anyDouble())).thenReturn(0.0);
        ResultatScoring r = bonDossier();
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        verify(ia, never()).analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), any());
    }

    @Test
    void unRefusDesReglesNEstJamaisDiscuteParLIA() {
        // Âge de 70 ans : refus des règles, l'IA n'est même pas interrogée
        ResultatScoring r = scoring.evaluer(new BigDecimal("50000"), 60, new BigDecimal("15000"), BigDecimal.ZERO, 70, "CDI");
        assertThat(r.statut()).isEqualTo(StatutDemande.REFUSEE);
        verify(ia, never()).analyser(any(), anyInt(), any(), any(), anyInt(), anyString(), any());
    }
}
