package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.repositories.DemandeCreditRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Analyse en arrière-plan : score enregistré, fin de l'« analyse en cours » et notification du client. */
class AnalyseDemandeServiceTest {

    private DemandeCreditRepository repository;
    private ScoringService scoring;
    private NotificationService notification;
    private NotificationClientService notificationClient;
    private AnalyseDemandeService service;
    private DemandeCredit demande;

    @BeforeEach
    void preparer() {
        repository = mock(DemandeCreditRepository.class);
        scoring = mock(ScoringService.class);
        notification = mock(NotificationService.class);
        notificationClient = mock(NotificationClientService.class);
        service = new AnalyseDemandeService(repository, scoring, notification, notificationClient);
        when(repository.save(any(DemandeCredit.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Client client = new Client();
        client.setId(10L);
        client.setRole(Role.CLIENT);
        client.setDateNaissance(LocalDate.now().minusYears(35));
        demande = new DemandeCredit();
        demande.setId(7L);
        demande.setClient(client);
        demande.setMontant(new BigDecimal("50000"));
        demande.setDureeMois(60);
        demande.setRevenusMensuels(new BigDecimal("15000"));
        demande.setChargesMensuelles(BigDecimal.ZERO);
        demande.setSituationPro("CDI");
        demande.setStatut(StatutDemande.EN_ETUDE);
        demande.setAnalyseEnCours(true);
        when(repository.findById(7L)).thenReturn(Optional.of(demande));
    }

    @Test
    void enregistreLeScoreTermineLAnalyseEtNotifieLeClient() {
        when(scoring.evaluer(any(), anyInt(), any(), any(), anyInt(), anyString()))
                .thenReturn(new ResultatScoring(91, StatutDemande.ACCEPTEE, new BigDecimal("7.50"),
                        new BigDecimal("12.5"), "Décision préliminaire : ACCORD."));

        service.analyserEnArrierePlan(7L);

        assertThat(demande.getScoreRisque()).isEqualTo(91);
        assertThat(demande.getTauxPropose()).isEqualByComparingTo("7.50");
        assertThat(demande.getMotifDecision()).isEqualTo("Décision préliminaire : ACCORD.");
        assertThat(demande.isAnalyseEnCours()).isFalse();
        // La décision finale reste au gestionnaire, même si l'IA conclut à un accord.
        assertThat(demande.getStatut()).isEqualTo(StatutDemande.EN_ETUDE);
        verify(notificationClient).analyseTerminee(demande);
        verify(notification).demandeRecue(demande);
    }

    @Test
    void uneAnalyseEnErreurTermineQuandMemeSansScoreEtNotifieLeClient() {
        when(scoring.evaluer(any(), anyInt(), any(), any(), anyInt(), anyString()))
                .thenThrow(new IllegalStateException("panne"));

        service.analyserEnArrierePlan(7L);

        assertThat(demande.isAnalyseEnCours()).isFalse();
        assertThat(demande.getScoreRisque()).isNull();
        assertThat(demande.getMotifDecision()).isEqualTo(AnalyseDemandeService.MOTIF_ECHEC);
        assertThat(demande.getStatut()).isEqualTo(StatutDemande.EN_ETUDE);
        verify(notificationClient).analyseTerminee(demande);
        verify(notification, never()).demandeRecue(any());
    }

    @Test
    void uneDemandeSupprimeeEntreTempsEstIgnoree() {
        when(repository.findById(8L)).thenReturn(Optional.empty());

        service.analyserEnArrierePlan(8L);

        verify(repository, never()).save(any(DemandeCredit.class));
        verify(notificationClient, never()).analyseTerminee(any());
    }

    @Test
    void reprendreLesAnalysesInterrompuesNeFaitRienQuandIlNYEnAPas() {
        when(repository.findByAnalyseEnCoursTrue()).thenReturn(List.of());

        service.reprendreAnalysesInterrompues();

        verify(repository, never()).findById(any());
    }
}
