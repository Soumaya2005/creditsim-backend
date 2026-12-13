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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tests de l'API REST de bout en bout (base H2) : JWT, rôles, demandes, gestionnaire et administrateur. */
@SpringBootTest
@AutoConfigureMockMvc
class ApiIntegrationTests {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;
    private static final String DEMANDE_BON_DOSSIER =
            "{\"montant\":50000,\"dureeMois\":60,\"revenusMensuels\":15000,\"chargesMensuelles\":0,\"situationPro\":\"CDI\"}";

    @Autowired
    private MockMvc mvc;

    // ---------- Outils ----------

    private String connexion(String email, String motDePasse) throws Exception {
        String corps = mvc.perform(post("/api/auth/login").contentType(JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + motDePasse + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(corps);
        assertThat(m.find()).isTrue();
        return "Bearer " + m.group(1);
    }

    private void inscrire(String email, String cin) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(JSON).content(
                        "{\"nom\":\"Alaoui\",\"prenom\":\"Sara\",\"email\":\"" + email + "\",\"motDePasse\":\"secret123\","
                                + "\"cin\":\"" + cin + "\",\"telephone\":\"0612345678\",\"adresse\":\"Casablanca\","
                                + "\"dateNaissance\":\"1990-05-10\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CLIENT"))
                .andExpect(jsonPath("$.motDePasse").doesNotExist());
    }

    private long deposerDemande(String jeton) throws Exception {
        String corps = mvc.perform(post("/api/client/demandes").header("Authorization", jeton)
                        .contentType(JSON).content(DEMANDE_BON_DOSSIER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("ACCEPTEE"))
                .andExpect(jsonPath("$.scoreRisque").exists())
                .andExpect(jsonPath("$.tauxPropose").exists())
                .andExpect(jsonPath("$.mensualite").exists())
                .andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(corps);
        assertThat(m.find()).isTrue();
        return Long.parseLong(m.group(1));
    }

    // ---------- Authentification ----------

    @Test
    void apiProtegeeRepond401SansJeton() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/demandes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/gestionnaire/demandes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/utilisateurs")).andExpect(status().isUnauthorized());
    }

