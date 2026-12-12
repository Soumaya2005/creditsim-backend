package com.emsi.creditsim.dtos;

import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;

import java.time.LocalDateTime;

/** Vue publique d'un utilisateur : n'expose jamais le mot de passe haché. */
public record UtilisateurDto(Long id, String nom, String prenom, String email, Role role, LocalDateTime dateCreation) {

    public static UtilisateurDto from(Utilisateur u) {
        return new UtilisateurDto(u.getId(), u.getNom(), u.getPrenom(), u.getEmail(), u.getRole(), u.getDateCreation());
    }
}
