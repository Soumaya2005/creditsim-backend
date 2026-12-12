package com.emsi.creditsim.dtos;

import com.emsi.creditsim.entities.ParametreScoring;

/** Paramètre du moteur de scoring tel que vu par l'administrateur. */
public record ParametreScoringDto(String nomParametre, String valeur) {

    public static ParametreScoringDto from(ParametreScoring p) {
        return new ParametreScoringDto(p.getNomParametre(), p.getValeur());
    }
}
