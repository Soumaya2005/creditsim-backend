package com.emsi.creditsim;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests d'intégration et de parcours : plusieurs rôles et plusieurs routes de l'API enchaînés sur la vraie
 * application (sécurité, contrôleurs, services et base H2 en mémoire).
 */
@SpringBootTest
@AutoConfigureMockMvc
class ParcoursIntegrationTests {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;
    private static final String DEMANDE =
            "{\"montant\":50000,\"dureeMois\":60,\"revenusMensuels\":15000,\"chargesMensuelles\":0,\"situationPro\":\"CDI\"}";

    @Autowired
    private MockMvc mvc;

    // ---------- Outils ----------

    private String connexion(String email, String motDePasse) throws Exception {
        String corps = mvc.perform(post("/api/auth/login").contentType(JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + motDePasse + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(corps);
        assertThat(m.find()).isTrue();
        return "Bearer " + m.group(1);
    }

    private String admin() throws Exception {
        return connexion("admin@creditsim.com", "Admin1234!");
    }

    private String gestionnaire() throws Exception {
        return connexion("gestionnaire@creditsim.com", "Gestion1234!");
    }

    /** Inscrit un client puis renvoie son jeton. */
    private String clientConnecte(String email, String cin) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(JSON).content(
                        "{\"nom\":\"Alaoui\",\"prenom\":\"Sara\",\"email\":\"" + email + "\",\"motDePasse\":\"secret123\","
                                + "\"cin\":\"" + cin + "\",\"telephone\":\"0612345678\",\"adresse\":\"Casablanca\","
                                + "\"dateNaissance\":\"1990-05-10\"}"))
                .andExpect(status().isCreated());
        return connexion(email, "secret123");
    }

    private static long id(String json) {
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(json);
        assertThat(m.find()).isTrue();
        return Long.parseLong(m.group(1));
    }

