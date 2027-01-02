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
 * Moteur de règles de scoring (déterministe).
 *
 * Règles bancaires réelles :
 *  - départ à 100 points ;
 *  - taux d'endettement = (charges + mensualité) / revenus :
 *      <= 33 % → +20 pts (accord privilégié)
 *      33–40 % → 0 pts (acceptable)
 *      40–45 % → pénalité progressive
 *      > 45 %  → refus éliminatoire
 *  - reste à vivre insuffisant (< SMIG ≈ 3000 DH) → pénalité ;
 *  - situation professionnelle : CDI/Fonctionnaire 0, Retraité -5, CDD -10,
 *      Indépendant -15, Étudiant -30, Sans emploi -40 (éliminatoire) ;
 *  - âge hors limites (21–65 ans) ou âge + durée > 70 ans → refus.
 *
 * Décision :
 *  - REFUS si endettement > 45 %, sans emploi, âge hors limites/âge+durée > 70 ans, ou score < 40 ;
 *  - ACCORD si endettement <= 33 %, score >= 70 et reste à vivre >= 3000 DH ;
 *  - sinon ÉTUDE MANUELLE.
 */
@Service
public class MoteurRegleScoring {

    private static final double SEUIL_ELIMINATOIRE = 45.0;
    private static final double SEUIL_ACCORD = 33.0;
    private static final double RESTE_A_VIVRE_MIN = 3000.0;
    private static final int AGE_FIN_PRET_MAX = 70;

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

        // Mensualité au taux de base
        double mensualite = CalculCredit.mensualite(montant, dureeMois, BigDecimal.valueOf(tauxBase)).doubleValue();

        // Taux d'endettement
        double endettement = (chargesMensuelles.doubleValue() + mensualite) / revenusMensuels.doubleValue() * 100;

        // Reste à vivre
        double resteAVivre = revenusMensuels.doubleValue() - chargesMensuelles.doubleValue() - mensualite;

        int score = 100;
        List<String> raisons = new ArrayList<>();

        // 1) Taux d'endettement
        if (endettement > SEUIL_ELIMINATOIRE) {
            score -= 60;
            raisons.add(String.format(Locale.FRANCE,
                    "taux d'endettement de %.1f %% supérieur au seuil éliminatoire de %.0f %%",
                    endettement, SEUIL_ELIMINATOIRE));
        } else if (endettement > seuil) {
            score -= (int) Math.min(50, Math.round((endettement - seuil) * 3));
            raisons.add(String.format(Locale.FRANCE,
                    "taux d'endettement de %.1f %% supérieur au seuil de %.1f %%", endettement, seuil));
        } else if (endettement <= SEUIL_ACCORD) {
            // très bon endettement : pas de pénalité
            raisons.add(String.format(Locale.FRANCE,
                    "taux d'endettement de %.1f %% (≤ %.0f %%, très bon)", endettement, SEUIL_ACCORD));
        } else {
            score -= (int) Math.round(endettement / seuil * 10);
            raisons.add(String.format(Locale.FRANCE,
                    "taux d'endettement de %.1f %% (seuil %.1f %%)", endettement, seuil));
        }

        // 2) Reste à vivre
        if (resteAVivre < RESTE_A_VIVRE_MIN) {
            score -= 20;
            raisons.add(String.format(Locale.FRANCE,
                    "reste à vivre insuffisant (%.2f DH < %.0f DH)", resteAVivre, RESTE_A_VIVRE_MIN));
        }

        // 3) Situation professionnelle
        int penaliteSituation = penaliteSituation(situationPro);
        if (penaliteSituation > 0) {
            score -= penaliteSituation;
            raisons.add("situation professionnelle moins stable (" + situationPro + ")");
        }
        boolean sansEmploi = "SANS_EMPLOI".equalsIgnoreCase(situationPro == null ? "" :
                situationPro.trim().toUpperCase(Locale.ROOT).replace(' ', '_'));

        // 4) Âge
        boolean ageHorsLimites = age < ageMin || age > ageMax;
        if (ageHorsLimites) {
            score -= 40;
            raisons.add("âge de " + age + " ans hors des limites autorisées (" + ageMin + " à " + ageMax + " ans)");
        }

        // 5) Âge en fin de prêt
        int ageFinPret = age + (dureeMois / 12);
        boolean ageFinDepasse = ageFinPret > AGE_FIN_PRET_MAX;
        if (ageFinDepasse) {
            score -= 40;
            raisons.add("âge en fin de prêt de " + ageFinPret + " ans (> " + AGE_FIN_PRET_MAX + " ans)");
        }

        score = Math.max(0, Math.min(100, score));

        // Décision
        StatutDemande statut;
        String libelle;
        if (ageHorsLimites || ageFinDepasse || endettement > SEUIL_ELIMINATOIRE || sansEmploi || score < 40) {
            statut = StatutDemande.REFUSEE;
            libelle = "REFUS";
        } else if (endettement <= SEUIL_ACCORD && score >= 70 && resteAVivre >= RESTE_A_VIVRE_MIN) {
            statut = StatutDemande.ACCEPTEE;
            libelle = "ACCORD";
        } else {
            statut = StatutDemande.EN_ETUDE;
            libelle = "ÉTUDE MANUELLE";
        }

        BigDecimal taux = statut == StatutDemande.REFUSEE ? null : tauxPourScore(score);
        BigDecimal tauxEndettement = BigDecimal.valueOf(endettement).setScale(2, RoundingMode.HALF_UP);

        String motif = "Décision préliminaire automatique : " + libelle + ". Score " + score + "/100 ; "
                + String.join(" ; ", raisons) + ".";

        return new ResultatScoring(score, statut, taux, tauxEndettement, motif);
    }

    /** Taux annuel proposé selon le score : base, +1 pt (score < 80) ou +2,5 pts (score < 60). */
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