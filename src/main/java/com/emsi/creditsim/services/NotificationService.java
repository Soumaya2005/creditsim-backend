package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.DemandeCredit;

/** Envoi des e-mails de notification au client. */
public interface NotificationService {

    /** Accusé de réception envoyé après le dépôt d'une demande (avec la décision préliminaire). */
    void demandeRecue(DemandeCredit demande);

    /** Message envoyé quand un gestionnaire valide ou rejette le dossier. */
    void decisionPrise(DemandeCredit demande);
}
