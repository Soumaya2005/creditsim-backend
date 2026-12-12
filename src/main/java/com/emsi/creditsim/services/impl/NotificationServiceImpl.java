package com.emsi.creditsim.services.impl;

import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.services.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Envoie les e-mails via le serveur SMTP configuré (spring.mail.host). Si aucun serveur n'est configuré,
 * le message est seulement écrit dans les logs : l'application fonctionne sans SMTP.
 * Une erreur d'envoi ne bloque jamais le traitement de la demande.
 */
@Service
public class NotificationServiceImpl implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationServiceImpl.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String expediteur;

    public NotificationServiceImpl(ObjectProvider<JavaMailSender> mailSender,
                                   @Value("${creditsim.mail.from:no-reply@creditsim.local}") String expediteur) {
        this.mailSender = mailSender;
        this.expediteur = expediteur;
    }

    @Override
    public void demandeRecue(DemandeCredit d) {
        String texte = "Bonjour " + d.getClient().getPrenom() + ",\n\n"
                + "Votre demande de crédit n°" + d.getId() + " de " + d.getMontant() + " DH sur " + d.getDureeMois()
                + " mois a bien été reçue.\n"
                + "Score : " + d.getScoreRisque() + "/100. Statut : " + libelle(d.getStatut()) + ".\n"
                + (d.getTauxPropose() != null ? "Taux proposé : " + d.getTauxPropose() + " %.\n" : "")
                + "\nCette décision est préliminaire : un gestionnaire peut encore étudier votre dossier.\n\nCreditSim";
        envoyer(d.getClient().getEmail(), "CreditSim - demande n°" + d.getId() + " reçue", texte);
    }

    @Override
    public void decisionPrise(DemandeCredit d) {
        String texte = "Bonjour " + d.getClient().getPrenom() + ",\n\n"
                + "Votre demande de crédit n°" + d.getId() + " est désormais : " + libelle(d.getStatut()) + ".\n"
                + (d.getMotifDecision() != null ? "Motif : " + d.getMotifDecision() + "\n" : "")
                + "\nCreditSim";
        envoyer(d.getClient().getEmail(), "CreditSim - décision sur la demande n°" + d.getId(), texte);
    }

    private String libelle(StatutDemande statut) {
        return switch (statut) {
            case SOUMISE -> "soumise";
            case EN_ETUDE -> "en cours d'étude";
            case ACCEPTEE -> "acceptée";
            case REFUSEE -> "refusée";
        };
    }

    private void envoyer(String destinataire, String sujet, String texte) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            log.info("SMTP non configuré : e-mail à {} non envoyé (sujet : {})", destinataire, sujet);
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(expediteur);
            message.setTo(destinataire);
            message.setSubject(sujet);
            message.setText(texte);
            sender.send(message);
        } catch (Exception e) {
            log.warn("Échec de l'envoi de l'e-mail à {} : {}", destinataire, e.getMessage());
        }
    }
}
