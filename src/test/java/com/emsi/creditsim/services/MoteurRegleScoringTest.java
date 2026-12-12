package com.emsi.creditsim.services;

import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.services.impl.MoteurRegleScoring;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Tests du moteur de règles avec les paramètres par défaut : seuil 40 %, taux de base 7 %, âge de 21 à 65 ans. */
class MoteurRegleScoringTest {

    private MoteurRegleScoring moteur;

    @BeforeEach
    void preparer() {
        ParametreScoringService parametres = mock(ParametreScoringService.class);
        // Chaque paramètre renvoie sa valeur par défaut
        when(parametres.getDouble(anyString(), anyDouble())).thenAnswer(invocation -> (Double) invocation.getArgument(1));
        moteur = new MoteurRegleScoring(parametres);
    }

    private ResultatScoring evaluer(String montant, int duree, String revenus, String charges, int age, String situation) {
        return moteur.evaluer(new BigDecimal(montant), duree, new BigDecimal(revenus), new BigDecimal(charges), age, situation);
    }

    @Test
    void bonDossierEstAccepteAuTauxDeBase() {
        ResultatScoring r = evaluer("50000", 60, "15000", "0", 35, "CDI");
        assertThat(r.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(r.score()).isBetween(90, 100);
        assertThat(r.tauxPropose()).isEqualByComparingTo("7.00");
        assertThat(r.tauxEndettement().doubleValue()).isLessThan(10.0);
        assertThat(r.motif()).contains("ACCORD");
    }

    @Test
    void endettementTropEleveEstRefuse() {
        ResultatScoring r = evaluer("200000", 60, "8000", "1000", 40, "CDI");
        assertThat(r.statut()).isEqualTo(StatutDemande.REFUSEE);
        assertThat(r.tauxPropose()).isNull();
        assertThat(r.motif()).contains("REFUS");
    }

    @Test
    void ageHorsLimitesEstRefuse() {
        ResultatScoring r = evaluer("50000", 60, "15000", "0", 70, "CDI");
        assertThat(r.statut()).isEqualTo(StatutDemande.REFUSEE);
        assertThat(r.motif()).contains("hors des limites");
    }

    @Test
    void endettementLegerementAuDessusDuSeuilVaEnEtudeManuelle() {
        // (1260 + environ 990) / 5000 = 45 % : au-dessus du seuil de 40 %, mais sous 55 %
        ResultatScoring r = evaluer("50000", 60, "5000", "1260", 35, "CDI");
        assertThat(r.statut()).isEqualTo(StatutDemande.EN_ETUDE);
        assertThat(r.tauxPropose()).isNotNull();
    }

    @Test
    void situationInstableFaitBaisserLeScoreEtMonterLeTaux() {
        ResultatScoring stable = evaluer("50000", 60, "15000", "0", 35, "CDI");
        ResultatScoring sansEmploi = evaluer("50000", 60, "15000", "0", 35, "SANS_EMPLOI");
        assertThat(sansEmploi.score()).isLessThan(stable.score());
        assertThat(sansEmploi.statut()).isEqualTo(StatutDemande.EN_ETUDE);
        assertThat(sansEmploi.tauxPropose()).isGreaterThan(stable.tauxPropose());
    }

    @Test
    void situationInconnueAUnePenaliteParDefaut() {
        ResultatScoring cdi = evaluer("50000", 60, "15000", "0", 35, "CDI");
        ResultatScoring autre = evaluer("50000", 60, "15000", "0", 35, "AUTRE");
        assertThat(autre.score()).isEqualTo(cdi.score() - 10);
    }
}
