package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.entities.Notification;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.enums.TypeNotification;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Notifications affichées dans l'application (la cloche du client), en plus des e-mails. */
@Service
public class NotificationClientService {

    private final NotificationRepository repository;

    public NotificationClientService(NotificationRepository repository) {
        this.repository = repository;
    }

    /** L'IA a terminé : le client est invité à consulter la décision préliminaire. */
    public Notification analyseTerminee(DemandeCredit demande) {
        return creer(demande, TypeNotification.ANALYSE_TERMINEE,
                "L'analyse de l'IA de votre demande n°" + demande.getId()
                        + " est terminée. Consultez la décision de l'IA pour votre demande.");
    }

    /** Le gestionnaire a validé ou rejeté la demande : la décision et le motif sont dans la notification. */
    public Notification decisionGestionnaire(DemandeCredit demande) {
        boolean acceptee = demande.getStatut() == StatutDemande.ACCEPTEE;
        String motif = demande.getMotifDecision() == null || demande.getMotifDecision().isBlank()
                ? "" : " Motif : " + demande.getMotifDecision();
        return creer(demande, TypeNotification.DECISION_GESTIONNAIRE,
                "Le gestionnaire a " + (acceptee ? "validé" : "rejeté") + " votre demande n°" + demande.getId() + "."
                        + motif + " Ouvrez le détail de votre demande pour en savoir plus.");
    }

    @Transactional(readOnly = true)
    public List<Notification> lister(Long clientId) {
        return repository.findTop50ByClientIdOrderByDateCreationDescIdDesc(clientId);
    }

    @Transactional
    public Notification marquerLue(Long id, Long clientId) {
        Notification n = repository.findByIdAndClientId(id, clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification introuvable."));
        n.setLue(true);
        return repository.save(n);
    }

    @Transactional
    public void toutMarquerLu(Long clientId) {
        List<Notification> nonLues = repository.findByClientIdAndLueFalse(clientId);
        nonLues.forEach(n -> n.setLue(true));
        repository.saveAll(nonLues);
    }

    private Notification creer(DemandeCredit demande, TypeNotification type, String message) {
        Notification n = new Notification();
        n.setClientId(demande.getClient().getId());
        n.setDemandeId(demande.getId());
        n.setType(type);
        n.setMessage(message);
        return repository.save(n);
    }
}
