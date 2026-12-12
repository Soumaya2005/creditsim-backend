package com.emsi.creditsim.controllers;

import com.emsi.creditsim.dtos.SimulationRequest;
import com.emsi.creditsim.dtos.SimulationResponse;
import com.emsi.creditsim.services.ParametreScoringService;
import com.emsi.creditsim.services.impl.CalculCredit;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/** Simulateur de prêt ouvert aux visiteurs (aucune connexion requise). */
@RestController
@RequestMapping("/api/public")
public class SimulationController {

    private final ParametreScoringService parametres;

    public SimulationController(ParametreScoringService parametres) {
        this.parametres = parametres;
    }

    @PostMapping("/simulation")
    public SimulationResponse simuler(@Valid @RequestBody SimulationRequest request) {
        BigDecimal taux = BigDecimal.valueOf(parametres.getDouble(ParametreScoringService.TAUX_BASE, 7.0));
        BigDecimal mensualite = CalculCredit.mensualite(request.montant(), request.dureeMois(), taux);
        BigDecimal coutTotal = mensualite.multiply(BigDecimal.valueOf(request.dureeMois()));
        BigDecimal coutCredit = coutTotal.subtract(request.montant());
        return new SimulationResponse(request.montant(), request.dureeMois(), taux, mensualite, coutTotal, coutCredit);
    }
}
