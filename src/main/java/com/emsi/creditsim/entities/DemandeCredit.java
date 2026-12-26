package com.emsi.creditsim.entities;

import com.emsi.creditsim.enums.StatutDemande;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Demande de crédit déposée par un client (table "demandes_credit"). */
@Entity
@Table(name = "demandes_credit")
@Getter
@Setter
@NoArgsConstructor
public class DemandeCredit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    /** Gestionnaire qui a traité le dossier (vide tant que la demande n'est pas affectée). */
    @ManyToOne
    @JoinColumn(name = "gestionnaire_id")
    private Utilisateur gestionnaire;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal montant;

    @Column(name = "duree_mois", nullable = false)
    private Integer dureeMois;

    @Column(name = "revenus_mensuels", nullable = false, precision = 12, scale = 2)
    private BigDecimal revenusMensuels;

    @Column(name = "charges_mensuelles", nullable = false, precision = 12, scale = 2)
    private BigDecimal chargesMensuelles;

    @Column(name = "situation_pro", nullable = false, length = 50)
    private String situationPro;

    /** Score du moteur de règles, de 0 (risque maximal) à 100. */
    @Column(name = "score_risque")
    private Integer scoreRisque;

    @Column(name = "taux_propose", precision = 5, scale = 2)
    private BigDecimal tauxPropose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatutDemande statut = StatutDemande.SOUMISE;

    @Column(name = "motif_decision", columnDefinition = "TEXT")
    private String motifDecision;

    /** Note réservée au gestionnaire : jamais renvoyée au client. */
    @Column(name = "commentaire_interne", columnDefinition = "TEXT")
    private String commentaireInterne;

    /** Vrai tant que l'IA analyse la demande (le client voit alors la page « analyse en cours »). */
    @Column(name = "analyse_en_cours", nullable = false, columnDefinition = "boolean default false")
    private boolean analyseEnCours = false;

    @Column(name = "date_soumission", updatable = false)
    private LocalDateTime dateSoumission = LocalDateTime.now();
}
