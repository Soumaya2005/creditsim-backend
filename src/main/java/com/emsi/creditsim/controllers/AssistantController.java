package com.emsi.creditsim.controllers;

import com.emsi.creditsim.services.impl.OllamaAnalyseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    @Autowired
    private OllamaAnalyseService ollamaService;

    @PostMapping("/ask")
    public ResponseEntity<Map<String, String>> ask(@RequestBody Map<String, String> request) {
        String question = request.get("question");

        // Prompt système pour cadrer les réponses
        String prompt = """
            Tu es un assistant bancaire pour CreditSim, une application de simulation de crédit.
            Tu réponds aux questions des clients sur les crédits, les règles bancaires, 
            le fonctionnement de l'application, et les taux d'endettement.
            Sois clair, concis, et professionnel. Ne donne pas de conseils financiers personnalisés.
            
            Question du client : %s
            """.formatted(question);

        String response = ollamaService.callOllama(prompt);
        return ResponseEntity.ok(Map.of("answer", response));
    }
}