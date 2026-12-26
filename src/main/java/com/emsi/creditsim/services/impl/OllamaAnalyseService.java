package com.emsi.creditsim.services.impl;

import com.emsi.creditsim.services.AnalyseIAService;
import com.emsi.creditsim.services.AvisIA;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class OllamaAnalyseService implements AnalyseIAService {

    private static final Logger log = LoggerFactory.getLogger(OllamaAnalyseService.class);

    /** Le modèle reste chargé en mémoire entre deux demandes : plus d'attente de chargement à chaque fois. */
    private static final String KEEP_ALIVE = "30m";

    private static final Pattern SCORE = Pattern.compile("\"score\"\\s*:\\s*\"?(\\d{1,3})");
    private static final Pattern DECISION = Pattern.compile("\"decision\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern MENSUALITE = Pattern.compile("\"mensualite\"\\s*:\\s*\"?(-?\\d+(?:[.,]\\d+)?)");
    private static final Pattern ENDETTEMENT = Pattern.compile("\"taux_endettement\"\\s*:\\s*\"?(-?\\d+(?:[.,]\\d+)?)");
    private static final Pattern TAUX_PROPOSE = Pattern.compile("\"taux_propose\"\\s*:\\s*\"?(-?\\d+(?:[.,]\\d+)?)");
    private static final Pattern JUSTIFICATION = Pattern.compile("\"justification\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    private final RestClient client;
    private final String url;
    private final String modele;
    private final String modeleAssistant;

    public OllamaAnalyseService(
            @Value("${ollama.url:http://localhost:11434}") String url,
            // Scoring : llama3.2:3b (bon compromis qualité / vitesse)
            @Value("${ollama.model:llama3.2:3b}") String modele,
            // Assistant : qwen2.5:1.5b (léger, rapide)
            @Value("${ollama.model.assistant:qwen2.5:1.5b}") String modeleAssistant,
            @Value("${ollama.timeout-seconds:90}") long delaiSecondes) {
        this.url = url;
        this.modele = modele;
        this.modeleAssistant = modeleAssistant;
        SimpleClientHttpRequestFactory fabrique = new SimpleClientHttpRequestFactory();
        fabrique.setConnectTimeout(Duration.ofSeconds(3));
        fabrique.setReadTimeout(Duration.ofSeconds(Math.max(delaiSecondes, 5)));
        this.client = RestClient.builder().requestFactory(fabrique).build();
    }

    /** Charge les modèles en mémoire dès le démarrage, pour que la première demande soit déjà rapide. */
    @EventListener(ApplicationReadyEvent.class)
    public void prechauffer() {
        Thread fil = new Thread(() -> {
            // Seul le modèle de scoring est préchauffé : avec OLLAMA_MAX_LOADED_MODELS=1, charger aussi l'assistant le ferait sortir.
            for (String nom : new String[] {modele}) {
                try {
                    client.post()
                            .uri(url + "/api/generate")
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("model", nom, "keep_alive", KEEP_ALIVE))
                            .retrieve()
                            .toBodilessEntity();
                } catch (Exception e) {
                    log.info("Préchauffage d'Ollama ignoré pour {} ({})", nom, e.getMessage());
                }
            }
        }, "ollama-prechauffage");
        fil.setDaemon(true);
        fil.start();
    }

    // ========== MÉTHODE POUR L'ASSISTANT (utilise modeleAssistant = qwen2.5:1.5b) ==========
    public String callOllama(String prompt) {
        try {
            Map<?, ?> reponse = client.post()
                    .uri(url + "/api/generate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("model", modeleAssistant, "prompt", prompt, "stream", false, "keep_alive", KEEP_ALIVE))
                    .retrieve()
                    .body(Map.class);
            if (reponse == null) {
                return "Je n'ai pas pu obtenir de réponse.";
            }
            Object texte = reponse.get("response");
            return texte != null ? texte.toString().trim() : "Réponse vide.";
        } catch (Exception e) {
            log.warn("Assistant IA indisponible : {}", e.getMessage());
            return "Désolé, l'assistant IA est momentanément indisponible. Veuillez réessayer plus tard.";
        }
    }

    // ========== MÉTHODE POUR LE SCORING (utilise modele = llama3:latest) ==========
    @Override
    public Optional<AvisIA> analyser(BigDecimal montant, int dureeMois, BigDecimal revenusMensuels,
                                     BigDecimal chargesMensuelles, int age, String situationPro,
                                     double tauxBase, double seuilEndettement) {
        String prompt = construirePrompt(montant, dureeMois, revenusMensuels, chargesMensuelles, age,
                situationPro, tauxBase, seuilEndettement);
        try {
            return client.post()
                    .uri(url + "/api/generate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("model", modele, "prompt", prompt, "stream", false, "format", "json",
                            "keep_alive", KEEP_ALIVE,
                            "options", Map.of("temperature", 0.1, "num_predict", 160)))
                    .exchange((request, response) -> {
                        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        if (body.isBlank()) {
                            log.warn("Réponse d'Ollama vide (status: {})", response.getStatusCode());
                            return Optional.<AvisIA>empty();
                        }
                        String jsonInterne = extraireReponse(body);
                        Optional<AvisIA> avis = lireAvis(jsonInterne);
                        if (avis.isEmpty()) {
                            log.warn("Réponse d'Ollama inexploitable : {}", body);
                        }
                        return avis;
                    });
        } catch (Exception e) {
            log.warn("Analyse IA indisponible ({}) : le moteur de règles décide seul.", e.getMessage());
            return Optional.empty();
        }
    }

    private static String extraireReponse(String body) {
        Pattern p = Pattern.compile("\"response\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
        Matcher m = p.matcher(body);
        if (m.find()) {
            return m.group(1).replace("\\\"", "\"").replace("\\n", " ").trim();
        }
        return body;
    }

    static String construirePrompt(BigDecimal montant, int dureeMois, BigDecimal revenus, BigDecimal charges,
                                   int age, String situationPro, double tauxBase, double seuilEndettement) {
        // Prompt court : le code calcule lui-même la mensualité et le taux d'endettement, l'IA n'a donc à donner
        // que le taux, le score, la décision et une phrase. Moins de texte à lire et à écrire = réponse bien plus rapide.
        return String.format(Locale.US,
                "Analyste de risque d'une banque marocaine. Dossier : client de %d ans, situation %s, "
                        + "revenus %.2f DH/mois, charges %.2f DH/mois, crédit de %.2f DH sur %d mois. "
                        + "Taux annuel de base %.2f %%, endettement maximal %.2f %%. "
                        + "Donne : taux_propose (entre le taux de base et le taux de base + 5, plus haut si le risque est fort), "
                        + "score de risque sur 100 (100 = risque très faible), "
                        + "decision (ACCORD, REFUS ou ETUDE) et justification (une phrase courte en français). "
                        + "Réponds uniquement par ce JSON : "
                        + "{\"taux_propose\": <nombre>, \"score\": <entier de 0 à 100>, \"decision\": \"ACCORD\" ou \"REFUS\" ou \"ETUDE\", "
                        + "\"justification\": \"<une phrase>\"}. "
                        + "taux_propose vaut null en cas de REFUS.",
                age, situationPro, revenus, charges, montant, dureeMois, tauxBase, seuilEndettement);
    }

    private static BigDecimal nombre(Pattern motif, String texte) {
        Matcher m = motif.matcher(texte);
        return m.find() ? new BigDecimal(m.group(1).replace(',', '.')) : null;
    }

    static Optional<AvisIA> lireAvis(String texte) {
        Matcher score = SCORE.matcher(texte);
        if (!score.find()) {
            return Optional.empty();
        }
        int note = Math.max(0, Math.min(100, Integer.parseInt(score.group(1))));

        String decision = "ETUDE";
        Matcher d = DECISION.matcher(texte);
        if (d.find()) {
            String brut = d.group(1).toUpperCase(Locale.ROOT);
            if (brut.contains("REFUS")) {
                decision = "REFUS";
            } else if (brut.contains("ACCORD")) {
                decision = "ACCORD";
            }
        }

        String justification = "";
        Matcher j = JUSTIFICATION.matcher(texte);
        if (j.find()) {
            justification = j.group(1).replace("\\\"", "\"").replace("\\n", " ").trim();
        }
        return Optional.of(new AvisIA(note, decision, justification,
                nombre(MENSUALITE, texte), nombre(ENDETTEMENT, texte), nombre(TAUX_PROPOSE, texte)));
    }
}