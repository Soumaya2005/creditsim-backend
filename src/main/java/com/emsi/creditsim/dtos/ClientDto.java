package com.emsi.creditsim.dtos;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.enums.Role;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Vue d'un client pour l'administrateur : toutes ses informations, jamais le mot de passe haché. */
public record ClientDto(Long id, String nom, String prenom, String email, Role role, String cin, String telephone,
                        String adresse, LocalDate dateNaissance, Integer age, LocalDateTime dateCreation) {

    public static ClientDto from(Client c) {
        return new ClientDto(c.getId(), c.getNom(), c.getPrenom(), c.getEmail(), c.getRole(), c.getCin(),
                c.getTelephone(), c.getAdresse(), c.getDateNaissance(), c.getAge(), c.getDateCreation());
    }
}
