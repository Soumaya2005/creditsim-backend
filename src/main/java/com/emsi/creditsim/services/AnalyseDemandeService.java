package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.repositories.DemandeCreditRepository;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Analyse d'une demande (règles + IA) exécutée en arrière-plan.
 * Quand elle se termine, le score et la décision préliminaire sont enregistrés et le client est notifié.
 */
@Service
public class AnalyseDemandeService {

    private static final Logger log = LoggerFactory.getLogger(AnalyseDemandeService.class);

    static final String MOTIF_ECHEC =
            "L'analyse automatique n'a pas pu aboutir : un gestionnaire étudiera votre dossier.";

    private final DemandeCreditRepository demandeRepository;
    private final ScoringService scoringService;
    private final NotificationService notificationService;
    private final NotificationClientService notificationClientService;

    public AnalyseDemandeService(DemandeCreditRepository demandeRepository, ScoringService scoringService,
                                 NotificationService notificationService,
                                 NotificationClientService notificationClientService) {
        this.demandeRepository = demandeRepository;
        this.scoringService = scoringService;
        this.notificationService = notificationService;
        this.notificationClientService = notificationClientService;
    }

    /** Après un redémarrage, relance les analyses restées en cours pour que aucune demande ne reste bloquée. */
    @EventListener(ApplicationReadyEvent.class)
    public void reprendreAnalysesInterrompues() {
        List<Long> ids = demandeRepository.findByAnalyseEnCoursTrue().stream().map(DemandeCredit::getId).toList();
        if (ids.isEmpty()) {
            return;
        }
        Thread fil = new Thread(() -> ids.forEach(this::analyser), "reprise-analyses");
        fil.setDaemon(true);
        fil.start();
    }

    /** Lance l'analyse sans bloquer l'appelant (la demande doit déjà être enregistrée). */
    @Async("analyseExecutor")
    public void analyserEnArrierePlan(Long demandeId) {
        analyser(demandeId);
    }

    /** Calcule le score, enregistre le résultat, puis prévient le client. */
    void analyser(Long demandeId) {
        DemandeCredit demande = demandeRepository.findById(demandeId).orElse(null);
        if (demande == null) {
            return; // la demande a été supprimée entre-temps
        }
        try {
            ResultatScoring resultat = scoringService.evaluer(demande.getMontant(), demande.getDureeMois(),
                    demande.getRevenusMensuels(), demande.getChargesMensuelles(), demande.getClient().getAge(),
                    demande.getSituationPro());
            demande.setScoreRisque(resultat.score());
            demande.setTauxPropose(resultat.tauxPropose());
            demande.setMotifDecision(resultat.motif());
        } catch (RuntimeException e) {
            log.warn("Analyse de la demande {} impossible : {}", demandeId, e.getMessage());
            demande.setMotifDecision(MOTIF_ECHEC);
        }
        // La décision finale appartient au gestionnaire : la demande reste EN_ETUDE.
        demande.setStatut(StatutDemande.EN_ETUDE);
        demande.setAnalyseEnCours(false);
        DemandeCredit enregistree = demandeRepository.save(demande);
        notificationClientService.analyseTerminee(enregistree);
        if (enregistree.getScoreRisque() != null) {
            notificationService.demandeRecue(enregistree);
        }
    }
}
