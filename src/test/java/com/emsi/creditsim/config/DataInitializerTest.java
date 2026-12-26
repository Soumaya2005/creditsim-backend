package com.emsi.creditsim.config;

import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.repositories.UtilisateurRepository;
import com.emsi.creditsim.services.ParametreScoringService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Au démarrage : paramètres par défaut et comptes admin / gestionnaire créés une seule fois. */
class DataInitializerTest {

    private UtilisateurRepository repository;
    private PasswordEncoder encodeur;
    private ParametreScoringService parametres;

    @BeforeEach
    void preparer() {
        repository = mock(UtilisateurRepository.class);
        encodeur = mock(PasswordEncoder.class);
        parametres = mock(ParametreScoringService.class);
        when(encodeur.encode(anyString())).thenAnswer(i -> "HASH:" + i.getArgument(0));
    }

    @Test
    void creeLesDeuxComptesParDefautQuandIlsSontAbsents() throws Exception {
        when(repository.findByEmail(anyString())).thenReturn(Optional.empty());

        CommandLineRunner runner = new DataInitializer().initDatabase(repository, encodeur, parametres);
        runner.run();

        verify(parametres).initialiserParDefaut();
        ArgumentCaptor<Utilisateur> sauves = ArgumentCaptor.forClass(Utilisateur.class);
        verify(repository, times(2)).save(sauves.capture());
        List<Utilisateur> comptes = sauves.getAllValues();
        assertThat(comptes).extracting(Utilisateur::getEmail)
                .containsExactly("admin@creditsim.com", "gestionnaire@creditsim.com");
        assertThat(comptes).extracting(Utilisateur::getRole).containsExactly(Role.ADMIN, Role.GESTIONNAIRE);
        assertThat(comptes.get(0).getMotDePasse()).startsWith("HASH:").doesNotContain("Admin1234!x");
    }

    @Test
    void neRecreePasLesComptesDejaPresents() throws Exception {
        when(repository.findByEmail(anyString())).thenReturn(Optional.of(new Utilisateur()));

        new DataInitializer().initDatabase(repository, encodeur, parametres).run();

        verify(repository, never()).save(any(Utilisateur.class));
        verify(parametres).initialiserParDefaut();
    }
}
