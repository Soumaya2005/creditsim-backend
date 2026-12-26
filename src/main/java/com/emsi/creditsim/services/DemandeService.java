package com.emsi.creditsim.services;

import com.emsi.creditsim.dtos.DemandeRequestDTO;
import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.DemandeCreditRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Logique métier des demandes de crédit : dépôt, scoring, décision du gestionnaire. */
@Service
public class DemandeService {

    private final DemandeCreditRepository demandeRepository;
    private final AnalyseDemandeService analyseService;
    private final NotificationService notificationService;
    private final NotificationClientService notificationClientService;

    public DemandeService(DemandeCreditRepository demandeRepository, AnalyseDemandeService analyseService,
                          NotificationService notificationService,
                          NotificationClientService notificationClientService) {
        this.demandeRepository = demandeRepository;
        this.analyseService = analyseService;
        this.notificationService = notificationService;
        this.notificationClientService = notificationClientService;
    }

    /**
     * Enregistre la demande tout de suite (statut EN_ETUDE, analyse en cours) puis lance l'analyse IA en arrière-plan :
     * le client n'attend pas le modèle. Quand l'analyse se termine, le score est enregistré et le client est notifié.
     * La demande reste EN_ETUDE : seul le gestionnaire pourra la valider ou la rejeter.
     */
    public DemandeCredit soumettre(Client client, DemandeRequestDTO requete) {
        DemandeCredit demande = new DemandeCredit();
        demande.setClient(client);
        demande.setMontant(requete.montant());
        demande.setDureeMois(requete.dureeMois());
        demande.setRevenusMensuels(requete.revenusMensuels());
        demande.setChargesMensuelles(requete.chargesMensuelles());
        demande.setSituationPro(requete.situationPro());
        demande.setStatut(StatutDemande.EN_ETUDE);
        demande.setAnalyseEnCours(true);

        DemandeCredit enregistree = demandeRepository.save(demande);
        analyseService.analyserEnArrierePlan(enregistree.getId());
        // Avec l'exécution synchrone (tests), l'analyse est déjà terminée : on renvoie la version à jour.
        return demandeRepository.findById(enregistree.getId()).orElse(enregistree);
    }

    @Transactional(readOnly = true)
    public List<DemandeCredit> listerParClient(Long clientId) {
        return demandeRepository.findByClientIdOrderByDateSoumissionDesc(clientId);
    }

    @Transactional(readOnly = true)
    public List<DemandeCredit> listerToutes() {
        return demandeRepository.findAllByOrderByDateSoumissionDesc();
    }

    @Transactional(readOnly = true)
    public DemandeCredit trouver(Long id) {
        return demandeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Demande introuvable."));
    }

    /** Valide la demande (le motif est facultatif). */
    @Transactional
    public DemandeCredit valider(Long id, Utilisateur gestionnaire, String motif, String commentaire) {
        String texte = (motif == null || motif.isBlank()) ? "Dossier validé par le gestionnaire." : motif.trim();
        return decider(id, gestionnaire, StatutDemande.ACCEPTEE, texte, commentaire);
    }

    /** Rejette la demande : le motif est obligatoire. */
    @Transactional
    public DemandeCredit rejeter(Long id, Utilisateur gestionnaire, String motif, String commentaire) {
        if (motif == null || motif.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif du rejet est obligatoire.");
        }
        return decider(id, gestionnaire, StatutDemande.REFUSEE, motif.trim(), commentaire);
    }

    @Transactional
    public DemandeCredit commenter(Long id, String commentaire) {
        DemandeCredit demande = trouver(id);
        demande.setCommentaireInterne(commentaire);
        return demandeRepository.save(demande);
    }

    private DemandeCredit decider(Long id, Utilisateur gestionnaire, StatutDemande statut, String motif, String commentaire) {
        DemandeCredit demande = trouver(id);
        if (demande.isAnalyseEnCours()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "L'analyse de l'IA est encore en cours : réessayez dans un instant.");
        }
        demande.setGestionnaire(gestionnaire);
        demande.setStatut(statut);
        demande.setMotifDecision(motif);
        if (commentaire != null && !commentaire.isBlank()) {
            demande.setCommentaireInterne(commentaire.trim());
        }
        DemandeCredit enregistree = demandeRepository.save(demande);
        notificationService.decisionPrise(enregistree);
        notificationClientService.decisionGestionnaire(enregistree);
        return enregistree;
    }
}