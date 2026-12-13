package com.emsi.creditsim.services;

import com.emsi.creditsim.entities.ParametreScoring;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.ParametreScoringRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/** Lecture et modification des paramètres du moteur de scoring (table parametres_scoring). */
@Service
public class ParametreScoringService {

    public static final String SEUIL_ENDETTEMENT_MAX = "seuil_endettement_max";
    public static final String TAUX_BASE = "taux_base";
    public static final String AGE_MIN = "age_min";
    public static final String AGE_MAX = "age_max";
    /** 1 = l'analyse IA (Ollama) est utilisée en complément des règles, 0 = règles seules. */
    public static final String IA_ACTIVEE = "ia_activee";

    /** Valeurs créées au premier démarrage si elles n'existent pas encore. */
    private static final Map<String, String> VALEURS_PAR_DEFAUT = Map.of(
            SEUIL_ENDETTEMENT_MAX, "40",
            TAUX_BASE, "7.0",
            AGE_MIN, "21",
            AGE_MAX, "65",
            IA_ACTIVEE, "1");

    private final ParametreScoringRepository repository;

    public ParametreScoringService(ParametreScoringRepository repository) {
        this.repository = repository;
    }

    public double getDouble(String nom, double parDefaut) {
        return repository.findByNomParametre(nom)
                .map(p -> lire(p.getValeur(), parDefaut))
                .orElse(parDefaut);
    }

    public List<ParametreScoring> lister() {
        return repository.findAll().stream()
                .sorted((a, b) -> a.getNomParametre().compareTo(b.getNomParametre()))
                .toList();
    }

    @Transactional
    public ParametreScoring modifier(String nom, String valeur) {
        ParametreScoring parametre = repository.findByNomParametre(nom)
                .orElseThrow(() -> new ResourceNotFoundException("Paramètre inconnu : " + nom));
        double nombre;
        try {
            nombre = Double.parseDouble(valeur.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La valeur doit être un nombre.");
        }
        if (nombre < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La valeur ne peut pas être négative.");
        }
        if (SEUIL_ENDETTEMENT_MAX.equals(nom) && (nombre == 0 || nombre > 100)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le seuil d'endettement doit être compris entre 0 et 100 %.");
        }
        if (IA_ACTIVEE.equals(nom) && nombre != 0 && nombre != 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ia_activee vaut 1 (activée) ou 0 (désactivée).");
        }
        parametre.setValeur(valeur.trim().replace(',', '.'));
        return repository.save(parametre);
    }

    /** Crée les paramètres manquants (appelé au démarrage). */
    @Transactional
    public void initialiserParDefaut() {
        VALEURS_PAR_DEFAUT.forEach((nom, valeur) -> {
            if (repository.findByNomParametre(nom).isEmpty()) {
                repository.save(new ParametreScoring(nom, valeur));
            }
        });
    }

    private double lire(String valeur, double parDefaut) {
        try {
            return Double.parseDouble(valeur.replace(',', '.'));
        } catch (NumberFormatException e) {
            return parDefaut;
        }
    }
}
