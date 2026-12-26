package com.emsi.creditsim.controllers;

import com.emsi.creditsim.dtos.AdminDemandeRequest;
import com.emsi.creditsim.dtos.ClientDto;
import com.emsi.creditsim.dtos.DemandeRequestDTO;
import com.emsi.creditsim.dtos.NouveauClientRequest;
import com.emsi.creditsim.dtos.ProfilRequest;
import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.ClientRepository;
import com.emsi.creditsim.repositories.DemandeCreditRepository;
import com.emsi.creditsim.repositories.UtilisateurRepository;
import com.emsi.creditsim.services.DemandeService;
import com.emsi.creditsim.services.ParametreScoringService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Règles de gestion de l'administrateur testées sans serveur : tous les dépôts sont simulés. */
class AdminControllerTest {

    private UtilisateurRepository utilisateurs;
    private DemandeCreditRepository demandes;
    private DemandeService demandeService;
    private PasswordEncoder encodeur;
    private ClientRepository clients;
    private AdminController controleur;

    @BeforeEach
    void preparer() {
        utilisateurs = mock(UtilisateurRepository.class);
        demandes = mock(DemandeCreditRepository.class);
        demandeService = mock(DemandeService.class);
        encodeur = mock(PasswordEncoder.class);
        clients = mock(ClientRepository.class);
        when(encodeur.encode(anyString())).thenAnswer(invocation -> "HASH-" + invocation.getArgument(0));
        when(clients.save(any(Client.class))).thenAnswer(invocation -> invocation.getArgument(0));
        controleur = new AdminController(utilisateurs, demandes, demandeService,
                mock(ParametreScoringService.class), encodeur, clients);
    }

    private static NouveauClientRequest nouveauClient(String email, String cin, String motDePasse) {
        return new NouveauClientRequest("Benani", "Salma", email, motDePasse, cin, "0600000000", "Rabat",
                LocalDate.of(1992, 3, 4));
    }

    private static DemandeRequestDTO demande() {
        return new DemandeRequestDTO(new BigDecimal("50000"), 60, new BigDecimal("15000"), BigDecimal.ZERO, "CDI");
    }

    private static int codeHttp(Throwable erreur) {
        return ((ResponseStatusException) erreur).getStatusCode().value();
    }

    // ---------- Création d'un client ----------

    @Test
    void creerClientEnregistreToutesLesInformationsSansExposerLeMotDePasse() {
        ClientDto cree = controleur.creerClient(nouveauClient("salma@test.ma", "AD100001", "secret123"));

        assertThat(cree.nom()).isEqualTo("Benani");
        assertThat(cree.email()).isEqualTo("salma@test.ma");
        assertThat(cree.cin()).isEqualTo("AD100001");
        assertThat(cree.role()).isEqualTo(Role.CLIENT);
        assertThat(cree.age()).isEqualTo(Period.between(LocalDate.of(1992, 3, 4), LocalDate.now()).getYears());

        ArgumentCaptor<Client> captor = ArgumentCaptor.forClass(Client.class);
        verify(clients).save(captor.capture());
        assertThat(captor.getValue().getMotDePasse()).isEqualTo("HASH-secret123");
    }

    @Test
    void sansMotDePasseChaqueNouveauClientRecoitUnSecretAleatoireDifferent() {
        controleur.creerClient(nouveauClient("a@test.ma", "AD200001", null));
        controleur.creerClient(nouveauClient("b@test.ma", "AD200002", "  "));

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(encodeur, times(2)).encode(captor.capture());
        List<String> secrets = captor.getAllValues();
        assertThat(secrets.get(0)).hasSizeGreaterThan(20).isNotEqualTo(secrets.get(1));
        assertThat(secrets.get(1)).hasSizeGreaterThan(20);
    }

