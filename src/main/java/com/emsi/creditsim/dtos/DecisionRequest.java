package com.emsi.creditsim.dtos;

import jakarta.validation.constraints.Size;

/** Décision du gestionnaire : motif (obligatoire pour un rejet) et commentaire interne facultatif. */
public record DecisionRequest(@Size(max = 2000) String motif, @Size(max = 2000) String commentaireInterne) {
}
