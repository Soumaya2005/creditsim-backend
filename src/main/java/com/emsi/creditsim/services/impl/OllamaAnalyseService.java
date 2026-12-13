package com.emsi.creditsim.services.impl;

import com.emsi.creditsim.services.AnalyseIAService;
import com.emsi.creditsim.services.AvisIA;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Interroge un modèle local servi par Ollama (POST /api/generate).
 * Les calculs (mensualité, taux d'endettement) sont faits par le code puis fournis au modèle : on lui demande
 * un jugement (score, décision, justification), pas de l'arithmétique.
 * Toute erreur (Ollama éteint, délai dépassé, réponse inexploitable) donne un résultat vide : la demande
 * est alors traitée par le moteur de règles seul.
 */
@Service
public class OllamaAnalyseService implements AnalyseIAService {

    private static final Logger log = LoggerFactory.getLogger(OllamaAnalyseService.class);

    private static final Pattern SCORE = Pattern.compile("\"score\"\\s*:\\s*\"?(\\d{1,3})");
    private static final Pattern DECISION = Pattern.compile("\"decision\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern JUSTIFICATION = Pattern.compile("\"justification\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    private final RestClient client;
    private final String url;
    private final String modele;

    public OllamaAnalyseService(@Value("${ollama.url:http://localhost:11434}") String url,
                                @Value("${ollama.model:llama3}") String modele,
                                @Value("${ollama.timeout-seconds:90}") long delaiSecondes) {
        this.url = url;
        this.modele = modele;
        SimpleClientHttpRequestFactory fabrique = new SimpleClientHttpRequestFactory();
        fabrique.setConnectTimeout(Duration.ofSeconds(3));
        fabrique.setReadTimeout(Duration.ofSeconds(delaiSecondes));
        this.client = RestClient.builder().requestFactory(fabrique).build();
    }

    @Override
    public Optional<AvisIA> analyser(BigDecimal montant, int dureeMois, BigDecimal revenusMensuels,
                                     BigDecimal chargesMensuelles, int age, String situationPro,
                                     BigDecimal tauxEndettement) {
        String prompt = construirePrompt(montant, dureeMois, revenusMensuels, chargesMensuelles, age,
                situationPro, tauxEndettement);
        try {
            Map<?, ?> reponse = client.post()
                    .uri(url + "/api/generate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("model", modele, "prompt", prompt, "stream", false, "format", "json"))
                    .retrieve()
                    .body(Map.class);
            Object texte = reponse == null ? null : reponse.get("response");
            if (texte == null) {
                return Optional.empty();
            }
            Optional<AvisIA> avis = lireAvis(texte.toString());
            if (avis.isEmpty()) {
                log.warn("Réponse d'Ollama inexploitable : {}", texte);
            }
            return avis;
        } catch (Exception e) {
            log.warn("Analyse IA indisponible ({}) : le moteur de règles décide seul.", e.getMessage());
            return Optional.empty();
        }
    }

    static String construirePrompt(BigDecimal montant, int dureeMois, BigDecimal revenus, BigDecimal charges,
                                   int age, String situationPro, BigDecimal tauxEndettement) {
        return String.format(Locale.FRANCE,
                "Tu es un analyste de risque dans une banque marocaine. Évalue cette demande de crédit. "
                        + "Client de %d ans, situation professionnelle : %s. Revenus mensuels : %.2f DH, charges mensuelles : %.2f DH. "
                        + "Montant demandé : %.2f DH sur %d mois. Taux d'endettement déjà calculé : %.2f %%. "
                        + "Donne un score de risque sur 100 (100 = risque très faible), une décision préliminaire "
                        + "(ACCORD, REFUS ou ETUDE) et une justification de deux phrases en français. "
                        + "Réponds uniquement avec ce JSON : {\"score\": 85, \"decision\": \"ACCORD\", \"justification\": \"...\"}",
                age, situationPro, revenus, charges, montant, dureeMois, tauxEndettement);
    }

    /** Extrait score, décision et justification de la réponse du modèle ; vide si le score est absent. */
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
        return Optional.of(new AvisIA(note, decision, justification));
    }
}
