package com.emsi.creditsim.entities;

import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.enums.StatutDemande;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Valeurs par défaut et accesseurs des entités. */
class EntitesTest {

    @Test
    void uneNouvelleDemandeEstSoumiseEtDateeAMaintenant() {
        DemandeCredit d = new DemandeCredit();

        assertThat(d.getStatut()).isEqualTo(StatutDemande.SOUMISE);
        assertThat(d.getDateSoumission()).isBeforeOrEqualTo(LocalDateTime.now());
        assertThat(d.getCommentaireInterne()).isNull();
        assertThat(d.getGestionnaire()).isNull();
    }

    @Test
    void unUtilisateurPorteSonRoleEtUneDateDeCreation() {
        Utilisateur u = new Utilisateur();
        u.setRole(Role.ADMIN);
        u.setEmail("a@test.ma");

        assertThat(u.getRole()).isEqualTo(Role.ADMIN);
        assertThat(u.getEmail()).isEqualTo("a@test.ma");
        assertThat(u.getDateCreation()).isNotNull();
    }

    @Test
    void unParametreGardeSonNomEtSaValeur() {
        ParametreScoring p = new ParametreScoring("taux_base", "7.0");

        assertThat(p.getNomParametre()).isEqualTo("taux_base");
        assertThat(p.getValeur()).isEqualTo("7.0");
        p.setValeur("8.5");
        assertThat(p.getValeur()).isEqualTo("8.5");
    }

    @Test
    void lesEnumerationsContiennentLesValeursAttendues() {
        assertThat(Role.values()).containsExactlyInAnyOrder(Role.CLIENT, Role.GESTIONNAIRE, Role.ADMIN);
        assertThat(StatutDemande.values())
                .containsExactlyInAnyOrder(StatutDemande.SOUMISE, StatutDemande.EN_ETUDE,
                        StatutDemande.ACCEPTEE, StatutDemande.REFUSEE);
    }
}
