package com.emsi.creditsim.controllers;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.repositories.ClientRepository;
import com.emsi.creditsim.dtos.CreerUtilisateurRequest;
import com.emsi.creditsim.dtos.DemandeDetailDTO;
import com.emsi.creditsim.dtos.DemandeRequestDTO;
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
    public List<Utilisateur> tousLesClients() {
        return utilisateurRepository.findAll().stream()
                .filter(u -> u.getRole() == Role.CLIENT)
                .toList();
    }

    @PutMapping("/clients/{id}")
    public Utilisateur modifierClient(@PathVariable Long id, @RequestBody ProfilRequest request) {
        Utilisateur utilisateur = utilisateurRepository.findById(id).orElseThrow();
        if (utilisateur instanceof Client client) {
            client.setNom(request.getNom());
            client.setPrenom(request.getPrenom());
            client.setTelephone(request.getTelephone());
            client.setAdresse(request.getAdresse());
            return clientRepository.save(client);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cet utilisateur n'est pas un client.");
    }

    @PostMapping("/demandes")
    @ResponseStatus(HttpStatus.CREATED)
    public DemandeDetailDTO creerDemandeAdmin(@RequestBody DemandeRequestDTO request) {
        DemandeCredit demande = new DemandeCredit();
        demande.setMontant(request.montant());
        demande.setDureeMois(request.dureeMois());
        demande.setRevenusMensuels(request.revenusMensuels());
        demande.setChargesMensuelles(request.chargesMensuelles());
        demande.setSituationPro(request.situationPro());
        // On associe la demande à un client existant (par exemple le premier client trouvé)
        // ou on laisse le client_id null si le modèle le permet.
        // Pour une démo simple, on peut créer une demande sans client (si la colonne est nullable).
        return DemandeDetailDTO.from(demandeRepository.save(demande));
    }

    @DeleteMapping("/clients/{id}")
    public ResponseEntity<Void> supprimerClient(@PathVariable Long id) {
        utilisateurRepository.deleteById(id);
        return ResponseEntity.noContent().build();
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