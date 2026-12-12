package com.emsi.creditsim.dtos;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Mise à jour du commentaire interne d'un dossier. */
public record CommentaireRequest(@NotNull @Size(max = 2000) String commentaireInterne) {
}
