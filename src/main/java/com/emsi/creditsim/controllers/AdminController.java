package com.emsi.creditsim.controllers;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.repositories.ClientRepository;
import com.emsi.creditsim.dtos.AdminDemandeRequest;
import com.emsi.creditsim.dtos.ClientDto;
import com.emsi.creditsim.dtos.CreerUtilisateurRequest;
import com.emsi.creditsim.dtos.DemandeDetailDTO;
import com.emsi.creditsim.dtos.DemandeRequestDTO;
import com.emsi.creditsim.dtos.NouveauClientRequest;
import com.emsi.creditsim.dtos.ParametreScoringDto;
import com.emsi.creditsim.dtos.ParametreUpdateRequest;
import com.emsi.creditsim.dtos.ProfilRequest;
import com.emsi.creditsim.dtos.UtilisateurDto;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.Role;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.DemandeCreditRepository;
import com.emsi.creditsim.repositories.UtilisateurRepository;
import com.emsi.creditsim.services.DemandeService;
import com.emsi.creditsim.services.ParametreScoringService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UtilisateurRepository utilisateurRepository;
    private final DemandeCreditRepository demandeRepository;
    private final DemandeService demandeService;
    private final ParametreScoringService parametreService;
    private final PasswordEncoder passwordEncoder;

    private final ClientRepository clientRepository;

    public AdminController(UtilisateurRepository utilisateurRepository,
                           DemandeCreditRepository demandeRepository,
                           DemandeService demandeService,
                           ParametreScoringService parametreService,
                           PasswordEncoder passwordEncoder,
                           ClientRepository clientRepository) {
        this.utilisateurRepository = utilisateurRepository;
        this.demandeRepository = demandeRepository;
        this.demandeService = demandeService;
        this.parametreService = parametreService;
        this.passwordEncoder = passwordEncoder;
        this.clientRepository = clientRepository;
    }

    // ---------- Utilisateurs ----------

    @GetMapping("/utilisateurs")
    public List<UtilisateurDto> utilisateurs() {
        return utilisateurRepository.findAll().stream().map(UtilisateurDto::from).toList();
    }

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

    @DeleteMapping("/utilisateurs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimer(@PathVariable Long id, Authentication auth) {
        Utilisateur utilisateur = utilisateurRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable."));
        if (utilisateur.getEmail().equals(auth.getName())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vous ne pouvez pas supprimer votre propre compte.");
        }
        if (demandeRepository.existsByClientId(id) || demandeRepository.existsByGestionnaireId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ce compte est lié à des demandes de crédit et ne peut pas être supprimé.");
        }
        utilisateurRepository.delete(utilisateur);
    }

    // ---------- Demandes (admin) ----------

    @GetMapping("/demandes")
    public List<DemandeDetailDTO> toutesLesDemandesAdmin() {
        return demandeService.listerToutes().stream().map(DemandeDetailDTO::from).toList();
    }

    @PutMapping("/demandes/{id}")
    public DemandeDetailDTO modifierDemande(@PathVariable Long id, @RequestBody DemandeRequestDTO request) {
        DemandeCredit demande = demandeService.trouver(id);
        demande.setMontant(request.montant());
        demande.setDureeMois(request.dureeMois());
        demande.setRevenusMensuels(request.revenusMensuels());
        demande.setChargesMensuelles(request.chargesMensuelles());
        demande.setSituationPro(request.situationPro());
        return DemandeDetailDTO.from(demandeRepository.save(demande));
    }

    @DeleteMapping("/demandes/{id}")
    public ResponseEntity<Void> supprimerDemandeAdmin(@PathVariable Long id) {
        demandeRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    // ---------- Clients (admin) ----------

    @GetMapping("/clients")
    public List<ClientDto> tousLesClients() {
        return clientRepository.findAll().stream().map(ClientDto::from).toList();
    }

    /** Crée un client (par exemple pour un dossier reçu au guichet). */
    @PostMapping("/clients")
    @ResponseStatus(HttpStatus.CREATED)
    public ClientDto creerClient(@Valid @RequestBody NouveauClientRequest request) {
        return ClientDto.from(creerClientDepuis(request));
    }

    @PutMapping("/clients/{id}")
    public ClientDto modifierClient(@PathVariable Long id, @RequestBody ProfilRequest request) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Client introuvable."));
        client.setNom(request.getNom());
        client.setPrenom(request.getPrenom());
        client.setTelephone(request.getTelephone());
        client.setAdresse(request.getAdresse());
        return ClientDto.from(clientRepository.save(client));
    }

    /** Supprime un client et toutes ses demandes de crédit. */
    @DeleteMapping("/clients/{id}")
    public ResponseEntity<Void> supprimerClient(@PathVariable Long id) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Client introuvable."));
        demandeRepository.deleteAll(demandeRepository.findByClientIdOrderByDateSoumissionDesc(id));
        clientRepository.delete(client);
        return ResponseEntity.noContent().build();
    }

    /**
     * Crée une demande pour un client existant ou pour un nouveau client.
     * Elle est évaluée comme une demande déposée par le client (score, taux, statut EN_ETUDE).
     */
    @PostMapping("/demandes")
    @ResponseStatus(HttpStatus.CREATED)
    public DemandeDetailDTO creerDemandeAdmin(@Valid @RequestBody AdminDemandeRequest request) {
        Client client;
        if (request.clientId() != null) {
            client = clientRepository.findById(request.clientId())
                    .orElseThrow(() -> new ResourceNotFoundException("Client introuvable."));
        } else if (request.nouveauClient() != null) {
            client = creerClientDepuis(request.nouveauClient());
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choisissez un client existant ou renseignez les informations d'un nouveau client.");
        }
        return DemandeDetailDTO.from(demandeService.soumettre(client, request.demande()));
    }

    private Client creerClientDepuis(NouveauClientRequest r) {
        if (utilisateurRepository.existsByEmail(r.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet email est déjà utilisé.");
        }
        if (clientRepository.existsByCin(r.cin())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce CIN est déjà enregistré.");
        }
        Client client = new Client();
        client.setNom(r.nom());
        client.setPrenom(r.prenom());
        client.setEmail(r.email());
        // Sans mot de passe fourni, on met un secret aléatoire : le compte existe mais personne ne peut s'y connecter.
        String motDePasse = (r.motDePasse() == null || r.motDePasse().isBlank()) ? UUID.randomUUID().toString() : r.motDePasse();
        client.setMotDePasse(passwordEncoder.encode(motDePasse));
        client.setRole(Role.CLIENT);
        client.setCin(r.cin());
        client.setTelephone(r.telephone());
        client.setAdresse(r.adresse());
        client.setDateNaissance(r.dateNaissance());
        return clientRepository.save(client);
    }

    // ---------- Paramètres ----------

    @GetMapping("/parametres")
    public List<ParametreScoringDto> parametres() {
        return parametreService.lister().stream().map(ParametreScoringDto::from).toList();
    }

    @PutMapping("/parametres/{nom}")
    public ParametreScoringDto modifierParametre(@PathVariable String nom,
                                                 @Valid @RequestBody ParametreUpdateRequest request) {
        return ParametreScoringDto.from(parametreService.modifier(nom, request.valeur()));
    }
}