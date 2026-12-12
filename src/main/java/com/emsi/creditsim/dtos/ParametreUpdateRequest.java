package com.emsi.creditsim.dtos;

import jakarta.validation.constraints.NotBlank;

/** Nouvelle valeur d'un paramètre de scoring (nombre positif, ex. "40" ou "7.5"). */
public record ParametreUpdateRequest(@NotBlank String valeur) {
}
