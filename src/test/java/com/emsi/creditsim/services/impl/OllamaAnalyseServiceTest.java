package com.emsi.creditsim.services.impl;

import com.emsi.creditsim.services.AvisIA;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Lecture de la réponse du modèle et comportement quand Ollama est indisponible (aucun serveur lancé). */
class OllamaAnalyseServiceTest {

    // Port fermé : la connexion est refusée tout de suite, comme si Ollama n'était pas démarré.
    private final OllamaAnalyseService service =
            new OllamaAnalyseService("http://localhost:1", "modele", "assistant", 5);

    @Test
    void lireAvisExtraitToutesLesValeursDuJson() {
        String json = "{\"taux_propose\": 7.5, \"mensualite\": 1000.50, \"taux_endettement\": 20.5, "
                + "\"score\": 85, \"decision\": \"ACCORD\", \"justification\": \"Dossier solide.\"}";

        Optional<AvisIA> avis = OllamaAnalyseService.lireAvis(json);

        assertThat(avis).isPresent();
        assertThat(avis.get().score()).isEqualTo(85);
        assertThat(avis.get().decision()).isEqualTo("ACCORD");
        assertThat(avis.get().justification()).isEqualTo("Dossier solide.");
        assertThat(avis.get().tauxPropose()).isEqualByComparingTo("7.5");
        assertThat(avis.get().mensualite()).isEqualByComparingTo("1000.50");
        assertThat(avis.get().tauxEndettement()).isEqualByComparingTo("20.5");
    }

    @Test
    void lireAvisSansScoreEstVide() {
        assertThat(OllamaAnalyseService.lireAvis("{\"decision\": \"ACCORD\"}")).isEmpty();
        assertThat(OllamaAnalyseService.lireAvis("n'importe quoi")).isEmpty();
    }

    @Test
    void lireAvisBorneLeScoreEntreZeroEtCent() {
        assertThat(OllamaAnalyseService.lireAvis("{\"score\": 250}").orElseThrow().score()).isEqualTo(100);
    }

    @Test
    void lireAvisReconnaitUnRefusEtUneDecisionInconnueDevientEtude() {
        assertThat(OllamaAnalyseService.lireAvis("{\"score\": 20, \"decision\": \"refus\"}").orElseThrow().decision())
                .isEqualTo("REFUS");
        assertThat(OllamaAnalyseService.lireAvis("{\"score\": 50, \"decision\": \"peut-etre\"}").orElseThrow().decision())
                .isEqualTo("ETUDE");
        assertThat(OllamaAnalyseService.lireAvis("{\"score\": 50}").orElseThrow().decision()).isEqualTo("ETUDE");
    }

    @Test
    void lireAvisAccepteLesNombresEntreGuillemetsEtLesValeursNulles() {
        AvisIA avis = OllamaAnalyseService.lireAvis(
                "{\"score\": \"60\", \"taux_propose\": null, \"mensualite\": \"950.5\"}").orElseThrow();

        assertThat(avis.score()).isEqualTo(60);
        assertThat(avis.tauxPropose()).isNull();
        assertThat(avis.mensualite()).isEqualByComparingTo(new BigDecimal("950.5"));
    }

    @Test
    void lePromptContientLesChiffresDuDossier() {
        String prompt = OllamaAnalyseService.construirePrompt(new BigDecimal("50000"), 60,
                new BigDecimal("15000"), new BigDecimal("1000"), 35, "CDI", 7.0, 40.0, 85, "ACCORD");

        assertThat(prompt).contains("35 ans").contains("CDI").contains("50000.00").contains("60 mois")
                .contains("7.00").contains("40.00").contains("85").contains("ACCORD");
    }

    @Test
    void lAssistantRepondUnMessageDExcuseQuandOllamaEstIndisponible() {
        assertThat(service.callOllama("Bonjour")).contains("indisponible");
    }

    @Test
    void lAnalyseDuScoringEstVideQuandOllamaEstIndisponible() {
        Optional<AvisIA> avis = service.analyser(new BigDecimal("50000"), 60, new BigDecimal("15000"),
                BigDecimal.ZERO, 35, "CDI", 7.0, 40.0, 85, "ACCORD");

        assertThat(avis).isEmpty();
    }
}