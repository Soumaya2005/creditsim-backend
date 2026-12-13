package com.emsi.creditsim.services.impl;

import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.services.ParametreScoringService;
import com.emsi.creditsim.services.ResultatScoring;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.emsi.creditsim.services.ParametreScoringService.AGE_MAX;
import static com.emsi.creditsim.services.ParametreScoringService.AGE_MIN;
import static com.emsi.creditsim.services.ParametreScoringService.SEUIL_ENDETTEMENT_MAX;
import static com.emsi.creditsim.services.ParametreScoringService.TAUX_BASE;

/**
 * Moteur de règles de scoring. Les seuils (endettement maximal, taux de base, âges limites)
 * viennent de la table parametres_scoring et sont modifiables par l'administrateur.
 *
 * Règles : départ à 100 points, puis
 *  - pénalité selon le taux d'endettement (charges + mensualité) / revenus ;
 *  - pénalité selon la situation professionnelle ;
 *  - pénalité forte si l'âge est hors des limites.
 * Décision (règles seules) : accord si endettement <= seuil et score >= 70 ; refus si âge hors limites, endettement
 * supérieur au seuil + 15 points ou score < 40 ; sinon étude manuelle par un gestionnaire.
 */
@Service
public class MoteurRegleScoring {

    private final ParametreScoringService parametres;

    public MoteurRegleScoring(ParametreScoringService parametres) {
        this.parametres = parametres;
    }

    public ResultatScoring evaluer(BigDecimal montant, int dureeMois, BigDecimal revenusMensuels,
                                   BigDecimal chargesMensuelles, int age, String situationPro) {
        double seuil = parametres.getDouble(SEUIL_ENDETTEMENT_MAX, 40);
        double tauxBase = parametres.getDouble(TAUX_BASE, 7.0);
        int ageMin = (int) parametres.getDouble(AGE_MIN, 21);
        int ageMax = (int) parametres.getDouble(AGE_MAX, 65);

        // Taux d'endettement calculé avec la mensualité au taux de base
        double mensualite = CalculCredit.mensualite(montant, dureeMois, BigDecimal.valueOf(tauxBase)).doubleValue();
        double endettement = (chargesMensuelles.doubleValue() + mensualite) / revenusMensuels.doubleValue() * 100;

        int score = 100;
        List<String> raisons = new ArrayList<>();

        if (endettement > seuil) {
            score -= (int) Math.min(60, Math.round((endettement - seuil) * 3));
            raisons.add(String.format(Locale.FRANCE, "taux d'endettement de %.1f %% supérieur au seuil de %.1f %%", endettement, seuil));
        } else {
            score -= (int) Math.round(endettement / seuil * 20);
            raisons.add(String.format(Locale.FRANCE, "taux d'endettement de %.1f %% (seuil %.1f %%)", endettement, seuil));
        }

        int penaliteSituation = penaliteSituation(situationPro);
        score -= penaliteSituation;
        if (penaliteSituation > 0) {
            raisons.add("situation professionnelle moins stable (" + situationPro + ")");
        }

        boolean ageHorsLimites = age < ageMin || age > ageMax;
        if (ageHorsLimites) {
            score -= 40;
            raisons.add("âge de " + age + " ans hors des limites autorisées (" + ageMin + " à " + ageMax + " ans)");
        }

        score = Math.max(0, Math.min(100, score));

        StatutDemande statut;
        String libelle;
        if (ageHorsLimites || endettement > seuil + 15 || score < 40) {
            statut = StatutDemande.REFUSEE;
            libelle = "REFUS";
        } else if (endettement <= seuil && score >= 70) {
            statut = StatutDemande.ACCEPTEE;
            libelle = "ACCORD";
        } else {
            statut = StatutDemande.EN_ETUDE;
            libelle = "ÉTUDE MANUELLE";
        }

        BigDecimal taux = statut == StatutDemande.REFUSEE ? null : tauxPourScore(score);

        String motif = "Décision préliminaire automatique : " + libelle + ". Score " + score + "/100 ; "
                + String.join(" ; ", raisons) + ".";
        BigDecimal tauxEndettement = BigDecimal.valueOf(endettement).setScale(2, RoundingMode.HALF_UP);
        return new ResultatScoring(score, statut, taux, tauxEndettement, motif);
    }

    /** Taux annuel proposé selon le score : taux de base, majoré de 1 point (score < 80) ou 2,5 points (score < 60). */
    public BigDecimal tauxPourScore(int score) {
        double tauxBase = parametres.getDouble(TAUX_BASE, 7.0);
        double prime = score >= 80 ? 0 : (score >= 60 ? 1.0 : 2.5);
        return BigDecimal.valueOf(tauxBase + prime).setScale(2, RoundingMode.HALF_UP);
    }

    private int penaliteSituation(String situationPro) {
        String s = situationPro == null ? "" : situationPro.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        return switch (s) {
            case "CDI", "FONCTIONNAIRE" -> 0;
            case "RETRAITE" -> 5;
            case "CDD" -> 10;
            case "INDEPENDANT" -> 15;
            case "ETUDIANT" -> 30;
            case "SANS_EMPLOI" -> 40;
            default -> 10;
        };
    }
}
