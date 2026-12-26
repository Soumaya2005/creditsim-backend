package com.emsi.creditsim.controllers;

import com.emsi.creditsim.dtos.NotificationDto;
import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.repositories.ClientRepository;
import com.emsi.creditsim.services.NotificationClientService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Notifications du client connecté (/api/client/notifications). */
@RestController
@RequestMapping("/api/client/notifications")
public class NotificationController {

    private final NotificationClientService service;
    private final ClientRepository clientRepository;

    public NotificationController(NotificationClientService service, ClientRepository clientRepository) {
        this.service = service;
        this.clientRepository = clientRepository;
    }

    /** Les 50 dernières notifications, la plus récente en premier. */
    @GetMapping
    public List<NotificationDto> mesNotifications(Authentication auth) {
        return service.lister(clientConnecte(auth).getId()).stream().map(NotificationDto::from).toList();
    }

    @PutMapping("/{id}/lue")
    public NotificationDto marquerLue(@PathVariable Long id, Authentication auth) {
        return NotificationDto.from(service.marquerLue(id, clientConnecte(auth).getId()));
    }

    @PutMapping("/lues")
    public ResponseEntity<Void> toutMarquerLu(Authentication auth) {
        service.toutMarquerLu(clientConnecte(auth).getId());
        return ResponseEntity.noContent().build();
    }

    private Client clientConnecte(Authentication auth) {
        return clientRepository.findByEmail(auth.getName()).orElseThrow();
    }
}
