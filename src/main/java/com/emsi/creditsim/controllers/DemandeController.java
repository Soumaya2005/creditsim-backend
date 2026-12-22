package com.emsi.creditsim.controllers;

import com.emsi.creditsim.dtos.CommentaireRequest;
import com.emsi.creditsim.dtos.DecisionRequest;
import com.emsi.creditsim.dtos.DemandeDetailDTO;
import com.emsi.creditsim.dtos.DemandeRequestDTO;
import com.emsi.creditsim.dtos.DemandeResponseDTO;
import com.emsi.creditsim.dtos.ProfilRequest;
import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.entities.Utilisateur;
import com.emsi.creditsim.enums.StatutDemande;
import com.emsi.creditsim.exceptions.ResourceNotFoundException;
import com.emsi.creditsim.repositories.ClientRepository;
import com.emsi.creditsim.repositories.DemandeCreditRepository;
import com.emsi.creditsim.repositories.UtilisateurRepository;
import com.emsi.creditsim.services.DemandeService;
import com.emsi.creditsim.services.DocumentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Demandes de crédit : espace client (/api/client) et espace gestionnaire (/api/gestionnaire). */
@RestController
@RequestMapping("/api")
public class DemandeController {

    private final DemandeService demandeService;
    private final DocumentService documentService;
    private final ClientRepository clientRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final DemandeCreditRepository demandeRepository; // ajouté pour suppression

    public DemandeController(DemandeService demandeService, DocumentService documentService,
                             ClientRepository clientRepository, UtilisateurRepository utilisateurRepository,
                             DemandeCreditRepository demandeRepository) {
        this.demandeService = demandeService;
        this.documentService = documentService;
        this.clientRepository = clientRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.demandeRepository = demandeRepository;
    }

    // ---------- Espace client ----------

    /** Historique des demandes du client connecté. */
    @GetMapping("/client/demandes")
    public List<DemandeResponseDTO> mesDemandes(Authentication auth) {
        Client client = clientConnecte(auth);
        return demandeService.listerParClient(client.getId()).stream().map(DemandeResponseDTO::from).toList();
    }

    /** Dépôt d'une demande : le score et la décision préliminaire sont renvoyés immédiatement. */
    @PostMapping("/client/demandes")
    @ResponseStatus(HttpStatus.CREATED)
    public DemandeResponseDTO soumettre(@Valid @RequestBody DemandeRequestDTO request, Authentication auth) {
        return DemandeResponseDTO.from(demandeService.soumettre(clientConnecte(auth), request));
    }

    /** Détail d'une des demandes du client connecté (page de résultat). */
    @GetMapping("/client/demandes/{id}")
    public DemandeResponseDTO maDemande(@PathVariable Long id, Authentication auth) {
        Client client = clientConnecte(auth);
        DemandeCredit demande = demandeService.trouver(id);
        if (!demande.getClient().getId().equals(client.getId())) {
            throw new ResourceNotFoundException("Demande introuvable.");
        }
        return DemandeResponseDTO.from(demande);
    }

    /** Récapitulatif PDF d'une des demandes du client connecté (sans la note interne). */
    @GetMapping("/client/demandes/{id}/pdf")
    public ResponseEntity<byte[]> recapitulatifPdf(@PathVariable Long id, Authentication auth) {
        Client client = clientConnecte(auth);
        DemandeCredit demande = demandeService.trouver(id);
        if (!demande.getClient().getId().equals(client.getId())) {
            throw new ResourceNotFoundException("Demande introuvable.");
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"demande-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(documentService.genererRecapitulatifClient(demande));
    }

    /** Supprimer une demande (uniquement si EN_ETUDE et appartient au client connecté). */
    @DeleteMapping("/client/demandes/{id}")
    public ResponseEntity<Void> supprimerDemande(@PathVariable Long id, Authentication auth) {
        Client client = clientConnecte(auth);
        DemandeCredit demande = demandeService.trouver(id);
        if (!demande.getClient().getId().equals(client.getId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (demande.getStatut() != StatutDemande.EN_ETUDE) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        demandeRepository.delete(demande);
        return ResponseEntity.noContent().build();
    }

    /** Modifier le profil du client connecté. */
    @PutMapping("/client/profil")
    public ResponseEntity<Client> modifierProfil(@RequestBody ProfilRequest request, Authentication auth) {
        Client client = clientConnecte(auth);
        // Champs hérités de Utilisateur
        client.setNom(request.getNom());
        client.setPrenom(request.getPrenom());
        // Champs spécifiques à Client
        client.setTelephone(request.getTelephone());
        client.setAdresse(request.getAdresse());
        return ResponseEntity.ok(clientRepository.save(client));
    }

    // ---------- Espace gestionnaire ----------

    @GetMapping("/gestionnaire/demandes")
    public List<DemandeDetailDTO> toutesLesDemandes() {
        return demandeService.listerToutes().stream().map(DemandeDetailDTO::from).toList();
    }

    @GetMapping("/gestionnaire/demandes/{id}")
    public DemandeDetailDTO detail(@PathVariable Long id) {
        return DemandeDetailDTO.from(demandeService.trouver(id));
    }

    @PostMapping("/gestionnaire/demandes/{id}/valider")
    public DemandeDetailDTO valider(@PathVariable Long id, @Valid @RequestBody(required = false) DecisionRequest request,
                                    Authentication auth) {
        DecisionRequest corps = request != null ? request : new DecisionRequest(null, null);
        return DemandeDetailDTO.from(demandeService.valider(id, utilisateur(auth), corps.motif(), corps.commentaireInterne()));
    }

    @PostMapping("/gestionnaire/demandes/{id}/rejeter")
    public DemandeDetailDTO rejeter(@PathVariable Long id, @Valid @RequestBody(required = false) DecisionRequest request,
                                    Authentication auth) {
        DecisionRequest corps = request != null ? request : new DecisionRequest(null, null);
        return DemandeDetailDTO.from(demandeService.rejeter(id, utilisateur(auth), corps.motif(), corps.commentaireInterne()));
    }

    @PutMapping("/gestionnaire/demandes/{id}/commentaire")
    public DemandeDetailDTO commenter(@PathVariable Long id, @Valid @RequestBody CommentaireRequest request) {
        return DemandeDetailDTO.from(demandeService.commenter(id, request.commentaireInterne()));
    }

    /** Export PDF de la fiche du dossier. */
    @GetMapping("/gestionnaire/demandes/{id}/pdf")
    public ResponseEntity<byte[]> exporterPdf(@PathVariable Long id) {
        byte[] pdf = documentService.genererFicheDemande(demandeService.trouver(id));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"dossier-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    private Client clientConnecte(Authentication auth) {
        return clientRepository.findByEmail(auth.getName()).orElseThrow();
    }

    private Utilisateur utilisateur(Authentication auth) {
        return utilisateurRepository.findByEmail(auth.getName()).orElseThrow();
    }
}