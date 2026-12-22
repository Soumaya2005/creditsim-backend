package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.DemandeCredit;

/** Génération des documents PDF. */
public interface DocumentService {

    /** Fiche récapitulative d'un dossier de crédit (profil du client, demande, score, décision). */
    byte[] genererFicheDemande(DemandeCredit demande);

    /** Récapitulatif remis au client : sans la note interne ni le nom du gestionnaire. */
    byte[] genererRecapitulatifClient(DemandeCredit demande);
}
