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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Parcours des notifications : dépôt (analyse terminée), décision du gestionnaire, lecture.
 * Les tests exécutent l'analyse tout de suite (creditsim.analyse.async=false), sans attendre un fil séparé.
 */
@SpringBootTest
@AutoConfigureMockMvc
class NotificationsIntegrationTests {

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

    private String client(String email, String cin) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(JSON).content(
                        "{\"nom\":\"Alaoui\",\"prenom\":\"Sara\",\"email\":\"" + email + "\",\"motDePasse\":\"secret123\","
                                + "\"cin\":\"" + cin + "\",\"telephone\":\"0612345678\",\"adresse\":\"Casablanca\","
                                + "\"dateNaissance\":\"1990-05-10\"}"))
                .andExpect(status().isCreated());
        return connexion(email, "secret123");
    }

    private long deposer(String jeton) throws Exception {
        String corps = mvc.perform(post("/api/client/demandes").header("Authorization", jeton)
                        .contentType(JSON).content(DEMANDE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("EN_ETUDE"))
                .andExpect(jsonPath("$.analyseEnCours").value(false))
                .andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(corps);
        assertThat(m.find()).isTrue();
        return Long.parseLong(m.group(1));
    }

    @Test
    void leClientEstNotifieALaFinDeLAnalysePuisALaDecisionDuGestionnaire() throws Exception {
        String client = client("nt.parcours@creditsim.com", "NT100001");
        long demande = deposer(client);

        // 1) Fin de l'analyse IA : une notification invite à consulter la décision de l'IA.
        mvc.perform(get("/api/client/notifications").header("Authorization", client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("ANALYSE_TERMINEE"))
                .andExpect(jsonPath("$[0].demandeId").value(demande))
                .andExpect(jsonPath("$[0].lue").value(false));

        // 2) Le gestionnaire rejette avec un motif : seconde notification, la plus récente en premier.
        mvc.perform(post("/api/gestionnaire/demandes/" + demande + "/rejeter")
                        .header("Authorization", connexion("gestionnaire@creditsim.com", "Gestion1234!"))
                        .contentType(JSON).content("{\"motif\":\"Pieces manquantes\",\"commentaireInterne\":\"x\"}"))
                .andExpect(status().isOk());
        String reponse = mvc.perform(get("/api/client/notifications").header("Authorization", client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("DECISION_GESTIONNAIRE"))
                .andReturn().getResponse().getContentAsString();
        assertThat(reponse).contains("Pieces manquantes");

        // 3) Lecture d'une notification puis de toutes les autres.
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(reponse);
        assertThat(m.find()).isTrue();
        mvc.perform(put("/api/client/notifications/" + m.group(1) + "/lue").header("Authorization", client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lue").value(true));
        mvc.perform(put("/api/client/notifications/lues").header("Authorization", client))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/client/notifications").header("Authorization", client))
                .andExpect(jsonPath("$[0].lue").value(true))
                .andExpect(jsonPath("$[1].lue").value(true));
    }

    @Test
    void unClientNeVoitNiNeModifiePasLesNotificationsDUnAutre() throws Exception {
        String sara = client("nt.sara@creditsim.com", "NT200001");
        String autre = client("nt.autre@creditsim.com", "NT200002");
        deposer(sara);

        mvc.perform(get("/api/client/notifications").header("Authorization", autre))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        String lue = mvc.perform(get("/api/client/notifications").header("Authorization", sara))
                .andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(lue);
        assertThat(m.find()).isTrue();
        mvc.perform(put("/api/client/notifications/" + m.group(1) + "/lue").header("Authorization", autre))
                .andExpect(status().isNotFound());
    }

    @Test
    void lesNotificationsSontReserveesAuxClientsConnectes() throws Exception {
        mvc.perform(get("/api/client/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/notifications")
                        .header("Authorization", connexion("gestionnaire@creditsim.com", "Gestion1234!")))
                .andExpect(status().isForbidden());
    }
}
