package com.emsi.creditsim.controllers;

import com.emsi.creditsim.dtos.CommentaireRequest;
import com.emsi.creditsim.dtos.DecisionRequest;
import com.emsi.creditsim.dtos.DemandeDetailDTO;
import com.emsi.creditsim.dtos.DemandeRequestDTO;
import com.emsi.creditsim.dtos.DemandeResponseDTO;
import com.emsi.creditsim.dtos.ProfilRequest;
import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.ClientRepository;
import com.emsi.creditsim.repositories.DemandeCreditRepository;
import com.emsi.creditsim.repositories.UtilisateurRepository;
import com.emsi.creditsim.services.DemandeService;
import com.emsi.creditsim.services.DocumentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Contrôleur des demandes (espaces client et gestionnaire), testé sans serveur : services et dépôts simulés. */
class DemandeControllerTest {

    private DemandeService demandeService;
    private DocumentService documentService;
    private ClientRepository clients;
    private UtilisateurRepository utilisateurs;
    private DemandeCreditRepository demandes;
    private DemandeController controleur;

    private Client sara;
    private Client autre;
    private Authentication authSara;

    @BeforeEach
    void preparer() {
        demandeService = mock(DemandeService.class);
        documentService = mock(DocumentService.class);
        clients = mock(ClientRepository.class);
        utilisateurs = mock(UtilisateurRepository.class);
        demandes = mock(DemandeCreditRepository.class);
        controleur = new DemandeController(demandeService, documentService, clients, utilisateurs, demandes);

        sara = unClient(1L, "sara@test.ma");
        autre = unClient(2L, "omar@test.ma");
        authSara = mock(Authentication.class);
        when(authSara.getName()).thenReturn("sara@test.ma");
        when(clients.findByEmail("sara@test.ma")).thenReturn(Optional.of(sara));
        when(clients.save(any(Client.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static Client unClient(Long id, String email) {
        Client c = new Client();
        c.setId(id);
        c.setNom("Nom" + id);
        c.setPrenom("Prenom" + id);
        c.setEmail(email);
        c.setRole(Role.CLIENT);
        c.setCin("CIN" + id);
        c.setTelephone("0600000000");
        c.setDateNaissance(LocalDate.now().minusYears(30));
        return c;
    }

    private static DemandeCredit uneDemande(Long id, Client client, StatutDemande statut) {
        DemandeCredit d = new DemandeCredit();
        d.setId(id);
        d.setClient(client);
        d.setMontant(new BigDecimal("50000"));
        d.setDureeMois(60);
        d.setRevenusMensuels(new BigDecimal("15000"));
        d.setChargesMensuelles(BigDecimal.ZERO);
        d.setSituationPro("CDI");
        d.setStatut(statut);
        return d;
    }

    // ---------- Espace client ----------

    @Test
    void mesDemandesRenvoieSeulementCellesDuClientConnecte() {
        when(demandeService.listerParClient(1L)).thenReturn(List.of(
                uneDemande(5L, sara, StatutDemande.EN_ETUDE), uneDemande(6L, sara, StatutDemande.ACCEPTEE)));

        List<DemandeResponseDTO> liste = controleur.mesDemandes(authSara);

        assertThat(liste).extracting(DemandeResponseDTO::id).containsExactly(5L, 6L);
    }

    @Test
    void soumettreRenvoieLaDemandeCreeeDuClientConnecte() {
        DemandeRequestDTO requete = new DemandeRequestDTO(new BigDecimal("50000"), 60,
                new BigDecimal("15000"), BigDecimal.ZERO, "CDI");
        when(demandeService.soumettre(sara, requete)).thenReturn(uneDemande(9L, sara, StatutDemande.EN_ETUDE));

        DemandeResponseDTO reponse = controleur.soumettre(requete, authSara);

        assertThat(reponse.id()).isEqualTo(9L);
        assertThat(reponse.statut()).isEqualTo(StatutDemande.EN_ETUDE);
    }

    @Test
    void maDemandeRenvoieLeDetailQuandElleAppartientAuClient() {
        when(demandeService.trouver(5L)).thenReturn(uneDemande(5L, sara, StatutDemande.EN_ETUDE));

        assertThat(controleur.maDemande(5L, authSara).id()).isEqualTo(5L);
    }

    @Test
    void maDemandeDUnAutreClientEstIntrouvable() {
        when(demandeService.trouver(7L)).thenReturn(uneDemande(7L, autre, StatutDemande.EN_ETUDE));

        assertThatThrownBy(() -> controleur.maDemande(7L, authSara))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void recapitulatifPdfEstUnTelechargementPdfNommeSelonLaDemande() {
        DemandeCredit demande = uneDemande(5L, sara, StatutDemande.EN_ETUDE);
        when(demandeService.trouver(5L)).thenReturn(demande);
        when(documentService.genererRecapitulatifClient(demande)).thenReturn("%PDF-fake".getBytes());

        ResponseEntity<byte[]> reponse = controleur.recapitulatifPdf(5L, authSara);

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(reponse.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(reponse.getHeaders().getFirst("Content-Disposition")).contains("demande-5.pdf");
        assertThat(new String(reponse.getBody())).startsWith("%PDF");
    }

    @Test
    void recapitulatifPdfDUneDemandeEtrangereEstRefuse() {
        when(demandeService.trouver(7L)).thenReturn(uneDemande(7L, autre, StatutDemande.EN_ETUDE));

        assertThatThrownBy(() -> controleur.recapitulatifPdf(7L, authSara))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(documentService, never()).genererRecapitulatifClient(any());
    }

    @Test
    void supprimerUneDemandeEnEtudeLaSupprime() {
        DemandeCredit demande = uneDemande(5L, sara, StatutDemande.EN_ETUDE);
        when(demandeService.trouver(5L)).thenReturn(demande);

        ResponseEntity<Void> reponse = controleur.supprimerDemande(5L, authSara);

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(demandes).delete(demande);
    }

    @Test
    void supprimerUneDemandeDejaDecideeEstRefuse() {
        when(demandeService.trouver(5L)).thenReturn(uneDemande(5L, sara, StatutDemande.ACCEPTEE));

        ResponseEntity<Void> reponse = controleur.supprimerDemande(5L, authSara);

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(demandes, never()).delete(any(DemandeCredit.class));
    }

    @Test
    void supprimerLaDemandeDUnAutreClientEstInterdit() {
        when(demandeService.trouver(7L)).thenReturn(uneDemande(7L, autre, StatutDemande.EN_ETUDE));

        ResponseEntity<Void> reponse = controleur.supprimerDemande(7L, authSara);

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(demandes, never()).delete(any(DemandeCredit.class));
    }

    @Test
    void modifierProfilMetAJourLesChampsAutorises() {
        ProfilRequest requete = new ProfilRequest();
        requete.setNom("Nouveau");
        requete.setPrenom("Prenom");
        requete.setTelephone("0611223344");
        requete.setAdresse("Rabat");

        Client modifie = controleur.modifierProfil(requete, authSara).getBody();

        assertThat(modifie).isNotNull();
        assertThat(modifie.getNom()).isEqualTo("Nouveau");
        assertThat(modifie.getTelephone()).isEqualTo("0611223344");
        assertThat(modifie.getAdresse()).isEqualTo("Rabat");
        assertThat(modifie.getEmail()).isEqualTo("sara@test.ma");
    }

    // ---------- Espace gestionnaire ----------

    @Test
    void toutesLesDemandesRenvoieLesDossiersDetailles() {
        when(demandeService.listerToutes()).thenReturn(List.of(
                uneDemande(5L, sara, StatutDemande.EN_ETUDE), uneDemande(7L, autre, StatutDemande.REFUSEE)));

        List<DemandeDetailDTO> liste = controleur.toutesLesDemandes();

        assertThat(liste).hasSize(2);
    }

    @Test
    void detailRenvoieLeDossierDemande() {
        when(demandeService.trouver(5L)).thenReturn(uneDemande(5L, sara, StatutDemande.EN_ETUDE));

        assertThat(controleur.detail(5L).id()).isEqualTo(5L);
    }

    @Test
    void validerTransmetLeMotifEtLeCommentaireAuService() {
        Utilisateur gestionnaire = new Utilisateur();
        gestionnaire.setEmail("g@test.ma");
        Authentication auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("g@test.ma");
        when(utilisateurs.findByEmail("g@test.ma")).thenReturn(Optional.of(gestionnaire));
        when(demandeService.valider(5L, gestionnaire, "OK", "note"))
                .thenReturn(uneDemande(5L, sara, StatutDemande.ACCEPTEE));

        DemandeDetailDTO reponse = controleur.valider(5L, new DecisionRequest("OK", "note"), auth);

        assertThat(reponse.statut()).isEqualTo(StatutDemande.ACCEPTEE);
    }

    @Test
    void validerSansCorpsUtiliseDesValeursVides() {
        Utilisateur gestionnaire = new Utilisateur();
        Authentication auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("g@test.ma");
        when(utilisateurs.findByEmail("g@test.ma")).thenReturn(Optional.of(gestionnaire));
        when(demandeService.valider(eq(5L), eq(gestionnaire), eq(null), eq(null)))
                .thenReturn(uneDemande(5L, sara, StatutDemande.ACCEPTEE));

        assertThat(controleur.valider(5L, null, auth).statut()).isEqualTo(StatutDemande.ACCEPTEE);
    }

    @Test
    void rejeterTransmetLeMotifAuService() {
        Utilisateur gestionnaire = new Utilisateur();
        Authentication auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("g@test.ma");
        when(utilisateurs.findByEmail("g@test.ma")).thenReturn(Optional.of(gestionnaire));
        when(demandeService.rejeter(5L, gestionnaire, "Pièces manquantes", null))
                .thenReturn(uneDemande(5L, sara, StatutDemande.REFUSEE));

        DemandeDetailDTO reponse = controleur.rejeter(5L, new DecisionRequest("Pièces manquantes", null), auth);

        assertThat(reponse.statut()).isEqualTo(StatutDemande.REFUSEE);
    }

    @Test
    void commenterEnregistreLaNoteInterne() {
        DemandeCredit demande = uneDemande(5L, sara, StatutDemande.EN_ETUDE);
        demande.setCommentaireInterne("Appeler lundi");
        when(demandeService.commenter(5L, "Appeler lundi")).thenReturn(demande);

        DemandeDetailDTO reponse = controleur.commenter(5L, new CommentaireRequest("Appeler lundi"));

        assertThat(reponse.commentaireInterne()).isEqualTo("Appeler lundi");
    }

    @Test
    void exporterPdfRenvoieLaFicheDuDossier() {
        DemandeCredit demande = uneDemande(5L, sara, StatutDemande.EN_ETUDE);
        when(demandeService.trouver(5L)).thenReturn(demande);
        when(documentService.genererFicheDemande(demande)).thenReturn("%PDF-fiche".getBytes());

        ResponseEntity<byte[]> reponse = controleur.exporterPdf(5L);

        assertThat(reponse.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(reponse.getHeaders().getFirst("Content-Disposition")).contains("dossier-5.pdf");
    }
}
