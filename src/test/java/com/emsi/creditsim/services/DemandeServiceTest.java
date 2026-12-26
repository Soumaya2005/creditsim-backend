package com.emsi.creditsim.services;

import com.emsi.creditsim.dtos.DemandeRequestDTO;
import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.DemandeCreditRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Logique métier des demandes, testée sans base de données (dépôt, scoring et notifications simulés). */
class DemandeServiceTest {

    private DemandeCreditRepository repository;
    private AnalyseDemandeService analyse;
    private NotificationService notification;
    private NotificationClientService notificationClient;
    private DemandeService service;

    private Client client;
    private Utilisateur gestionnaire;

    @BeforeEach
    void preparer() {
        repository = mock(DemandeCreditRepository.class);
        analyse = mock(AnalyseDemandeService.class);
        notification = mock(NotificationService.class);
        notificationClient = mock(NotificationClientService.class);
        when(repository.save(any(DemandeCredit.class))).thenAnswer(invocation -> {
            DemandeCredit demande = invocation.getArgument(0);
            if (demande.getId() == null) {
                demande.setId(5L);
            }
            return demande;
        });
        service = new DemandeService(repository, analyse, notification, notificationClient);

        client = new Client();
        client.setId(10L);
        client.setNom("Alaoui");
        client.setPrenom("Sara");
        client.setEmail("sara@test.ma");
        client.setRole(Role.CLIENT);
        client.setDateNaissance(LocalDate.now().minusYears(35));

        gestionnaire = new Utilisateur();
        gestionnaire.setId(2L);
        gestionnaire.setNom("Bancaire");
        gestionnaire.setPrenom("Gestionnaire");
        gestionnaire.setRole(Role.GESTIONNAIRE);
    }

    private DemandeCredit demandeExistante() {
        DemandeCredit demande = new DemandeCredit();
        demande.setId(1L);
        demande.setClient(client);
        demande.setMontant(new BigDecimal("50000"));
        demande.setDureeMois(60);
        demande.setStatut(StatutDemande.EN_ETUDE);
        when(repository.findById(1L)).thenReturn(Optional.of(demande));
        return demande;
    }

    private static int codeHttp(Throwable erreur) {
        return ((ResponseStatusException) erreur).getStatusCode().value();
    }

    // ---------- Dépôt d'une demande ----------

    @Test
    void soumettreEnregistreLaDemandeEnAnalyseEtLanceLAnalyseEnArrierePlan() {
        DemandeRequestDTO requete = new DemandeRequestDTO(new BigDecimal("50000"), 60,
                new BigDecimal("15000"), new BigDecimal("0"), "CDI");

        DemandeCredit demande = service.soumettre(client, requete);

        // Le client n'attend pas l'IA : la demande est enregistrée tout de suite, sans score, « en analyse ».
        assertThat(demande.getStatut()).isEqualTo(StatutDemande.EN_ETUDE);
        assertThat(demande.isAnalyseEnCours()).isTrue();
        assertThat(demande.getScoreRisque()).isNull();
        assertThat(demande.getClient()).isSameAs(client);
        assertThat(demande.getMontant()).isEqualByComparingTo("50000");
        assertThat(demande.getDureeMois()).isEqualTo(60);
        assertThat(demande.getSituationPro()).isEqualTo("CDI");
        verify(analyse).analyserEnArrierePlan(5L);
    }

    @Test
    void soumettreRenvoieLaDemandeMiseAJourQuandLAnalyseEstDejaTerminee() {
        DemandeCredit analysee = new DemandeCredit();
        analysee.setId(5L);
        analysee.setScoreRisque(88);
        analysee.setAnalyseEnCours(false);
        when(repository.findById(5L)).thenReturn(Optional.of(analysee));

        DemandeCredit demande = service.soumettre(client, new DemandeRequestDTO(new BigDecimal("50000"), 60,
                new BigDecimal("15000"), new BigDecimal("0"), "CDI"));

        assertThat(demande).isSameAs(analysee);
        assertThat(demande.getScoreRisque()).isEqualTo(88);
    }

    @Test
    void soumettreNEnvoieAucuneNotificationAvantLaFinDeLAnalyse() {
        service.soumettre(client, new DemandeRequestDTO(new BigDecimal("50000"), 60,
                new BigDecimal("15000"), new BigDecimal("0"), "CDI"));

        verify(notification, never()).demandeRecue(any());
        verify(notificationClient, never()).analyseTerminee(any());
    }

    // ---------- Lecture ----------

    @Test
    void trouverUneDemandeInexistanteLeveUneErreur404() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.trouver(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("introuvable");
    }

