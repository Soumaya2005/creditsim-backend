package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.entities.Notification;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.enums.TypeNotification;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Notifications de la cloche du client : messages, lecture et isolation par client. */
class NotificationClientServiceTest {

    private NotificationRepository repository;
    private NotificationClientService service;
    private DemandeCredit demande;

    @BeforeEach
    void preparer() {
        repository = mock(NotificationRepository.class);
        when(repository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new NotificationClientService(repository);

        Client client = new Client();
        client.setId(10L);
        demande = new DemandeCredit();
        demande.setId(7L);
        demande.setClient(client);
    }

    @Test
    void analyseTermineeInviteLeClientAConsulterLaDecisionDeLIA() {
        Notification n = service.analyseTerminee(demande);

        assertThat(n.getClientId()).isEqualTo(10L);
        assertThat(n.getDemandeId()).isEqualTo(7L);
        assertThat(n.getType()).isEqualTo(TypeNotification.ANALYSE_TERMINEE);
        assertThat(n.getMessage()).contains("n°7").contains("décision de l'IA");
        assertThat(n.isLue()).isFalse();
    }

    @Test
    void decisionDuGestionnaireContientLaDecisionEtLeMotif() {
        demande.setStatut(StatutDemande.REFUSEE);
        demande.setMotifDecision("Revenus insuffisants");

        Notification refus = service.decisionGestionnaire(demande);

        assertThat(refus.getType()).isEqualTo(TypeNotification.DECISION_GESTIONNAIRE);
        assertThat(refus.getMessage()).contains("rejeté").contains("Motif : Revenus insuffisants").contains("détail");

        demande.setStatut(StatutDemande.ACCEPTEE);
        demande.setMotifDecision(null);
        Notification accord = service.decisionGestionnaire(demande);

        assertThat(accord.getMessage()).contains("validé").doesNotContain("Motif");
    }

    @Test
    void listerRenvoieLesNotificationsDuClient() {
        Notification n = new Notification();
        when(repository.findTop50ByClientIdOrderByDateCreationDescIdDesc(10L)).thenReturn(List.of(n));

        assertThat(service.lister(10L)).containsExactly(n);
    }

    @Test
    void marquerLueNeTouchePasLesNotificationsDUnAutreClient() {
        Notification n = new Notification();
        when(repository.findByIdAndClientId(3L, 10L)).thenReturn(Optional.of(n));
        when(repository.findByIdAndClientId(3L, 99L)).thenReturn(Optional.empty());

        assertThat(service.marquerLue(3L, 10L).isLue()).isTrue();
        assertThatThrownBy(() -> service.marquerLue(3L, 99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void toutMarquerLuMetToutesLesNonLuesALue() {
        Notification a = new Notification();
        Notification b = new Notification();
        when(repository.findByClientIdAndLueFalse(10L)).thenReturn(List.of(a, b));

        service.toutMarquerLu(10L);

        assertThat(a.isLue()).isTrue();
        assertThat(b.isLue()).isTrue();
        verify(repository).saveAll(List.of(a, b));
    }
}
