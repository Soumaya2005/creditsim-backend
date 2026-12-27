package com.emsi.creditsim.services.impl;

import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.services.AnalyseIAService;
import com.emsi.creditsim.services.AvisIA;
import com.emsi.creditsim.services.ParametreScoringService;
import com.emsi.creditsim.services.ResultatScoring;
import com.emsi.creditsim.services.ScoringService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;

import static com.emsi.creditsim.services.ParametreScoringService.IA_ACTIVEE;
import static com.emsi.creditsim.services.ParametreScoringService.SEUIL_ENDETTEMENT_MAX;
import static com.emsi.creditsim.services.ParametreScoringService.TAUX_BASE;

/**
 * Scoring hybride :
 *  - le MOTEUR DE RÈGLES calcule le score, la décision et le taux (déterministe et fiable) ;
 *  - l'IA (Ollama) ne sert qu'à rédiger une justification en français, sans recalculer le score.
 *
 * Cela évite que le modèle de langage invente des scores ou des décisions incohérentes.
 */
@Service
public class ScoringHybride implements ScoringService {

    private final MoteurRegleScoring regles;
    private final AnalyseIAService ia;
    private final ParametreScoringService parametres;

    public ScoringHybride(MoteurRegleScoring regles, AnalyseIAService ia, ParametreScoringService parametres) {
        this.regles = regles;
        this.ia = ia;
        this.parametres = parametres;
    }

    @Override
    public ResultatScoring evaluer(BigDecimal montant, int dureeMois, BigDecimal revenusMensuels,
                                   BigDecimal chargesMensuelles, int age, String situationPro) {
        // 1. Le score et la décision viennent du moteur de règles (fiable)
        ResultatScoring base = regles.evaluer(montant, dureeMois, revenusMensuels, chargesMensuelles, age, situationPro);

        // Si l'IA est désactivée, on retourne le résultat du moteur de règles
        if (parametres.getDouble(IA_ACTIVEE, 1) < 1) {
            return base;
        }

        // 2. L'IA sert uniquement à rédiger la justification
        double tauxBase = parametres.getDouble(TAUX_BASE, 7.0);
        double seuil = parametres.getDouble(SEUIL_ENDETTEMENT_MAX, 40);
        Optional<AvisIA> avis = ia.analyser(montant, dureeMois, revenusMensuels, chargesMensuelles, age,
                situationPro, tauxBase, seuil);

        String justificationIA = avis.map(AvisIA::justification).orElse("");

        // 3. On garde le score, la décision et le taux du moteur de règles
        int score = base.score();
        StatutDemande statut = base.statut();
        BigDecimal taux = base.tauxPropose();
        BigDecimal endettement = base.tauxEndettement();

        String motif = "Décision préliminaire automatique : " + statut + ". Score " + score + "/100 ; "
                + "taux d'endettement de " + endettement.toPlainString().replace('.', ',') + " %."
                + (justificationIA.isBlank()
                ? " Analyse IA indisponible : décision du moteur de règles seul."
                : " Analyse de l'IA : " + justificationIA);

        return new ResultatScoring(score, statut, taux, endettement, motif);
    }
}