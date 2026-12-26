package com.emsi.creditsim.dtos;

import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.services.impl.CalculCredit;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Vue d'une demande renvoyée au client : sans la note interne du gestionnaire. */
public record DemandeResponseDTO(
        Long id,
        BigDecimal montant,
        Integer dureeMois,
        BigDecimal revenusMensuels,
        BigDecimal chargesMensuelles,
        String situationPro,
        Integer scoreRisque,
        BigDecimal tauxPropose,
        BigDecimal mensualite,
        StatutDemande statut,
        String motifDecision,
        LocalDateTime dateSoumission,
        boolean analyseEnCours) {

    public static DemandeResponseDTO from(DemandeCredit d) {
        BigDecimal mensualite = d.getTauxPropose() == null ? null
                : CalculCredit.mensualite(d.getMontant(), d.getDureeMois(), d.getTauxPropose());
        return new DemandeResponseDTO(
                d.getId(), d.getMontant(), d.getDureeMois(), d.getRevenusMensuels(), d.getChargesMensuelles(),
                d.getSituationPro(), d.getScoreRisque(), d.getTauxPropose(), mensualite,
                d.getStatut(), d.getMotifDecision(), d.getDateSoumission(), d.isAnalyseEnCours());
    }
}
