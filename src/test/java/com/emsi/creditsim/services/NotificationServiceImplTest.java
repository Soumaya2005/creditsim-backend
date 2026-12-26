package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.services.impl.NotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** E-mails envoyés au client : contenu des messages, et tolérance à l'absence ou à la panne du serveur SMTP. */
class NotificationServiceImplTest {

    private ObjectProvider<JavaMailSender> fournisseur;
    private JavaMailSender expediteurMail;
    private NotificationServiceImpl service;
    private DemandeCredit demande;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void preparer() {
        fournisseur = mock(ObjectProvider.class);
        expediteurMail = mock(JavaMailSender.class);
        when(fournisseur.getIfAvailable()).thenReturn(expediteurMail);
        service = new NotificationServiceImpl(fournisseur, "no-reply@creditsim.test");

        Client client = new Client();
        client.setPrenom("Sara");
        client.setEmail("sara@test.ma");

        demande = new DemandeCredit();
        demande.setId(3L);
        demande.setClient(client);
        demande.setMontant(new BigDecimal("50000"));
        demande.setDureeMois(60);
        demande.setScoreRisque(88);
        demande.setTauxPropose(new BigDecimal("7.00"));
        demande.setStatut(StatutDemande.EN_ETUDE);
    }

    private SimpleMailMessage messageEnvoye() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(expediteurMail).send(captor.capture());
        return captor.getValue();
    }

    @Test
    void laccuseDeReceptionContientLesInformationsDeLaDemande() {
        service.demandeRecue(demande);

        SimpleMailMessage message = messageEnvoye();
        assertThat(message.getTo()).containsExactly("sara@test.ma");
        assertThat(message.getFrom()).isEqualTo("no-reply@creditsim.test");
        assertThat(message.getSubject()).contains("demande n°3");
        assertThat(message.getText()).contains("Sara").contains("50000").contains("60 mois")
                .contains("88/100").contains("en cours d'étude").contains("Taux proposé");
    }

    @Test
    void laccuseDeReceptionOmetLeTauxQuandIlNExistePas() {
        demande.setTauxPropose(null);

        service.demandeRecue(demande);

        assertThat(messageEnvoye().getText()).doesNotContain("Taux proposé");
    }

    @Test
    void lEmailDeDecisionIndiqueLeNouveauStatutEtLeMotif() {
        demande.setStatut(StatutDemande.REFUSEE);
        demande.setMotifDecision("Pièces manquantes");

        service.decisionPrise(demande);

        SimpleMailMessage message = messageEnvoye();
        assertThat(message.getSubject()).contains("décision").contains("n°3");
        assertThat(message.getText()).contains("refusée").contains("Pièces manquantes");
    }

    @Test
    void sansServeurSmtpRienNEstEnvoyeEtAucuneErreurNEstLevee() {
        when(fournisseur.getIfAvailable()).thenReturn(null);

        assertThatCode(() -> service.demandeRecue(demande)).doesNotThrowAnyException();
        assertThatCode(() -> service.decisionPrise(demande)).doesNotThrowAnyException();
    }

    @Test
    void uneErreurDEnvoiNeBloquePasLeTraitementDeLaDemande() {
        doThrow(new MailSendException("serveur indisponible")).when(expediteurMail).send(any(SimpleMailMessage.class));

        assertThatCode(() -> service.demandeRecue(demande)).doesNotThrowAnyException();
        assertThatCode(() -> service.decisionPrise(demande)).doesNotThrowAnyException();
    }
}
