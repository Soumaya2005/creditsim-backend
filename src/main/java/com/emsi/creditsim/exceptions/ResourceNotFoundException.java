package com.emsi.creditsim.exceptions;

/** Ressource introuvable (réponse HTTP 404). */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
