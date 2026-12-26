package com.emsi.creditsim.controllers;

import com.emsi.creditsim.services.impl.OllamaAnalyseService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Assistant : la question du client est intégrée au prompt et la réponse du modèle est renvoyée telle quelle. */
class AssistantControllerTest {

    @Test
    void laQuestionEstEnvoyeeAuModeleEtLaReponseEstRenvoyee() {
        OllamaAnalyseService ollama = mock(OllamaAnalyseService.class);
        when(ollama.callOllama(anyString())).thenReturn("Le taux d'endettement est le rapport charges/revenus.");
        AssistantController controleur = new AssistantController();
        ReflectionTestUtils.setField(controleur, "ollamaService", ollama);

        ResponseEntity<Map<String, String>> reponse =
                controleur.ask(Map.of("question", "Qu'est-ce que le taux d'endettement ?"));

        assertThat(reponse.getBody()).containsEntry("answer", "Le taux d'endettement est le rapport charges/revenus.");
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(ollama).callOllama(prompt.capture());
        assertThat(prompt.getValue())
                .contains("CreditSim")
                .contains("Qu'est-ce que le taux d'endettement ?");
    }
}
