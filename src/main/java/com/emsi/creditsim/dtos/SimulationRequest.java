package com.emsi.creditsim.dtos;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Simulation de prêt par un visiteur : montant et durée. */
public record SimulationRequest(@NotNull @Positive BigDecimal montant, @NotNull @Positive Integer dureeMois) {
}
