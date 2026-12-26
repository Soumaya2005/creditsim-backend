package com.emsi.creditsim.entities;

import com.emsi.creditsim.enums.StatutDemande;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Valeurs calculées et valeurs par défaut des entités. */
class ClientTest {

    @Test
    void lAgeEstCalculeADePartirDeLaDateDeNaissance() {
        Client client = new Client();

        client.setDateNaissance(LocalDate.now().minusYears(30));
        assertThat(client.getAge()).isEqualTo(30);

        // La veille de l'anniversaire, le client a encore un an de moins.
        client.setDateNaissance(LocalDate.now().minusYears(30).plusDays(1));
        assertThat(client.getAge()).isEqualTo(29);

        client.setDateNaissance(LocalDate.now().minusYears(21));
        assertThat(client.getAge()).isEqualTo(21);
    }

    @Test
    void uneNouvelleDemandeEstSoumiseAvecUneDateDeDepot() {
        DemandeCredit demande = new DemandeCredit();

        assertThat(demande.getStatut()).isEqualTo(StatutDemande.SOUMISE);
        assertThat(demande.getDateSoumission()).isBeforeOrEqualTo(LocalDateTime.now());
        assertThat(demande.getCommentaireInterne()).isNull();
        assertThat(demande.getGestionnaire()).isNull();
    }

    @Test
    void unNouvelUtilisateurALaDateDeCreationDuJour() {
        Utilisateur utilisateur = new Utilisateur();

        assertThat(utilisateur.getDateCreation().toLocalDate()).isEqualTo(LocalDate.now());
    }

    @Test
    void unParametreDeScoringGardeSonNomEtSaValeur() {
        ParametreScoring parametre = new ParametreScoring("taux_base", "7.0");

        assertThat(parametre.getNomParametre()).isEqualTo("taux_base");
        assertThat(parametre.getValeur()).isEqualTo("7.0");
    }
}
