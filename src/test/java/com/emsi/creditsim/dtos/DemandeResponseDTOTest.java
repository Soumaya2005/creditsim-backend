package com.emsi.creditsim.dtos;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.enums.StatutDemande;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** La vue client calcule la mensualité et ne contient jamais la note interne. */
class DemandeResponseDTOTest {

    private static DemandeCredit uneDemande(BigDecimal taux) {
        DemandeCredit d = new DemandeCredit();
        d.setId(3L);
        d.setClient(new Client());
        d.setMontant(new BigDecimal("50000"));
        d.setDureeMois(60);
        d.setRevenusMensuels(new BigDecimal("15000"));
        d.setChargesMensuelles(BigDecimal.ZERO);
        d.setSituationPro("CDI");
        d.setScoreRisque(80);
        d.setTauxPropose(taux);
        d.setStatut(StatutDemande.ACCEPTEE);
        d.setMotifDecision("OK");
        d.setCommentaireInterne("secret");
        return d;
    }

    @Test
    void calculeLaMensualiteQuandUnTauxEstPropose() {
        DemandeResponseDTO dto = DemandeResponseDTO.from(uneDemande(new BigDecimal("7.00")));

        assertThat(dto.id()).isEqualTo(3L);
        assertThat(dto.mensualite()).isPositive();
        assertThat(dto.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(dto.motifDecision()).isEqualTo("OK");
    }

    @Test
    void pasDeMensualiteSansTauxPropose() {
        DemandeResponseDTO dto = DemandeResponseDTO.from(uneDemande(null));

        assertThat(dto.mensualite()).isNull();
        assertThat(dto.tauxPropose()).isNull();
    }

    @Test
    void laNoteInterneNeFaitPasPartieDeLaVueClient() {
        assertThat(DemandeResponseDTO.class.getRecordComponents())
                .extracting(c -> c.getName())
                .doesNotContain("commentaireInterne", "gestionnaire");
    }
}
