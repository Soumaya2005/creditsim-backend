package com.emsi.creditsim.dtos;

import jakarta.validation.constraints.NotBlank;

/** Corps JSON de la connexion. */
public record LoginRequest(@NotBlank String email, @NotBlank String password) {
}