    @Test
    void jetonInvalideRepond401() throws Exception {
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer pas.un.jeton"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void connexionAvecMauvaisMotDePasseRepond401() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(JSON)
                        .content("{\"email\":\"admin@creditsim.com\",\"password\":\"faux\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void inscriptionInvalideRepond400() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(JSON)
                        .content("{\"nom\":\"\",\"email\":\"pas-un-email\",\"motDePasse\":\"1\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void inscriptionPuisConnexionDuClient() throws Exception {
        inscrire("sara@creditsim.com", "AB123456");

        // Email et CIN déjà utilisés
        mvc.perform(post("/api/auth/register").contentType(JSON).content(
                        "{\"nom\":\"X\",\"prenom\":\"Y\",\"email\":\"sara@creditsim.com\",\"motDePasse\":\"secret123\","
                                + "\"cin\":\"ZZ999999\",\"telephone\":\"06\",\"dateNaissance\":\"1990-05-10\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/register").contentType(JSON).content(
                        "{\"nom\":\"X\",\"prenom\":\"Y\",\"email\":\"autre@creditsim.com\",\"motDePasse\":\"secret123\","
                                + "\"cin\":\"AB123456\",\"telephone\":\"06\",\"dateNaissance\":\"1990-05-10\"}"))
                .andExpect(status().isConflict());

        String jeton = connexion("sara@creditsim.com", "secret123");
        mvc.perform(get("/api/auth/me").header("Authorization", jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("sara@creditsim.com"))
                .andExpect(jsonPath("$.prenom").value("Sara"));
    }

    // ---------- Rôles ----------

    @Test
    void unClientNaAccesNiAuGestionnaireNiALAdmin() throws Exception {
        inscrire("roles@creditsim.com", "RO111111");
        String jeton = connexion("roles@creditsim.com", "secret123");
        mvc.perform(get("/api/client/demandes").header("Authorization", jeton)).andExpect(status().isOk());
        mvc.perform(get("/api/gestionnaire/demandes").header("Authorization", jeton)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/utilisateurs").header("Authorization", jeton)).andExpect(status().isForbidden());
    }

    // ---------- Demandes ----------

    @Test
    void demandeInvalideRepond400() throws Exception {
        inscrire("invalide@creditsim.com", "IN222222");
        String jeton = connexion("invalide@creditsim.com", "secret123");
        mvc.perform(post("/api/client/demandes").header("Authorization", jeton).contentType(JSON)
                        .content("{\"montant\":-5,\"dureeMois\":0,\"revenusMensuels\":0,\"situationPro\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void leClientVoitSesDemandesMaisPasCellesDesAutres() throws Exception {
        inscrire("a@creditsim.com", "AA333333");
        inscrire("b@creditsim.com", "BB444444");
        String jetonA = connexion("a@creditsim.com", "secret123");
        String jetonB = connexion("b@creditsim.com", "secret123");

        long id = deposerDemande(jetonA);

        mvc.perform(get("/api/client/demandes/" + id).header("Authorization", jetonA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commentaireInterne").doesNotExist());
        mvc.perform(get("/api/client/demandes/" + id).header("Authorization", jetonB))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/client/demandes").header("Authorization", jetonB))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void gestionnaireValideRejetteCommenteEtExporteEnPdf() throws Exception {
        inscrire("dossier@creditsim.com", "DO555555");
        String client = connexion("dossier@creditsim.com", "secret123");
        long id = deposerDemande(client);

        String gestionnaire = connexion("gestionnaire@creditsim.com", "Gestion1234!");

        mvc.perform(get("/api/gestionnaire/demandes").header("Authorization", gestionnaire))
                .andExpect(status().isOk());
        mvc.perform(get("/api/gestionnaire/demandes/" + id).header("Authorization", gestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.couleur").value("VERT"))
                .andExpect(jsonPath("$.clientCin").value("DO555555"));

        // Un rejet sans motif est refusé
        mvc.perform(post("/api/gestionnaire/demandes/" + id + "/rejeter").header("Authorization", gestionnaire))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/gestionnaire/demandes/" + id + "/rejeter").header("Authorization", gestionnaire)
                        .contentType(JSON).content("{\"motif\":\"Pieces justificatives manquantes\",\"commentaireInterne\":\"A revoir\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REFUSEE"))
                .andExpect(jsonPath("$.commentaireInterne").value("A revoir"))
                .andExpect(jsonPath("$.gestionnaireNom").exists());

        mvc.perform(put("/api/gestionnaire/demandes/" + id + "/commentaire").header("Authorization", gestionnaire)
                        .contentType(JSON).content("{\"commentaireInterne\":\"Dossier complete\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commentaireInterne").value("Dossier complete"));

        mvc.perform(post("/api/gestionnaire/demandes/" + id + "/valider").header("Authorization", gestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ACCEPTEE"));

        byte[] pdf = mvc.perform(get("/api/gestionnaire/demandes/" + id + "/pdf").header("Authorization", gestionnaire))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 4, java.nio.charset.StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");

        mvc.perform(get("/api/gestionnaire/demandes/999999").header("Authorization", gestionnaire))
                .andExpect(status().isNotFound());

        // Le client voit la décision finale, sans la note interne
        mvc.perform(get("/api/client/demandes/" + id).header("Authorization", client))
                .andExpect(jsonPath("$.statut").value("ACCEPTEE"));
    }

    // ---------- Administrateur ----------

    @Test
    void adminGereLesUtilisateurs() throws Exception {
        String admin = connexion("admin@creditsim.com", "Admin1234!");

        mvc.perform(get("/api/admin/utilisateurs").header("Authorization", admin)).andExpect(status().isOk());

        String corps = mvc.perform(post("/api/admin/utilisateurs").header("Authorization", admin).contentType(JSON)
                        .content("{\"nom\":\"Nouveau\",\"prenom\":\"Gestionnaire\",\"email\":\"g2@creditsim.com\","
                                + "\"motDePasse\":\"secret123\",\"role\":\"GESTIONNAIRE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("GESTIONNAIRE"))
                .andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(corps);
        assertThat(m.find()).isTrue();
        String id = m.group(1);

        // Le nouveau gestionnaire peut se connecter
        connexion("g2@creditsim.com", "secret123");

        // Email déjà pris, création d'un client refusée
        mvc.perform(post("/api/admin/utilisateurs").header("Authorization", admin).contentType(JSON)
                        .content("{\"nom\":\"N\",\"prenom\":\"P\",\"email\":\"g2@creditsim.com\",\"motDePasse\":\"secret123\",\"role\":\"GESTIONNAIRE\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/admin/utilisateurs").header("Authorization", admin).contentType(JSON)
                        .content("{\"nom\":\"N\",\"prenom\":\"P\",\"email\":\"c@creditsim.com\",\"motDePasse\":\"secret123\",\"role\":\"CLIENT\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(delete("/api/admin/utilisateurs/" + id).header("Authorization", admin))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/utilisateurs/" + id).header("Authorization", admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminNePeutPasSeSupprimerNiSupprimerUnClientAvecDemandes() throws Exception {
        String admin = connexion("admin@creditsim.com", "Admin1234!");
        String corps = mvc.perform(get("/api/auth/me").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(corps);
        assertThat(m.find()).isTrue();
        mvc.perform(delete("/api/admin/utilisateurs/" + m.group(1)).header("Authorization", admin))
                .andExpect(status().isBadRequest());

        inscrire("lie@creditsim.com", "LI666666");
        String client = connexion("lie@creditsim.com", "secret123");
        deposerDemande(client);
        String corpsClient = mvc.perform(get("/api/auth/me").header("Authorization", client))
                .andReturn().getResponse().getContentAsString();
        Matcher mc = Pattern.compile("\"id\":(\\d+)").matcher(corpsClient);
        assertThat(mc.find()).isTrue();
        mvc.perform(delete("/api/admin/utilisateurs/" + mc.group(1)).header("Authorization", admin))
                .andExpect(status().isConflict());
    }

    @Test
    void adminModifieLesParametresDeScoring() throws Exception {
        String admin = connexion("admin@creditsim.com", "Admin1234!");

        mvc.perform(get("/api/admin/parametres").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nomParametre=='seuil_endettement_max')]").exists());

        mvc.perform(put("/api/admin/parametres/inconnu").header("Authorization", admin)
                        .contentType(JSON).content("{\"valeur\":\"10\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/admin/parametres/taux_base").header("Authorization", admin)
                        .contentType(JSON).content("{\"valeur\":\"abc\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/parametres/seuil_endettement_max").header("Authorization", admin)
                        .contentType(JSON).content("{\"valeur\":\"150\"}"))
                .andExpect(status().isBadRequest());

        // L'IA ne peut être activée (1) ou désactivée (0) que par ces deux valeurs
        mvc.perform(put("/api/admin/parametres/ia_activee").header("Authorization", admin)
                        .contentType(JSON).content("{\"valeur\":\"2\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/parametres/ia_activee").header("Authorization", admin)
                        .contentType(JSON).content("{\"valeur\":\"0\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/admin/parametres/ia_activee").header("Authorization", admin)
                        .contentType(JSON).content("{\"valeur\":\"1\"}"))
                .andExpect(status().isOk());

        mvc.perform(put("/api/admin/parametres/seuil_endettement_max").header("Authorization", admin)
                        .contentType(JSON).content("{\"valeur\":\"35\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valeur").value("35"));
        // Retour à la valeur par défaut pour ne pas perturber les autres tests
        mvc.perform(put("/api/admin/parametres/seuil_endettement_max").header("Authorization", admin)
                        .contentType(JSON).content("{\"valeur\":\"40\"}"))
                .andExpect(status().isOk());
    }

    // ---------- Public ----------

    @Test
    void simulationOuverteAuxVisiteurs() throws Exception {
        mvc.perform(post("/api/public/simulation").contentType(JSON)
                        .content("{\"montant\":100000,\"dureeMois\":240}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensualite").exists())
                .andExpect(jsonPath("$.coutTotal").exists())
                .andExpect(jsonPath("$.tauxAnnuel").value(7.0));
        mvc.perform(post("/api/public/simulation").contentType(JSON).content("{\"montant\":-1,\"dureeMois\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void documentationSwaggerAccessible() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }
}
