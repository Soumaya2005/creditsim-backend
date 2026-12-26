package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.ParametreScoring;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.ParametreScoringRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lecture, validation et modification des paramètres de scoring, avec un dépôt simulé. */
class ParametreScoringServiceTest {

    private ParametreScoringRepository repository;
    private ParametreScoringService service;

    @BeforeEach
    void preparer() {
        repository = mock(ParametreScoringRepository.class);
        when(repository.save(any(ParametreScoring.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new ParametreScoringService(repository);
    }

    private void existe(String nom, String valeur) {
        when(repository.findByNomParametre(nom)).thenReturn(Optional.of(new ParametreScoring(nom, valeur)));
    }

    private static int codeHttp(Throwable erreur) {
        return ((ResponseStatusException) erreur).getStatusCode().value();
    }

    // ---------- Lecture ----------

    @Test
    void getDoubleLitLaValeurAvecUneVirguleOuUnPoint() {
        existe(ParametreScoringService.TAUX_BASE, "7,5");
        existe(ParametreScoringService.AGE_MIN, "21");

        assertThat(service.getDouble(ParametreScoringService.TAUX_BASE, 1.0)).isEqualTo(7.5);
        assertThat(service.getDouble(ParametreScoringService.AGE_MIN, 1.0)).isEqualTo(21.0);
    }

    @Test
    void getDoubleRenvoieLaValeurParDefautSiLeParametreEstAbsentOuIllisible() {
        when(repository.findByNomParametre("absent")).thenReturn(Optional.empty());
        existe("abime", "pas un nombre");

        assertThat(service.getDouble("absent", 40.0)).isEqualTo(40.0);
        assertThat(service.getDouble("abime", 12.0)).isEqualTo(12.0);
    }

    @Test
    void listerTrieLesParametresParNom() {
        when(repository.findAll()).thenReturn(List.of(
                new ParametreScoring("taux_base", "7"),
                new ParametreScoring("age_max", "65"),
                new ParametreScoring("ia_activee", "1")));

        assertThat(service.lister()).extracting(ParametreScoring::getNomParametre)
                .containsExactly("age_max", "ia_activee", "taux_base");
    }

    // ---------- Modification ----------

    @Test
    void modifierUnParametreInconnuLeveUneErreur404() {
        when(repository.findByNomParametre("inconnu")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.modifier("inconnu", "5"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("inconnu");
    }

    @Test
    void modifierNormaliseLaVirguleEtLesEspaces() {
        existe(ParametreScoringService.TAUX_BASE, "7.0");

        ParametreScoring resultat = service.modifier(ParametreScoringService.TAUX_BASE, " 7,5 ");

        assertThat(resultat.getValeur()).isEqualTo("7.5");
        verify(repository).save(resultat);
    }

    @Test
    void modifierRefuseUneValeurNonNumerique() {
        existe(ParametreScoringService.TAUX_BASE, "7.0");

        assertThatThrownBy(() -> service.modifier(ParametreScoringService.TAUX_BASE, "abc"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(400))
                .hasMessageContaining("nombre");
        verify(repository, never()).save(any(ParametreScoring.class));
    }

    @Test
    void modifierRefuseUneValeurNegative() {
        existe(ParametreScoringService.AGE_MIN, "21");

        assertThatThrownBy(() -> service.modifier(ParametreScoringService.AGE_MIN, "-3"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(400));
    }

    @Test
    void leSeuilDEndettementDoitEtreComprisEntre0Et100() {
        existe(ParametreScoringService.SEUIL_ENDETTEMENT_MAX, "40");

        assertThatThrownBy(() -> service.modifier(ParametreScoringService.SEUIL_ENDETTEMENT_MAX, "0"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(400));
        assertThatThrownBy(() -> service.modifier(ParametreScoringService.SEUIL_ENDETTEMENT_MAX, "101"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(400));

        assertThat(service.modifier(ParametreScoringService.SEUIL_ENDETTEMENT_MAX, "100").getValeur()).isEqualTo("100");
        assertThat(service.modifier(ParametreScoringService.SEUIL_ENDETTEMENT_MAX, "35").getValeur()).isEqualTo("35");
    }

    @Test
    void iaActiveeVautSeulement0Ou1() {
        existe(ParametreScoringService.IA_ACTIVEE, "1");

        assertThatThrownBy(() -> service.modifier(ParametreScoringService.IA_ACTIVEE, "2"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(erreur -> assertThat(codeHttp(erreur)).isEqualTo(400));

        assertThat(service.modifier(ParametreScoringService.IA_ACTIVEE, "0").getValeur()).isEqualTo("0");
        assertThat(service.modifier(ParametreScoringService.IA_ACTIVEE, "1").getValeur()).isEqualTo("1");
    }

    // ---------- Initialisation ----------

    @Test
    void initialiserParDefautCreeSeulementLesParametresManquants() {
        when(repository.findByNomParametre(anyString())).thenReturn(Optional.empty());
        existe(ParametreScoringService.AGE_MIN, "18");

        service.initialiserParDefaut();

        // 5 paramètres par défaut, dont un existe déjà : 4 créations et l'ancienne valeur est conservée.
        verify(repository, times(4)).save(any(ParametreScoring.class));
        assertThat(service.getDouble(ParametreScoringService.AGE_MIN, 0)).isEqualTo(18.0);
    }
}
