package com.emsi.creditsim.controllers;

import com.emsi.creditsim.dtos.NotificationDto;
import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.Notification;
import com.emsi.creditsim.enums.TypeNotification;
import com.emsi.creditsim.repositories.ClientRepository;
import com.emsi.creditsim.services.NotificationClientService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Contrôleur des notifications, testé sans serveur. */
class NotificationControllerTest {

    private NotificationClientService service;
    private NotificationController controleur;
    private Authentication auth;
    private Notification notification;

    @BeforeEach
    void preparer() {
        service = mock(NotificationClientService.class);
        ClientRepository clients = mock(ClientRepository.class);
        Client sara = new Client();
        sara.setId(10L);
        when(clients.findByEmail("sara@test.ma")).thenReturn(Optional.of(sara));
        auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("sara@test.ma");
        controleur = new NotificationController(service, clients);

        notification = new Notification();
        notification.setId(3L);
        notification.setClientId(10L);
        notification.setDemandeId(7L);
        notification.setType(TypeNotification.ANALYSE_TERMINEE);
        notification.setMessage("Analyse terminée");
    }

    @Test
    void mesNotificationsRenvoieCellesDuClientConnecte() {
        when(service.lister(10L)).thenReturn(List.of(notification));

        List<NotificationDto> reponse = controleur.mesNotifications(auth);

        assertThat(reponse).hasSize(1);
        assertThat(reponse.get(0).demandeId()).isEqualTo(7L);
        assertThat(reponse.get(0).lue()).isFalse();
    }

    @Test
    void marquerLueRenvoieLaNotificationLue() {
        notification.setLue(true);
        when(service.marquerLue(3L, 10L)).thenReturn(notification);

        assertThat(controleur.marquerLue(3L, auth).lue()).isTrue();
    }

    @Test
    void toutMarquerLuRepond204() {
        assertThat(controleur.toutMarquerLu(auth).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(service).toutMarquerLu(10L);
    }
}
