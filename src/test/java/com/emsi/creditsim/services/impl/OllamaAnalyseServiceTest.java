package com.emsi.creditsim.services.impl;

import com.emsi.creditsim.services.AvisIA;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class OllamaAnalyseServiceTest {

    @Test
    void litUneReponseJsonComplete() {
        Optional<AvisIA> avis = OllamaAnalyseService.lireAvis(
                "{\"taux_propose\": 7.5, \"mensualite\": 1002.5, \"taux_endettement\": 20.05, \"score\": 82, \"decision\": \"ACCORD\", \"justification\": \"Revenus stables et endettement faible.\"}");
        assertThat(avis).isPresent();
        assertThat(avis.get().score()).isEqualTo(82);
        assertThat(avis.get().decision()).isEqualTo("ACCORD");
        assertThat(avis.get().justification()).isEqualTo("Revenus stables et endettement faible.");
        assertThat(avis.get().tauxPropose()).isEqualByComparingTo("7.5");
        assertThat(avis.get().mensualite()).isEqualByComparingTo("1002.5");
        assertThat(avis.get().tauxEndettement()).isEqualByComparingTo("20.05");
    }

    @Test
    void tolereLesGuillemetsEchappesEtLaDecisionEnMinuscules() {
        Optional<AvisIA> avis = OllamaAnalyseService.lireAvis(
                "{\"score\": \"45\", \"decision\": \"refus\", \"justification\": \"Le client dit \\\"stable\\\".\"}");
        assertThat(avis).isPresent();
        assertThat(avis.get().score()).isEqualTo(45);
        assertThat(avis.get().decision()).isEqualTo("REFUS");
        assertThat(avis.get().justification()).contains("\"stable\"");
    }

    @Test
    void ramenelScoreEntre0Et100EtUneDecisionInconnueEnEtude() {
        Optional<AvisIA> avis = OllamaAnalyseService.lireAvis("{\"score\": 150, \"decision\": \"PEUT-ETRE\"}");
        assertThat(avis).isPresent();
        assertThat(avis.get().score()).isEqualTo(100);
        assertThat(avis.get().decision()).isEqualTo("ETUDE");
        assertThat(avis.get().justification()).isEmpty();
        assertThat(avis.get().mensualite()).isNull();
        assertThat(avis.get().tauxPropose()).isNull();
    }

    @Test
    void tauxProposeNullEnCasDeRefus() {
        Optional<AvisIA> avis = OllamaAnalyseService.lireAvis(
                "{\"taux_propose\": null, \"mensualite\": 990.06, \"score\": 20, \"decision\": \"REFUS\"}");
        assertThat(avis).isPresent();
        assertThat(avis.get().tauxPropose()).isNull();
        assertThat(avis.get().mensualite()).isEqualByComparingTo("990.06");
    }

    @Test
    void reponseSansScoreEstInexploitable() {
        assertThat(OllamaAnalyseService.lireAvis("Je ne peux pas répondre.")).isEmpty();
    }

    @Test
    void lePromptContientLesDonneesDuDossier() {
        String prompt = OllamaAnalyseService.construirePrompt(new BigDecimal("50000"), 60, new BigDecimal("15000"),
                BigDecimal.ZERO, 35, "CDI", 7.0, 40.0);
        assertThat(prompt).contains("35 ans").contains("CDI").contains("60 mois").contains("JSON")
                .contains("7.00 %").contains("1 - (1 + t)");
    }

    @Test
    void ollamaInjoignableDonneUnResultatVide() {
        // Aucun serveur sur ce port : la connexion est refusée, le service ne lève pas d'exception
        OllamaAnalyseService service = new OllamaAnalyseService("http://localhost:9", "llama3", 2);
        Optional<AvisIA> avis = service.analyser(new BigDecimal("50000"), 60, new BigDecimal("15000"),
                BigDecimal.ZERO, 35, "CDI", 7.0, 40.0);
        assertThat(avis).isEmpty();
    }
}
