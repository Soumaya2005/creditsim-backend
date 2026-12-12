package com.emsi.creditsim.dtos;

import com.emsi.creditsim.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Création d'un compte par l'administrateur : gestionnaire ou administrateur (les clients s'inscrivent seuls). */
public record CreerUtilisateurRequest(
        @NotBlank @Size(max = 50) String nom,
        @NotBlank @Size(max = 50) String prenom,
        @NotBlank @Email @Size(max = 150) String email,
        @NotBlank @Size(min = 6, message = "Le mot de passe doit contenir au moins 6 caractères") String motDePasse,
        @NotNull Role role) {
}
