package com.emsi.creditsim.services.impl;

import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.services.AnalyseIAService;
import com.emsi.creditsim.services.AvisIA;
import com.emsi.creditsim.services.ParametreScoringService;
import com.emsi.creditsim.services.ResultatScoring;
import com.emsi.creditsim.services.ScoringService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Optional;

import static com.emsi.creditsim.services.ParametreScoringService.IA_ACTIVEE;

/**
 * Scoring en deux temps : le moteur de règles (calculs et garde-fous) puis l'avis de l'IA (Ollama).
 *
 * Principes :
 *  - un refus décidé par les règles (âge, endettement trop élevé) n'est jamais discuté par l'IA ;
 *  - l'IA ne peut pas accorder à elle seule : l'accord exige que les règles ET l'IA soient d'accord,
 *    sinon le dossier part en étude manuelle chez un gestionnaire ;
 *  - le score final est la moyenne du score des règles et du score de l'IA ;
 *  - si l'IA est désactivée (paramètre ia_activee) ou indisponible, les règles décident seules.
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
        ResultatScoring base = regles.evaluer(montant, dureeMois, revenusMensuels, chargesMensuelles, age, situationPro);

        if (parametres.getDouble(IA_ACTIVEE, 1) < 1 || base.statut() == StatutDemande.REFUSEE) {
            return base;
        }

        Optional<AvisIA> avis = ia.analyser(montant, dureeMois, revenusMensuels, chargesMensuelles, age,
                situationPro, base.tauxEndettement());
        if (avis.isEmpty()) {
            return new ResultatScoring(base.score(), base.statut(), base.tauxPropose(), base.tauxEndettement(),
                    base.motif() + " Analyse IA indisponible : décision du moteur de règles seul.");
        }

        AvisIA a = avis.get();
        int score = Math.round((base.score() + a.score()) / 2f);
        boolean accord = base.statut() == StatutDemande.ACCEPTEE && "ACCORD".equals(a.decision());
        StatutDemande statut = accord ? StatutDemande.ACCEPTEE : StatutDemande.EN_ETUDE;

        String motif = base.motif() + " Avis de l'IA : " + a.decision() + " (score " + a.score() + "/100)"
                + (a.justification().isBlank() ? "" : " - " + a.justification())
                + (statut == StatutDemande.EN_ETUDE && base.statut() == StatutDemande.ACCEPTEE
                ? " Les règles et l'IA ne concordent pas : étude manuelle." : "")
                + " Score final : " + score + "/100.";
        return new ResultatScoring(score, statut, regles.tauxPourScore(score), base.tauxEndettement(), motif);
    }
}
