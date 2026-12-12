package com.emsi.creditsim.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

/** Corps JSON d'une nouvelle demande de crédit (l'âge est déduit de la date de naissance du client). */
public record DemandeRequestDTO(
        @NotNull @Positive BigDecimal montant,
        @NotNull @Positive Integer dureeMois,
        @NotNull @Positive BigDecimal revenusMensuels,
        @NotNull @PositiveOrZero BigDecimal chargesMensuelles,
        @NotBlank String situationPro) {
}