    @Test
    void creerClientRefuseUnEmailDejaUtilise() {
        when(utilisateurs.existsByEmail("pris@test.ma")).thenReturn(true);

        assertThatThrownBy(() -> controleur.creerClient(nouveauClient("pris@test.ma", "AD300001", "secret123")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(409))
                .hasMessageContaining("email");
        verify(clients, never()).save(any(Client.class));
    }

    @Test
    void creerClientRefuseUnCinDejaEnregistre() {
        when(clients.existsByCin("AD400001")).thenReturn(true);

        assertThatThrownBy(() -> controleur.creerClient(nouveauClient("neuf@test.ma", "AD400001", "secret123")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(409))
                .hasMessageContaining("CIN");
    }

    // ---------- Création d'une demande par l'administrateur ----------

    @Test
    void creerUneDemandeExigeUnClientExistantOuUnNouveauClient() {
        assertThatThrownBy(() -> controleur.creerDemandeAdmin(new AdminDemandeRequest(null, null, demande())))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(400))
                .hasMessageContaining("Choisissez un client");
        verify(demandeService, never()).soumettre(any(Client.class), any(DemandeRequestDTO.class));
    }

    @Test
    void creerUneDemandePourUnClientInconnuLeveUneErreur404() {
        when(clients.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> controleur.creerDemandeAdmin(new AdminDemandeRequest(5L, null, demande())))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Client introuvable");
    }

    // ---------- Modification et suppression d'un client ----------

    @Test
    void modifierClientMetAJourLesChampsAutorises() {
        Client client = new Client();
        client.setId(3L);
        client.setNom("Ancien");
        client.setEmail("garde@test.ma");
        client.setCin("GARDE001");
        client.setDateNaissance(LocalDate.of(1990, 1, 1));
        when(clients.findById(3L)).thenReturn(Optional.of(client));
        ProfilRequest modification = new ProfilRequest();
        modification.setNom("Nouveau");
        modification.setPrenom("Prénom");
        modification.setTelephone("0699999999");
        modification.setAdresse("Fès");

        ClientDto resultat = controleur.modifierClient(3L, modification);

        assertThat(resultat.nom()).isEqualTo("Nouveau");
        assertThat(resultat.prenom()).isEqualTo("Prénom");
        assertThat(resultat.telephone()).isEqualTo("0699999999");
        assertThat(resultat.adresse()).isEqualTo("Fès");
        // L'e-mail et le CIN ne sont pas modifiables par cette route.
        assertThat(resultat.email()).isEqualTo("garde@test.ma");
        assertThat(resultat.cin()).isEqualTo("GARDE001");
    }

    @Test
    void modifierOuSupprimerUnClientInconnuLeveUneErreur404() {
        when(clients.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> controleur.modifierClient(99L, new ProfilRequest()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> controleur.supprimerClient(99L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(clients, never()).delete(any(Client.class));
    }

    @Test
    void supprimerUnClientSupprimeDAbordSesDemandes() {
        Client client = new Client();
        client.setId(3L);
        List<DemandeCredit> sesDemandes = List.of(new DemandeCredit(), new DemandeCredit());
        when(clients.findById(3L)).thenReturn(Optional.of(client));
        when(demandes.findByClientIdOrderByDateSoumissionDesc(3L)).thenReturn(sesDemandes);

        var reponse = controleur.supprimerClient(3L);

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        InOrder ordre = inOrder(demandes, clients);
        ordre.verify(demandes).deleteAll(sesDemandes);
        ordre.verify(clients).delete(client);
    }

    // ---------- Suppression d'un compte utilisateur ----------

    private Authentication connecteComme(String email) {
        Authentication authentification = mock(Authentication.class);
        when(authentification.getName()).thenReturn(email);
        return authentification;
    }

    private Utilisateur compte(Long id, String email) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setId(id);
        utilisateur.setEmail(email);
        when(utilisateurs.findById(id)).thenReturn(Optional.of(utilisateur));
        return utilisateur;
    }

    @Test
    void ladministrateurNePeutPasSupprimerSonPropreCompte() {
        compte(1L, "admin@creditsim.com");

        assertThatThrownBy(() -> controleur.supprimer(1L, connecteComme("admin@creditsim.com")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(400))
                .hasMessageContaining("propre compte");
        verify(utilisateurs, never()).delete(any(Utilisateur.class));
    }

    @Test
    void unCompteLieADesDemandesNePeutPasEtreSupprime() {
        compte(2L, "gestionnaire@creditsim.com");
        when(demandes.existsByGestionnaireId(2L)).thenReturn(true);

        assertThatThrownBy(() -> controleur.supprimer(2L, connecteComme("admin@creditsim.com")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(409));
        verify(utilisateurs, never()).delete(any(Utilisateur.class));
    }

    @Test
    void unCompteLibreEstSupprimeEtUnCompteInconnuRepond404() {
        Utilisateur libre = compte(4L, "libre@creditsim.com");
        when(utilisateurs.findById(77L)).thenReturn(Optional.empty());

        controleur.supprimer(4L, connecteComme("admin@creditsim.com"));

        verify(utilisateurs).delete(libre);
        assertThatThrownBy(() -> controleur.supprimer(77L, connecteComme("admin@creditsim.com")))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
