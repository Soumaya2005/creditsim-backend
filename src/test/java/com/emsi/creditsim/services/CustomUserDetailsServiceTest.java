package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.repositories.UtilisateurRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomUserDetailsServiceTest {

    @Test
    void chargeUnUtilisateurAvecSonRoleEtSonMotDePasseHache() {
        UtilisateurRepository repository = mock(UtilisateurRepository.class);
        Utilisateur u = new Utilisateur();
        u.setEmail("g@test.ma");
        u.setMotDePasse("HASH");
        u.setRole(Role.GESTIONNAIRE);
        when(repository.findByEmail("g@test.ma")).thenReturn(Optional.of(u));

        UserDetails details = new CustomUserDetailsService(repository).loadUserByUsername("g@test.ma");

        assertThat(details.getUsername()).isEqualTo("g@test.ma");
        assertThat(details.getPassword()).isEqualTo("HASH");
        assertThat(details.getAuthorities()).extracting("authority").containsExactly("ROLE_GESTIONNAIRE");
    }

    @Test
    void unEmailInconnuLeveUneException() {
        UtilisateurRepository repository = mock(UtilisateurRepository.class);
        when(repository.findByEmail("inconnu@test.ma")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new CustomUserDetailsService(repository).loadUserByUsername("inconnu@test.ma"))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessageContaining("inconnu@test.ma");
    }
}
