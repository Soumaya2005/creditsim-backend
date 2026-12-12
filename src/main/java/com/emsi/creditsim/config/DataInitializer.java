package com.emsi.creditsim.config;

import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.repositories.UtilisateurRepository;
import com.emsi.creditsim.services.ParametreScoringService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Au démarrage : crée les paramètres de scoring par défaut et les comptes administrateur et gestionnaire. */
@Configuration
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    @Bean
    CommandLineRunner initDatabase(UtilisateurRepository utilisateurRepository, PasswordEncoder passwordEncoder,
                                   ParametreScoringService parametreScoringService) {
        return args -> {
            parametreScoringService.initialiserParDefaut();

            creerSiAbsent(utilisateurRepository, passwordEncoder, "Système", "Administrateur",
                    "admin@creditsim.com", "Admin1234!", Role.ADMIN);
            creerSiAbsent(utilisateurRepository, passwordEncoder, "Bancaire", "Gestionnaire",
                    "gestionnaire@creditsim.com", "Gestion1234!", Role.GESTIONNAIRE);
        };
    }

    private void creerSiAbsent(UtilisateurRepository repository, PasswordEncoder encoder, String nom, String prenom,
                               String email, String motDePasse, Role role) {
        if (repository.findByEmail(email).isEmpty()) {
            Utilisateur utilisateur = new Utilisateur();
            utilisateur.setNom(nom);
            utilisateur.setPrenom(prenom);
            utilisateur.setEmail(email);
            utilisateur.setMotDePasse(encoder.encode(motDePasse));
            utilisateur.setRole(role);
            repository.save(utilisateur);
            log.info("Compte {} créé : {}", role, email);
        }
    }
}
