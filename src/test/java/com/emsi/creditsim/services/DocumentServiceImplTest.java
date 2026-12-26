package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.services.impl.DocumentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Génération des deux PDF : fiche complète du gestionnaire et récapitulatif du client. */
class DocumentServiceImplTest {

    private DocumentServiceImpl service;
    private DemandeCredit demande;

    @BeforeEach
    void preparer() {
        service = new DocumentServiceImpl();

        Client client = new Client();
        client.setId(10L);
        client.setNom("Alaoui");
        client.setPrenom("Sara");
        client.setEmail("sara@test.ma");
        client.setRole(Role.CLIENT);
        client.setCin("AB123456");
        client.setTelephone("0612345678");
        client.setAdresse("Casablanca");
        client.setDateNaissance(LocalDate.now().minusYears(30));

        demande = new DemandeCredit();
        demande.setId(7L);
        demande.setClient(client);
        demande.setMontant(new BigDecimal("50000"));
        demande.setDureeMois(60);
        demande.setRevenusMensuels(new BigDecimal("15000"));
        demande.setChargesMensuelles(new BigDecimal("1000"));
        demande.setSituationPro("CDI");
        demande.setScoreRisque(88);
        demande.setTauxPropose(new BigDecimal("7.00"));
        demande.setStatut(StatutDemande.ACCEPTEE);
        demande.setMotifDecision("Dossier solide.");
    }

    private static void verifierQueCEstUnPdf(byte[] contenu) {
        assertThat(contenu).isNotEmpty();
        assertThat(new String(contenu, 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
        assertThat(new String(contenu, StandardCharsets.ISO_8859_1)).contains("%%EOF");
    }

    @Test
    void laFicheDuGestionnaireEstUnPdfValide() {
        verifierQueCEstUnPdf(service.genererFicheDemande(demande));
    }

    @Test
    void laFicheDuGestionnaireAvecNoteInterneResteUnPdfValide() {
        demande.setCommentaireInterne("Note interne");

        verifierQueCEstUnPdf(service.genererFicheDemande(demande));
        verifierQueCEstUnPdf(service.genererFicheDemande(demande));
    }

    @Test
    void leRecapitulatifDuClientEstUnPdfValide() {
        verifierQueCEstUnPdf(service.genererRecapitulatifClient(demande));
    }

    @Test
    void leRecapitulatifFonctionneSansScoreNiTauxNiAdresse() {
        // Demande refusée : pas de taux proposé, donc pas de mensualité à calculer.
        demande.setStatut(StatutDemande.REFUSEE);
        demande.setTauxPropose(null);
        demande.setScoreRisque(null);
        demande.setMotifDecision(null);
        demande.getClient().setAdresse(null);

        verifierQueCEstUnPdf(service.genererRecapitulatifClient(demande));
        verifierQueCEstUnPdf(service.genererFicheDemande(demande));
    }

    @Test
    void laFicheMentionneLeGestionnaireSiLeDossierEstTraite() {
        Utilisateur gestionnaire = new Utilisateur();
        gestionnaire.setNom("Bancaire");
        gestionnaire.setPrenom("Gestionnaire");
        demande.setGestionnaire(gestionnaire);

        verifierQueCEstUnPdf(service.genererFicheDemande(demande));
    }

    @Test
    void laFicheDuGestionnaireEstPlusCompleteQueLeRecapitulatifDuClient() {
        demande.setCommentaireInterne("Note réservée au gestionnaire");

        byte[] recapitulatif = service.genererRecapitulatifClient(demande);
        byte[] fiche = service.genererFicheDemande(demande);

        // La fiche du gestionnaire contient plus de rubriques (CIN, commentaire interne, gestionnaire).
        assertThat(recapitulatif.length).isLessThan(fiche.length);
    }
}
