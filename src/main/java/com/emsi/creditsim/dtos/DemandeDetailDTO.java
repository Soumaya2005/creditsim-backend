package com.emsi.creditsim.dtos;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.services.impl.CalculCredit;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Vue complète d'une demande pour le gestionnaire et l'administrateur : profil du client et note interne. */
public record DemandeDetailDTO(
        Long id,
        Long clientId,
        String clientNom,
        String clientPrenom,
        String clientEmail,
        String clientCin,
        String clientTelephone,
        String clientAdresse,
        LocalDate clientDateNaissance,
        Integer clientAge,
        BigDecimal montant,
        Integer dureeMois,
        BigDecimal revenusMensuels,
        BigDecimal chargesMensuelles,
        String situationPro,
        Integer scoreRisque,
        /** VERT, ORANGE ou ROUGE selon le score (code couleur du tableau de bord gestionnaire). */
        String couleur,
        BigDecimal tauxPropose,
        BigDecimal mensualite,
        StatutDemande statut,
        String motifDecision,
        String commentaireInterne,
        String gestionnaireNom,
        LocalDateTime dateSoumission,
        boolean analyseEnCours) {

    public static DemandeDetailDTO from(DemandeCredit d) {
        Client c = d.getClient();
        BigDecimal mensualite = d.getTauxPropose() == null ? null
                : CalculCredit.mensualite(d.getMontant(), d.getDureeMois(), d.getTauxPropose());
        String gestionnaire = d.getGestionnaire() == null ? null
                : d.getGestionnaire().getPrenom() + " " + d.getGestionnaire().getNom();
        return new DemandeDetailDTO(
                d.getId(), c.getId(), c.getNom(), c.getPrenom(), c.getEmail(), c.getCin(), c.getTelephone(),
                c.getAdresse(), c.getDateNaissance(), c.getAge(),
                d.getMontant(), d.getDureeMois(), d.getRevenusMensuels(), d.getChargesMensuelles(), d.getSituationPro(),
                d.getScoreRisque(), couleur(d.getScoreRisque()), d.getTauxPropose(), mensualite,
                d.getStatut(), d.getMotifDecision(), d.getCommentaireInterne(), gestionnaire, d.getDateSoumission(),
                d.isAnalyseEnCours());
    }

    /** Vert : bon dossier (score >= 70) ; orange : à examiner (>= 40) ; rouge : risqué. */
    public static String couleur(Integer score) {
        if (score == null) {
            return "ORANGE";
        }
        if (score >= 70) {
            return "VERT";
        }
        return score >= 40 ? "ORANGE" : "ROUGE";
    }
}
