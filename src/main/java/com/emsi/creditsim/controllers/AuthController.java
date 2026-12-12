package com.emsi.creditsim.controllers;

import com.emsi.creditsim.dtos.LoginRequest;
import com.emsi.creditsim.dtos.LoginResponse;
import com.emsi.creditsim.dtos.RegisterRequest;
import com.emsi.creditsim.dtos.UtilisateurDto;
import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.repositories.ClientRepository;
import com.emsi.creditsim.repositories.UtilisateurRepository;
import com.emsi.creditsim.security.JwtService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Authentification par JWT : POST /api/auth/login renvoie un jeton, que le frontend renvoie ensuite
 * dans l'en-tête "Authorization: Bearer ...". Il n'y a pas de session côté serveur : se déconnecter
 * consiste simplement, pour le frontend, à oublier le jeton.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UtilisateurRepository utilisateurRepository;
    private final ClientRepository clientRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthController(UtilisateurRepository utilisateurRepository, ClientRepository clientRepository,
                          PasswordEncoder passwordEncoder, AuthenticationManager authenticationManager,
                          JwtService jwtService) {
        this.utilisateurRepository = utilisateurRepository;
        this.clientRepository = clientRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        } catch (AuthenticationException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Identifiants incorrects.");
        }
        Utilisateur utilisateur = utilisateurRepository.findByEmail(request.email()).orElseThrow();
        return new LoginResponse(jwtService.generer(utilisateur), "Bearer",
                jwtService.getExpirationSeconds(), UtilisateurDto.from(utilisateur));
    }

    /** Inscription d'un client : tous les inscrits via le formulaire ont le rôle CLIENT. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UtilisateurDto register(@Valid @RequestBody RegisterRequest request) {
        if (utilisateurRepository.existsByEmail(request.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet email est déjà utilisé.");
        }
        if (clientRepository.existsByCin(request.cin())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce CIN est déjà enregistré.");
        }

        Client client = new Client();
        client.setNom(request.nom());
        client.setPrenom(request.prenom());
        client.setEmail(request.email());
        client.setMotDePasse(passwordEncoder.encode(request.motDePasse()));
        client.setRole(Role.CLIENT);
        client.setCin(request.cin());
        client.setTelephone(request.telephone());
        client.setAdresse(request.adresse());
        client.setDateNaissance(request.dateNaissance());

        return UtilisateurDto.from(clientRepository.save(client));
    }

    /** Utilisateur identifié par le jeton (utilisé par le frontend pour connaître son rôle). */
    @GetMapping("/me")
    public UtilisateurDto me(Authentication auth) {
        Utilisateur utilisateur = utilisateurRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return UtilisateurDto.from(utilisateur);
    }
}
