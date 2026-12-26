package com.emsi.creditsim.security;

import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Contenu des jetons JWT émis à la connexion (l'encodeur est simulé : on vérifie ce qu'on lui demande de signer). */
class JwtServiceTest {

    private JwtEncoder encodeur;
    private JwtService service;
    private Utilisateur utilisateur;

    @BeforeEach
    void preparer() {
        encodeur = mock(JwtEncoder.class);
        Jwt jwt = Jwt.withTokenValue("jeton-signe").header("alg", "HS256").claim("sub", "x").build();
        when(encodeur.encode(any(JwtEncoderParameters.class))).thenReturn(jwt);
        service = new JwtService(encodeur, 30);

        utilisateur = new Utilisateur();
        utilisateur.setEmail("gestionnaire@creditsim.com");
        utilisateur.setRole(Role.GESTIONNAIRE);
    }

    private JwtEncoderParameters parametresEnvoyes() {
        ArgumentCaptor<JwtEncoderParameters> captor = ArgumentCaptor.forClass(JwtEncoderParameters.class);
        verify(encodeur).encode(captor.capture());
        return captor.getValue();
    }

    @Test
    void genererRenvoieLeJetonSigneParLEncodeur() {
        assertThat(service.generer(utilisateur)).isEqualTo("jeton-signe");
    }

    @Test
    void leJetonPorteLEmailEnSujetEtLeRoleEnClaim() {
        service.generer(utilisateur);

        JwtClaimsSet claims = parametresEnvoyes().getClaims();
        assertThat(claims.getClaims().get("sub")).isEqualTo("gestionnaire@creditsim.com");
        assertThat(claims.getClaims().get("role")).isEqualTo("GESTIONNAIRE");
        assertThat(String.valueOf(claims.getClaims().get("iss"))).isEqualTo("creditsim");
    }

    @Test
    void leJetonExpireApresLaDureeConfiguree() {
        service.generer(utilisateur);

        JwtClaimsSet claims = parametresEnvoyes().getClaims();
        Instant emission = (Instant) claims.getClaims().get("iat");
        Instant expiration = (Instant) claims.getClaims().get("exp");
        assertThat(Duration.between(emission, expiration)).isEqualTo(Duration.ofMinutes(30));
    }

    @Test
    void leJetonEstSigneAvecHs256() {
        service.generer(utilisateur);

        assertThat(String.valueOf(parametresEnvoyes().getJwsHeader().getHeaders().get("alg"))).isEqualTo("HS256");
    }

    @Test
    void getExpirationSecondesConvertitLesMinutes() {
        assertThat(service.getExpirationSeconds()).isEqualTo(1800L);
        assertThat(new JwtService(encodeur, 60).getExpirationSeconds()).isEqualTo(3600L);
    }
}