    private long deposer(String jetonClient) throws Exception {
        String corps = mvc.perform(post("/api/client/demandes").header("Authorization", jetonClient)
                        .contentType(JSON).content(DEMANDE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("EN_ETUDE"))
                .andReturn().getResponse().getContentAsString();
        return id(corps);
    }

    // ---------- Sécurité : chaque rôle reste dans son espace ----------

    @Test
    void chaqueRoleNAccedeQuAAsonPropreEspace() throws Exception {
        String client = clientConnecte("pi.roles@creditsim.com", "PI100001");
        String gestionnaire = gestionnaire();
        String admin = admin();

        // Le gestionnaire et l'administrateur n'ont pas d'espace client.
        mvc.perform(get("/api/client/demandes").header("Authorization", gestionnaire)).andExpect(status().isForbidden());
        mvc.perform(get("/api/client/demandes").header("Authorization", admin)).andExpect(status().isForbidden());

        // L'administrateur n'a pas non plus accès à l'espace gestionnaire, et inversement.
        mvc.perform(get("/api/gestionnaire/demandes").header("Authorization", admin)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/clients").header("Authorization", gestionnaire)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/demandes").header("Authorization", gestionnaire)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/parametres").header("Authorization", gestionnaire)).andExpect(status().isForbidden());

        // Un client ne peut ni lister les clients ni créer une demande pour un autre.
        mvc.perform(get("/api/admin/clients").header("Authorization", client)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/demandes").header("Authorization", client).contentType(JSON)
                        .content("{\"clientId\":1,\"demande\":" + DEMANDE + "}"))
                .andExpect(status().isForbidden());

        // L'assistant est réservé aux clients.
        mvc.perform(post("/api/assistant/ask").header("Authorization", admin).contentType(JSON)
                        .content("{\"question\":\"Bonjour\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void lesRoutesAdminEtGestionnaireRefusentLesVisiteursSansJeton() throws Exception {
        mvc.perform(get("/api/admin/clients")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/demandes").contentType(JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/demandes/1/pdf")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/gestionnaire/demandes/1/valider")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/admin/parametres/taux_base").contentType(JSON).content("{\"valeur\":\"5\"}"))
                .andExpect(status().isUnauthorized());
    }

    // ---------- Espace client ----------

    @Test
    void leClientModifieSonProfilPuisSupprimeUneDemandeEnEtude() throws Exception {
        String client = clientConnecte("pi.profil@creditsim.com", "PI200001");
        String autre = clientConnecte("pi.autre@creditsim.com", "PI200002");
        long demande = deposer(client);

        mvc.perform(put("/api/client/profil").header("Authorization", client).contentType(JSON)
                        .content("{\"nom\":\"Nouveau\",\"prenom\":\"Prenom\",\"telephone\":\"0677777777\",\"adresse\":\"Fes\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Nouveau"))
                .andExpect(jsonPath("$.telephone").value("0677777777"))
                .andExpect(jsonPath("$.adresse").value("Fes"));

        // Un autre client ne peut pas supprimer cette demande.
        mvc.perform(delete("/api/client/demandes/" + demande).header("Authorization", autre))
                .andExpect(status().isForbidden());
        // Son propriétaire le peut, tant qu'elle est en étude.
        mvc.perform(delete("/api/client/demandes/" + demande).header("Authorization", client))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/client/demandes/" + demande).header("Authorization", client))
                .andExpect(status().isNotFound());
    }

    @Test
    void uneDemandeInexistanteRepond404PourLeClientEtLeGestionnaire() throws Exception {
        String client = clientConnecte("pi.introuvable@creditsim.com", "PI300001");
        String gestionnaire = gestionnaire();

        mvc.perform(get("/api/client/demandes/999999").header("Authorization", client)).andExpect(status().isNotFound());
        mvc.perform(get("/api/client/demandes/999999/pdf").header("Authorization", client)).andExpect(status().isNotFound());
        mvc.perform(get("/api/gestionnaire/demandes/999999").header("Authorization", gestionnaire))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/gestionnaire/demandes/999999/pdf").header("Authorization", gestionnaire))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/gestionnaire/demandes/999999/valider").header("Authorization", gestionnaire))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/gestionnaire/demandes/999999/rejeter").header("Authorization", gestionnaire)
                        .contentType(JSON).content("{\"motif\":\"Pieces manquantes\",\"commentaireInterne\":\"x\"}"))
                .andExpect(status().isNotFound());
    }

    // ---------- Parcours complet : du dépôt à la décision ----------

    @Test
    void unGestionnaireCreeParLAdminTraiteUneDemandeEtLeClientTelechargeLeResultat() throws Exception {
        String admin = admin();
        mvc.perform(post("/api/admin/utilisateurs").header("Authorization", admin).contentType(JSON)
                        .content("{\"nom\":\"Idrissi\",\"prenom\":\"Anas\",\"email\":\"pi.anas@creditsim.com\","
                                + "\"motDePasse\":\"gestion123\",\"role\":\"GESTIONNAIRE\"}"))
                .andExpect(status().isCreated());
        String anas = connexion("pi.anas@creditsim.com", "gestion123");

        String client = clientConnecte("pi.parcours@creditsim.com", "PI400001");
        long demande = deposer(client);

        // Le dossier apparaît chez le gestionnaire et chez l'administrateur.
        mvc.perform(get("/api/gestionnaire/demandes").header("Authorization", anas))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + demande + ")]").exists());
        mvc.perform(get("/api/admin/demandes").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id==" + demande + ")]").exists());

        // Le gestionnaire valide avec un motif et une note interne.
        mvc.perform(post("/api/gestionnaire/demandes/" + demande + "/valider").header("Authorization", anas)
                        .contentType(JSON)
                        .content("{\"motif\":\"Dossier complet\",\"commentaireInterne\":\"Note-secrete-42\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ACCEPTEE"))
                .andExpect(jsonPath("$.gestionnaireNom").value("Anas Idrissi"))
                .andExpect(jsonPath("$.commentaireInterne").value("Note-secrete-42"));

        // Le client voit la décision et le motif, mais jamais la note interne.
        mvc.perform(get("/api/client/demandes/" + demande).header("Authorization", client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ACCEPTEE"))
                .andExpect(jsonPath("$.motifDecision").value("Dossier complet"))
                .andExpect(content().string(not(containsString("Note-secrete-42"))));

        // Une demande décidée ne peut plus être supprimée par le client.
        mvc.perform(delete("/api/client/demandes/" + demande).header("Authorization", client))
                .andExpect(status().isBadRequest());

        // Le client télécharge son récapitulatif PDF.
        byte[] pdf = mvc.perform(get("/api/client/demandes/" + demande + "/pdf").header("Authorization", client))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
    }

    // ---------- Administration des clients et des demandes ----------

    @Test
    void lAdminCreeModifieEtSupprimeUnClientEtGereSesDemandes() throws Exception {
        String admin = admin();

        // Création d'un client avec mot de passe : il peut ensuite se connecter.
        String corps = mvc.perform(post("/api/admin/clients").header("Authorization", admin).contentType(JSON)
                        .content("{\"nom\":\"Benani\",\"prenom\":\"Salma\",\"email\":\"pi.guichet@creditsim.com\","
                                + "\"motDePasse\":\"guichet123\",\"cin\":\"PI500001\",\"telephone\":\"0600000000\","
                                + "\"adresse\":\"Rabat\",\"dateNaissance\":\"1992-03-04\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cin").value("PI500001"))
                .andExpect(jsonPath("$.role").value("CLIENT"))
                .andExpect(content().string(not(containsString("motDePasse"))))
                .andReturn().getResponse().getContentAsString();
        long clientId = id(corps);
        connexion("pi.guichet@creditsim.com", "guichet123");

        // Modification
        mvc.perform(put("/api/admin/clients/" + clientId).header("Authorization", admin).contentType(JSON)
                        .content("{\"nom\":\"Modifie\",\"prenom\":\"Client\",\"telephone\":\"0655555555\",\"adresse\":\"Tanger\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Modifie"))
                .andExpect(jsonPath("$.telephone").value("0655555555"))
                .andExpect(jsonPath("$.adresse").value("Tanger"));

        // Création, modification puis suppression d'une demande pour ce client
        String demandeCreee = mvc.perform(post("/api/admin/demandes").header("Authorization", admin).contentType(JSON)
                        .content("{\"clientId\":" + clientId + ",\"demande\":" + DEMANDE + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientNom").value("Modifie"))
                .andReturn().getResponse().getContentAsString();
        long demandeId = id(demandeCreee);

        mvc.perform(put("/api/admin/demandes/" + demandeId).header("Authorization", admin).contentType(JSON)
                        .content("{\"montant\":80000,\"dureeMois\":48,\"revenusMensuels\":15000,"
                                + "\"chargesMensuelles\":0,\"situationPro\":\"CDI\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("80000")));
        mvc.perform(delete("/api/admin/demandes/" + demandeId).header("Authorization", admin))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/admin/demandes").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id==" + demandeId + ")]").doesNotExist());

        // Clients inconnus
        mvc.perform(put("/api/admin/clients/999999").header("Authorization", admin).contentType(JSON)
                        .content("{\"nom\":\"X\",\"prenom\":\"Y\",\"telephone\":\"06\",\"adresse\":\"Z\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/admin/clients/999999").header("Authorization", admin))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/admin/demandes").header("Authorization", admin).contentType(JSON)
                        .content("{\"clientId\":999999,\"demande\":" + DEMANDE + "}"))
                .andExpect(status().isNotFound());

        // Suppression du client, puis il n'apparaît plus dans la liste et ne peut plus se connecter
        mvc.perform(delete("/api/admin/clients/" + clientId).header("Authorization", admin))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/admin/clients").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id==" + clientId + ")]").doesNotExist());
        mvc.perform(post("/api/auth/login").contentType(JSON)
                        .content("{\"email\":\"pi.guichet@creditsim.com\",\"password\":\"guichet123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void lAdminNePeutPasCreerUnClientOuUneDemandeAvecDesDonneesInvalides() throws Exception {
        String admin = admin();

        // E-mail invalide, champs vides, date de naissance dans le futur
        mvc.perform(post("/api/admin/clients").header("Authorization", admin).contentType(JSON)
                        .content("{\"nom\":\"\",\"prenom\":\"X\",\"email\":\"pas-un-email\",\"cin\":\"\","
                                + "\"telephone\":\"\",\"dateNaissance\":\"2999-01-01\"}"))
                .andExpect(status().isBadRequest());
        // Mot de passe trop court
        mvc.perform(post("/api/admin/clients").header("Authorization", admin).contentType(JSON)
                        .content("{\"nom\":\"A\",\"prenom\":\"B\",\"email\":\"pi.court@creditsim.com\",\"motDePasse\":\"123\","
                                + "\"cin\":\"PI600001\",\"telephone\":\"0600000000\",\"dateNaissance\":\"1992-03-04\"}"))
                .andExpect(status().isBadRequest());
        // Demande sans client ni nouveau client
        mvc.perform(post("/api/admin/demandes").header("Authorization", admin).contentType(JSON)
                        .content("{\"demande\":" + DEMANDE + "}"))
                .andExpect(status().isBadRequest());
        // Demande sans les informations du prêt
        mvc.perform(post("/api/admin/demandes").header("Authorization", admin).contentType(JSON)
                        .content("{\"clientId\":1}"))
                .andExpect(status().isBadRequest());
        // Montant négatif
        mvc.perform(post("/api/admin/demandes").header("Authorization", admin).contentType(JSON)
                        .content("{\"clientId\":1,\"demande\":{\"montant\":-5,\"dureeMois\":60,"
                                + "\"revenusMensuels\":15000,\"chargesMensuelles\":0,\"situationPro\":\"CDI\"}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void lesParametresInvalidesSontRefusesSansRienModifier() throws Exception {
        String admin = admin();

        mvc.perform(put("/api/admin/parametres/inconnu").header("Authorization", admin).contentType(JSON)
                        .content("{\"valeur\":\"5\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/admin/parametres/taux_base").header("Authorization", admin).contentType(JSON)
                        .content("{\"valeur\":\"abc\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/parametres/taux_base").header("Authorization", admin).contentType(JSON)
                        .content("{\"valeur\":\"-1\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/parametres/taux_base").header("Authorization", admin).contentType(JSON)
                        .content("{\"valeur\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/parametres/seuil_endettement_max").header("Authorization", admin)
                        .contentType(JSON).content("{\"valeur\":\"150\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/parametres/ia_activee").header("Authorization", admin).contentType(JSON)
                        .content("{\"valeur\":\"5\"}"))
                .andExpect(status().isBadRequest());

        // Les cinq paramètres par défaut existent toujours.
        mvc.perform(get("/api/admin/parametres").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nomParametre=='seuil_endettement_max')]").exists())
                .andExpect(jsonPath("$[?(@.nomParametre=='taux_base')]").exists())
                .andExpect(jsonPath("$[?(@.nomParametre=='age_min')]").exists())
                .andExpect(jsonPath("$[?(@.nomParametre=='age_max')]").exists())
                .andExpect(jsonPath("$[?(@.nomParametre=='ia_activee')]").exists());
    }
}