    @Test
    void listerParClientEtListerToutesInterrogentLeDepot() {
        DemandeCredit demande = new DemandeCredit();
        when(repository.findByClientIdOrderByDateSoumissionDesc(10L)).thenReturn(List.of(demande));
        when(repository.findAllByOrderByDateSoumissionDesc()).thenReturn(List.of(demande, new DemandeCredit()));

        assertThat(service.listerParClient(10L)).containsExactly(demande);
        assertThat(service.listerToutes()).hasSize(2);
    }

    // ---------- Décision du gestionnaire ----------

    @Test
    void validerSansMotifUtiliseLeMotifParDefautEtPrevientLeClient() {
        DemandeCredit demande = demandeExistante();

        DemandeCredit resultat = service.valider(1L, gestionnaire, null, "   ");

        assertThat(resultat.getStatut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(resultat.getMotifDecision()).isEqualTo("Dossier validé par le gestionnaire.");
        assertThat(resultat.getGestionnaire()).isSameAs(gestionnaire);
        assertThat(resultat.getCommentaireInterne()).isNull();
        verify(notification).decisionPrise(demande);
    }

    @Test
    void validerAvecMotifEtCommentaireLesEnregistreSansEspacesInutiles() {
        demandeExistante();

        DemandeCredit resultat = service.valider(1L, gestionnaire, "  Dossier solide  ", "  Revenus vérifiés  ");

        assertThat(resultat.getMotifDecision()).isEqualTo("Dossier solide");
        assertThat(resultat.getCommentaireInterne()).isEqualTo("Revenus vérifiés");
    }

    @Test
    void rejeterSansMotifEstRefuseEtRienNEstEnregistre() {
        demandeExistante();

        assertThatThrownBy(() -> service.rejeter(1L, gestionnaire, "  ", null))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(400))
                .hasMessageContaining("motif");
        assertThatThrownBy(() -> service.rejeter(1L, gestionnaire, null, null))
                .isInstanceOf(ResponseStatusException.class);

        verify(repository, never()).save(any(DemandeCredit.class));
        verify(notification, never()).decisionPrise(any(DemandeCredit.class));
    }

    @Test
    void rejeterAvecMotifPasseLaDemandeEnRefusee() {
        DemandeCredit demande = demandeExistante();

        DemandeCredit resultat = service.rejeter(1L, gestionnaire, " Pièces manquantes ", "A revoir");

        assertThat(resultat.getStatut()).isEqualTo(StatutDemande.REFUSEE);
        assertThat(resultat.getMotifDecision()).isEqualTo("Pièces manquantes");
        assertThat(resultat.getCommentaireInterne()).isEqualTo("A revoir");
        assertThat(resultat.getGestionnaire()).isSameAs(gestionnaire);
        verify(notification).decisionPrise(demande);
    }

    @Test
    void decisionSurUneDemandeInconnueLeveUneErreur404() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.valider(99L, gestionnaire, null, null))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.rejeter(99L, gestionnaire, "motif", null))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(notification, never()).decisionPrise(any(DemandeCredit.class));
    }

    @Test
    void commenterMetAJourLaNoteInterneSansChangerLeStatut() {
        DemandeCredit demande = demandeExistante();

        DemandeCredit resultat = service.commenter(1L, "Appeler le client");

        assertThat(resultat.getCommentaireInterne()).isEqualTo("Appeler le client");
        assertThat(resultat.getStatut()).isEqualTo(StatutDemande.EN_ETUDE);
        verify(repository).save(demande);
        verify(notification, never()).decisionPrise(any(DemandeCredit.class));
    }

    @Test
    void validerEtRejeterCreentUneNotificationPourLeClient() {
        DemandeCredit demande = demandeExistante();

        service.valider(1L, gestionnaire, null, null);
        service.rejeter(1L, gestionnaire, "Revenus insuffisants", null);

        verify(notificationClient, times(2)).decisionGestionnaire(demande);
    }

    @Test
    void decisionPendantQueLIAAnalyseEncoreEstRefuseeAvecUneErreur409() {
        DemandeCredit demande = demandeExistante();
        demande.setAnalyseEnCours(true);

        assertThatThrownBy(() -> service.valider(1L, gestionnaire, null, null))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(409));
        assertThatThrownBy(() -> service.rejeter(1L, gestionnaire, "motif", null))
                .isInstanceOf(ResponseStatusException.class);

        assertThat(demande.getStatut()).isEqualTo(StatutDemande.EN_ETUDE);
        verify(notificationClient, never()).decisionGestionnaire(any(DemandeCredit.class));
    }
}
