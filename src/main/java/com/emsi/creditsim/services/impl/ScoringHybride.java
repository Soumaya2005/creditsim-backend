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

import static com.emsi.creditsim.services.ParametreScoringService.AGE_MAX;
import static com.emsi.creditsim.services.ParametreScoringService.AGE_MIN;
import static com.emsi.creditsim.services.ParametreScoringService.IA_ACTIVEE;
import static com.emsi.creditsim.services.ParametreScoringService.SEUIL_ENDETTEMENT_MAX;
import static com.emsi.creditsim.services.ParametreScoringService.TAUX_BASE;

/**
 * Scoring piloté par l'IA (Ollama) : c'est le modèle qui calcule la mensualité, le taux d'endettement, le score,
 * la décision et le taux proposé.
 *
 * Garde-fous :
 *  - la mensualité annoncée par l'IA est recalculée par le code avec la formule exacte ; si l'écart dépasse 2 %,
 *    la valeur exacte est utilisée et le motif le signale (un modèle de langage se trompe parfois en arithmétique) ;
 *  - le taux d'endettement affiché est toujours celui recalculé avec la mensualité retenue ;
 *  - un âge hors des limites reste un refus ;
 *  - le taux proposé est borné entre le taux de base et le taux de base + 5 points ;
 *  - si l'IA est désactivée (paramètre ia_activee) ou indisponible, le moteur de règles décide seul.
 * La décision reste préliminaire : le gestionnaire la valide ou la rejette.
 */
@Service
public class ScoringHybride implements ScoringService {

    private static final double TOLERANCE_MENSUALITE = 0.02;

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

        if (parametres.getDouble(IA_ACTIVEE, 1) < 1) {
            return base;
        }

        double tauxBase = parametres.getDouble(TAUX_BASE, 7.0);
        double seuil = parametres.getDouble(SEUIL_ENDETTEMENT_MAX, 40);
        Optional<AvisIA> avis = ia.analyser(montant, dureeMois, revenusMensuels, chargesMensuelles, age,
                situationPro, tauxBase, seuil);
        if (avis.isEmpty()) {
            return new ResultatScoring(base.score(), base.statut(), base.tauxPropose(), base.tauxEndettement(),
                    base.motif() + " Analyse IA indisponible : décision du moteur de règles seul.");
        }
        AvisIA a = avis.get();

        // Décision de l'IA, sauf âge hors limites (règle de la banque, non négociable)
        int ageMin = (int) parametres.getDouble(AGE_MIN, 21);
        int ageMax = (int) parametres.getDouble(AGE_MAX, 65);
        boolean ageHorsLimites = age < ageMin || age > ageMax;
        StatutDemande statut = switch (a.decision()) {
            case "ACCORD" -> StatutDemande.ACCEPTEE;
            case "REFUS" -> StatutDemande.REFUSEE;
            default -> StatutDemande.EN_ETUDE;
        };
        if (ageHorsLimites) {
            statut = StatutDemande.REFUSEE;
        }

        // Taux proposé : celui de l'IA, borné ; sinon celui du moteur de règles
        BigDecimal taux = null;
        if (statut != StatutDemande.REFUSEE) {
            double propose = a.tauxPropose() != null ? a.tauxPropose().doubleValue() : regles.tauxPourScore(a.score()).doubleValue();
            propose = Math.max(tauxBase, Math.min(tauxBase + 5, propose));
            taux = BigDecimal.valueOf(propose).setScale(2, RoundingMode.HALF_UP);
        }

        // Vérification de l'arithmétique de l'IA
        BigDecimal tauxCalcul = taux != null ? taux : BigDecimal.valueOf(tauxBase);
        BigDecimal exacte = CalculCredit.mensualite(montant, dureeMois, tauxCalcul);
        BigDecimal mensualite = exacte;
        String verification;
        if (a.mensualite() == null) {
            verification = "mensualité calculée par le code : " + dh(exacte);
        } else if (ecartRelatif(a.mensualite(), exacte) <= TOLERANCE_MENSUALITE) {
            mensualite = a.mensualite().setScale(2, RoundingMode.HALF_UP);
            verification = "mensualité calculée par l'IA : " + dh(mensualite) + " (vérifiée)";
        } else {
            verification = "mensualité corrigée : " + dh(exacte) + " (l'IA avait annoncé " + dh(a.mensualite()) + ")";
        }
        BigDecimal endettement = chargesMensuelles.add(mensualite)
                .multiply(BigDecimal.valueOf(100)).divide(revenusMensuels, 2, RoundingMode.HALF_UP);

        String motif = "Décision préliminaire automatique par l'IA : " + a.decision()
                + ". Score " + a.score() + "/100 ; " + verification
                + " ; taux d'endettement de " + endettement.toPlainString().replace('.', ',') + " %"
                + (ageHorsLimites ? " ; âge de " + age + " ans hors des limites autorisées (" + ageMin + " à " + ageMax + " ans)" : "")
                + "." + (a.justification().isBlank() ? "" : " Analyse de l'IA : " + a.justification());
        return new ResultatScoring(a.score(), statut, taux, endettement, motif);
    }

    private static double ecartRelatif(BigDecimal annoncee, BigDecimal exacte) {
        return annoncee.subtract(exacte).abs().doubleValue() / exacte.doubleValue();
    }

    private static String dh(BigDecimal valeur) {
        return String.format(Locale.FRANCE, "%.2f DH", valeur);
    }
}
