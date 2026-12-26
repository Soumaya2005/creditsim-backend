package com.emsi.creditsim.controllers;

import com.emsi.creditsim.dtos.LoginRequest;
import com.emsi.creditsim.dtos.LoginResponse;
import com.emsi.creditsim.dtos.RegisterRequest;
import com.emsi.creditsim.dtos.UtilisateurDto;
import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.repositories.ClientRepository;
import com.emsi.creditsim.repositories.UtilisateurRepository;
import com.emsi.creditsim.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Inscription et connexion testées sans serveur (dépôts, encodeur et jetons simulés). */
class AuthControllerTest {

    private UtilisateurRepository utilisateurs;
    private ClientRepository clients;
    private PasswordEncoder encodeur;
    private AuthenticationManager gestionnaireAuthentification;
    private JwtService jwt;
    private AuthController controleur;

    @BeforeEach
    void preparer() {
        utilisateurs = mock(UtilisateurRepository.class);
        clients = mock(ClientRepository.class);
        encodeur = mock(PasswordEncoder.class);
        gestionnaireAuthentification = mock(AuthenticationManager.class);
        jwt = mock(JwtService.class);
        when(encodeur.encode("secret123")).thenReturn("HASH");
        when(clients.save(any(Client.class))).thenAnswer(invocation -> invocation.getArgument(0));
        controleur = new AuthController(utilisateurs, clients, encodeur, gestionnaireAuthentification, jwt);
    }

    private static RegisterRequest inscription(String email, String cin) {
        return new RegisterRequest("Alaoui", "Sara", email, "secret123", cin, "0612345678", "Casablanca",
                LocalDate.of(1990, 5, 10));
    }

    private static int codeHttp(Throwable erreur) {
        return ((ResponseStatusException) erreur).getStatusCode().value();
    }

    @Test
    void inscriptionCreeUnClientAvecUnMotDePasseHache() {
        UtilisateurDto cree = controleur.register(inscription("sara@test.ma", "AB123456"));

        assertThat(cree.email()).isEqualTo("sara@test.ma");
        assertThat(cree.role()).isEqualTo(Role.CLIENT);
        ArgumentCaptor<Client> captor = ArgumentCaptor.forClass(Client.class);
        verify(clients).save(captor.capture());
        Client enregistre = captor.getValue();
        assertThat(enregistre.getMotDePasse()).isEqualTo("HASH").isNotEqualTo("secret123");
        assertThat(enregistre.getCin()).isEqualTo("AB123456");
        assertThat(enregistre.getTelephone()).isEqualTo("0612345678");
        assertThat(enregistre.getDateNaissance()).isEqualTo(LocalDate.of(1990, 5, 10));
    }

    @Test
    void inscriptionRefuseUnEmailDejaUtilise() {
        when(utilisateurs.existsByEmail("sara@test.ma")).thenReturn(true);

        assertThatThrownBy(() -> controleur.register(inscription("sara@test.ma", "AB123456")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(409))
                .hasMessageContaining("email");
        verify(clients, never()).save(any(Client.class));
    }

    @Test
    void inscriptionRefuseUnCinDejaEnregistre() {
        when(clients.existsByCin("AB123456")).thenReturn(true);

        assertThatThrownBy(() -> controleur.register(inscription("autre@test.ma", "AB123456")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(409))
                .hasMessageContaining("CIN");
    }

    @Test
    void connexionReussieRenvoieLeJetonEtLUtilisateurSansMotDePasse() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setId(5L);
        utilisateur.setEmail("admin@creditsim.com");
        utilisateur.setRole(Role.ADMIN);
        when(utilisateurs.findByEmail("admin@creditsim.com")).thenReturn(Optional.of(utilisateur));
        when(jwt.generer(utilisateur)).thenReturn("jeton-abc");
        when(jwt.getExpirationSeconds()).thenReturn(3600L);

        LoginResponse reponse = controleur.login(new LoginRequest("admin@creditsim.com", "Admin1234!"));

        assertThat(reponse.token()).isEqualTo("jeton-abc");
        assertThat(reponse.tokenType()).isEqualTo("Bearer");
        assertThat(reponse.expiresIn()).isEqualTo(3600L);
        assertThat(reponse.user().role()).isEqualTo(Role.ADMIN);
    }

    @Test
    void connexionAvecDesIdentifiantsIncorrectsRepond401() {
        when(gestionnaireAuthentification.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("mauvais mot de passe"));

        assertThatThrownBy(() -> controleur.login(new LoginRequest("admin@creditsim.com", "faux")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(401))
                .hasMessageContaining("Identifiants incorrects");
        verify(jwt, never()).generer(any(Utilisateur.class));
    }

    @Test
    void meRenvoieLUtilisateurDuJetonOuUneErreur401() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setEmail("sara@test.ma");
        utilisateur.setRole(Role.CLIENT);
        when(utilisateurs.findByEmail("sara@test.ma")).thenReturn(Optional.of(utilisateur));
        when(utilisateurs.findByEmail("supprime@test.ma")).thenReturn(Optional.empty());
        Authentication connecte = mock(Authentication.class);
        when(connecte.getName()).thenReturn("sara@test.ma");
        Authentication disparu = mock(Authentication.class);
        when(disparu.getName()).thenReturn("supprime@test.ma");

        assertThat(controleur.me(connecte).email()).isEqualTo("sara@test.ma");
        assertThatThrownBy(() -> controleur.me(disparu))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(401));
    }
}
