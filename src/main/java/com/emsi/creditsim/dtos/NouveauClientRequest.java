package com.emsi.creditsim.dtos;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Informations d'un client créé par l'administrateur (seul ou en même temps qu'une demande).
 * Le mot de passe est facultatif : sans mot de passe, le compte existe mais personne ne peut s'y connecter.
 */
public record NouveauClientRequest(
        @NotBlank @Size(max = 50) String nom,
        @NotBlank @Size(max = 50) String prenom,
        @NotBlank @Email @Size(max = 150) String email,
        @Size(min = 6, message = "Le mot de passe doit contenir au moins 6 caractères") String motDePasse,
        @NotBlank @Size(max = 20) String cin,
        @NotBlank @Size(max = 20) String telephone,
        @Size(max = 255) String adresse,
        @NotNull @Past LocalDate dateNaissance) {
}
