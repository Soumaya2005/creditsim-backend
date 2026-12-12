package com.emsi.creditsim.dtos;

/** Réponse de la connexion : le jeton JWT à renvoyer dans l'en-tête "Authorization: Bearer ...". */
public record LoginResponse(String token, String tokenType, long expiresIn, UtilisateurDto user) {
}
