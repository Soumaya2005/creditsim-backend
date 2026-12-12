package com.emsi.creditsim.controllers;

import com.emsi.creditsim.dtos.CreerUtilisateurRequest;
import com.emsi.creditsim.dtos.ParametreScoringDto;
import com.emsi.creditsim.dtos.ParametreUpdateRequest;
import com.emsi.creditsim.dtos.UtilisateurDto;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.DemandeCreditRepository;
import com.emsi.creditsim.repositories.UtilisateurRepository;
import com.emsi.creditsim.services.ParametreScoringService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Espace administrateur : gestion des comptes et paramétrage du scoring. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UtilisateurRepository utilisateurRepository;
    private final DemandeCreditRepository demandeRepository;
    private final ParametreScoringService parametreService;
    private final PasswordEncoder passwordEncoder;

    public AdminController(UtilisateurRepository utilisateurRepository, DemandeCreditRepository demandeRepository,
                           ParametreScoringService parametreService, PasswordEncoder passwordEncoder) {
        this.utilisateurRepository = utilisateurRepository;
        this.demandeRepository = demandeRepository;
        this.parametreService = parametreService;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/utilisateurs")
    public List<UtilisateurDto> utilisateurs() {
        return utilisateurRepository.findAll().stream().map(UtilisateurDto::from).toList();
    }

    /** Ajout d'un compte gestionnaire ou administrateur. */
    @PostMapping("/utilisateurs")
    @ResponseStatus(HttpStatus.CREATED)
    public UtilisateurDto creer(@Valid @RequestBody CreerUtilisateurRequest request) {
        if (request.role() == Role.CLIENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Les clients s'inscrivent eux-mêmes (formulaire d'inscription).");
        }
        if (utilisateurRepository.existsByEmail(request.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet email est déjà utilisé.");
        }
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom(request.nom());
        utilisateur.setPrenom(request.prenom());
        utilisateur.setEmail(request.email());
        utilisateur.setMotDePasse(passwordEncoder.encode(request.motDePasse()));
        utilisateur.setRole(request.role());
        return UtilisateurDto.from(utilisateurRepository.save(utilisateur));
    }

    /** Suppression d'un compte : impossible pour soi-même ou pour un compte lié à des demandes. */
    @DeleteMapping("/utilisateurs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimer(@PathVariable Long id, Authentication auth) {
        Utilisateur utilisateur = utilisateurRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable."));
        if (utilisateur.getEmail().equals(auth.getName())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vous ne pouvez pas supprimer votre propre compte.");
        }
        if (demandeRepository.existsByClientId(id) || demandeRepository.existsByGestionnaireId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ce compte est lié à des demandes de crédit et ne peut pas être supprimé.");
        }
        utilisateurRepository.delete(utilisateur);
    }

    @GetMapping("/parametres")
    public List<ParametreScoringDto> parametres() {
        return parametreService.lister().stream().map(ParametreScoringDto::from).toList();
    }

    @PutMapping("/parametres/{nom}")
    public ParametreScoringDto modifierParametre(@PathVariable String nom, @Valid @RequestBody ParametreUpdateRequest request) {
        return ParametreScoringDto.from(parametreService.modifier(nom, request.valeur()));
    }
}
