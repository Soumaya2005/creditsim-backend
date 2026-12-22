package com.emsi.creditsim;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Création de demandes et gestion des clients par l'administrateur, récapitulatif PDF du client. */
@SpringBootTest
@AutoConfigureMockMvc
class AdminClientsDemandesTests {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;
    private static final String DEMANDE =
            "{\"montant\":50000,\"dureeMois\":60,\"revenusMensuels\":15000,\"chargesMensuelles\":0,\"situationPro\":\"CDI\"}";

    @Autowired
    private MockMvc mvc;

    private String connexion(String email, String motDePasse) throws Exception {
        String corps = mvc.perform(post("/api/auth/login").contentType(JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + motDePasse + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(corps);
        assertThat(m.find()).isTrue();
        return "Bearer " + m.group(1);
    }

    private static String client(String email, String cin, String motDePasse) {
        return "{\"nom\":\"Benani\",\"prenom\":\"Salma\",\"email\":\"" + email + "\"," + motDePasse
                + "\"cin\":\"" + cin + "\",\"telephone\":\"0600000000\",\"adresse\":\"Rabat\",\"dateNaissance\":\"1992-03-04\"}";
    }

    private static long id(String json) {
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(json);
        assertThat(m.find()).isTrue();
        return Long.parseLong(m.group(1));
    }

    @Test
    void adminCreeUneDemandePourUnNouveauClientPuisPourUnClientExistant() throws Exception {
        String admin = connexion("admin@creditsim.com", "Admin1234!");

        String corps = mvc.perform(post("/api/admin/demandes").header("Authorization", admin).contentType(JSON)
                        .content("{\"nouveauClient\":" + client("salma.admin1@test.ma", "AD100001", "") + ",\"demande\":" + DEMANDE + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientNom").value("Benani"))
                .andExpect(jsonPath("$.statut").value("EN_ETUDE"))
                .andExpect(jsonPath("$.scoreRisque").exists())
                .andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"clientId\":(\\d+)").matcher(corps);
        assertThat(m.find()).isTrue();
        String clientId = m.group(1);

        mvc.perform(post("/api/admin/demandes").header("Authorization", admin).contentType(JSON)
                        .content("{\"clientId\":" + clientId + ",\"demande\":" + DEMANDE + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId").value(Long.parseLong(clientId)));

        // La liste des clients contient toutes les informations, jamais le mot de passe.
        mvc.perform(get("/api/admin/clients").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("AD100001")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("motDePasse"))));
    }

    @Test
    void creationDeDemandeRefuseLesDonneesIncompletesOuEnDouble() throws Exception {
        String admin = connexion("admin@creditsim.com", "Admin1234!");

        mvc.perform(post("/api/admin/demandes").header("Authorization", admin).contentType(JSON)
                        .content("{\"demande\":" + DEMANDE + "}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/demandes").header("Authorization", admin).contentType(JSON)
                        .content("{\"clientId\":999999,\"demande\":" + DEMANDE + "}"))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/admin/clients").header("Authorization", admin).contentType(JSON)
                        .content(client("salma.admin2@test.ma", "AD100002", "\"motDePasse\":\"secret123\",")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.motDePasse").doesNotExist());
        mvc.perform(post("/api/admin/clients").header("Authorization", admin).contentType(JSON)
                        .content(client("salma.admin2@test.ma", "AD100003", "")))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/admin/clients").header("Authorization", admin).contentType(JSON)
                        .content(client("autre.admin2@test.ma", "AD100002", "")))
                .andExpect(status().isConflict());

        // Un client créé avec un mot de passe peut se connecter.
        connexion("salma.admin2@test.ma", "secret123");
    }

    @Test
    void suppressionDUnClientSupprimeAussiSesDemandes() throws Exception {
        String admin = connexion("admin@creditsim.com", "Admin1234!");
        long clientId = id(mvc.perform(post("/api/admin/clients").header("Authorization", admin).contentType(JSON)
                        .content(client("salma.admin3@test.ma", "AD100004", "")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/admin/demandes").header("Authorization", admin).contentType(JSON)
                        .content("{\"clientId\":" + clientId + ",\"demande\":" + DEMANDE + "}"))
                .andExpect(status().isCreated());

        mvc.perform(delete("/api/admin/clients/" + clientId).header("Authorization", admin))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/clients/" + clientId).header("Authorization", admin))
                .andExpect(status().isNotFound());
        String demandes = mvc.perform(get("/api/admin/demandes").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString();
        assertThat(demandes).doesNotContain("\"clientId\":" + clientId + ",");

        // On ne peut pas supprimer un compte non client par cette route.
        mvc.perform(delete("/api/admin/clients/1").header("Authorization", admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void leClientTelechargeLeRecapitulatifPdfDeSesDemandesSeulement() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(JSON).content(client("salma.pdf1@test.ma", "PD100001",
                "\"motDePasse\":\"secret123\",")).accept(JSON)).andExpect(status().isCreated());
        mvc.perform(post("/api/auth/register").contentType(JSON).content(client("salma.pdf2@test.ma", "PD100002",
                "\"motDePasse\":\"secret123\",")).accept(JSON)).andExpect(status().isCreated());
        String jeton1 = connexion("salma.pdf1@test.ma", "secret123");
        String jeton2 = connexion("salma.pdf2@test.ma", "secret123");

        long demande = id(mvc.perform(post("/api/client/demandes").header("Authorization", jeton1)
                        .contentType(JSON).content(DEMANDE)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        byte[] pdf = mvc.perform(get("/api/client/demandes/" + demande + "/pdf").header("Authorization", jeton1))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");

        mvc.perform(get("/api/client/demandes/" + demande + "/pdf").header("Authorization", jeton2))
                .andExpect(status().isNotFound());
    }
}
