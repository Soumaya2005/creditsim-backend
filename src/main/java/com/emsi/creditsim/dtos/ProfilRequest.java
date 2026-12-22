package com.emsi.creditsim.dtos;

import lombok.Data;

@Data
public class ProfilRequest {
    private String nom;
    private String prenom;
    private String telephone;
    private String adresse;
}