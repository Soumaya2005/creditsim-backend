package com.emsi.creditsim.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Paramètre modifiable du moteur de scoring (ex. seuil_endettement_max = 40). */
@Entity
@Table(name = "parametres_scoring")
@Getter
@Setter
@NoArgsConstructor
public class ParametreScoring {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nom_parametre", nullable = false, unique = true, length = 100)
    private String nomParametre;

    @Column(nullable = false)
    private String valeur;

    public ParametreScoring(String nomParametre, String valeur) {
        this.nomParametre = nomParametre;
        this.valeur = valeur;
    }
}
