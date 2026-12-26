package com.emsi.creditsim.dtos;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.enums.StatutDemande;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** Conversion des entités en objets renvoyés par l'API : aucune fuite du mot de passe haché. */
class ClientDtoTest {

    private Client client;

    @BeforeEach
    void preparer() {
        client = new Client();
        client.setId(10L);
        client.setNom("Alaoui");
        client.setPrenom("Sara");
        client.setEmail("sara@test.ma");
        client.setMotDePasse("$2a$10$hashSecret");
        client.setRole(Role.CLIENT);
        client.setCin("AB123456");
        client.setTelephone("0612345678");
        client.setAdresse("Casablanca");
        client.setDateNaissance(LocalDate.now().minusYears(40));
    }

    @Test
    void clientDtoReprendToutesLesInformationsDuClient() {
        ClientDto dto = ClientDto.from(client);

        assertThat(dto.id()).isEqualTo(10L);
        assertThat(dto.nom()).isEqualTo("Alaoui");
        assertThat(dto.prenom()).isEqualTo("Sara");
        assertThat(dto.email()).isEqualTo("sara@test.ma");
        assertThat(dto.role()).isEqualTo(Role.CLIENT);
        assertThat(dto.cin()).isEqualTo("AB123456");
        assertThat(dto.telephone()).isEqualTo("0612345678");
        assertThat(dto.adresse()).isEqualTo("Casablanca");
        assertThat(dto.age()).isEqualTo(40);
        assertThat(dto.dateCreation()).isNotNull();
    }

    @Test
    void clientDtoEtUtilisateurDtoNExposentPasLeMotDePasse() {
        assertThat(Arrays.stream(ClientDto.class.getRecordComponents()).map(RecordComponent::getName))
                .doesNotContain("motDePasse", "password");
        assertThat(Arrays.stream(UtilisateurDto.class.getRecordComponents()).map(RecordComponent::getName))
                .doesNotContain("motDePasse", "password");
        assertThat(ClientDto.from(client).toString()).doesNotContain("hashSecret");
        assertThat(UtilisateurDto.from(client).toString()).doesNotContain("hashSecret");
    }

    @Test
    void utilisateurDtoReprendLIdentiteEtLeRole() {
        Utilisateur gestionnaire = new Utilisateur();
        gestionnaire.setId(2L);
        gestionnaire.setNom("Bancaire");
        gestionnaire.setPrenom("Gestionnaire");
        gestionnaire.setEmail("gestionnaire@creditsim.com");
        gestionnaire.setRole(Role.GESTIONNAIRE);

        UtilisateurDto dto = UtilisateurDto.from(gestionnaire);

        assertThat(dto.id()).isEqualTo(2L);
        assertThat(dto.nom()).isEqualTo("Bancaire");
        assertThat(dto.email()).isEqualTo("gestionnaire@creditsim.com");
        assertThat(dto.role()).isEqualTo(Role.GESTIONNAIRE);
    }

    @Test
    void detailDeDemandeSansTauxNiGestionnaireLaisseCesChampsVides() {
        DemandeCredit demande = new DemandeCredit();
        demande.setId(1L);
        demande.setClient(client);
        demande.setMontant(new BigDecimal("50000"));
        demande.setDureeMois(60);
        demande.setRevenusMensuels(new BigDecimal("15000"));
        demande.setChargesMensuelles(BigDecimal.ZERO);
        demande.setSituationPro("CDI");
        demande.setScoreRisque(30);
        demande.setStatut(StatutDemande.EN_ETUDE);

        DemandeDetailDTO detail = DemandeDetailDTO.from(demande);

        assertThat(detail.mensualite()).isNull();
        assertThat(detail.gestionnaireNom()).isNull();
        assertThat(detail.couleur()).isEqualTo("ROUGE");
        assertThat(detail.clientNom()).isEqualTo("Alaoui");
        assertThat(detail.clientCin()).isEqualTo("AB123456");
        assertThat(detail.clientAge()).isEqualTo(40);
    }

    @Test
    void detailDeDemandeAvecTauxEtGestionnaireCalculeLaMensualite() {
        Utilisateur gestionnaire = new Utilisateur();
        gestionnaire.setPrenom("Anas");
        gestionnaire.setNom("Idrissi");
        DemandeCredit demande = new DemandeCredit();
        demande.setId(2L);
        demande.setClient(client);
        demande.setGestionnaire(gestionnaire);
        demande.setMontant(new BigDecimal("50000"));
        demande.setDureeMois(60);
        demande.setRevenusMensuels(new BigDecimal("15000"));
        demande.setChargesMensuelles(BigDecimal.ZERO);
        demande.setSituationPro("CDI");
        demande.setScoreRisque(90);
        demande.setTauxPropose(new BigDecimal("7.00"));

        DemandeDetailDTO detail = DemandeDetailDTO.from(demande);

        // 50 000 DH sur 60 mois à 7 % : 990,06 DH par mois
        assertThat(detail.mensualite()).isEqualByComparingTo("990.06");
        assertThat(detail.gestionnaireNom()).isEqualTo("Anas Idrissi");
        assertThat(detail.couleur()).isEqualTo("VERT");
    }
}
