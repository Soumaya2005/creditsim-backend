package com.emsi.creditsim.dtos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Demande créée par l'administrateur : soit pour un client existant (clientId),
 * soit pour un nouveau client dont on fournit toutes les informations (nouveauClient).
 */
public record AdminDemandeRequest(
        Long clientId,
        @Valid NouveauClientRequest nouveauClient,
        @NotNull @Valid DemandeRequestDTO demande) {
}
