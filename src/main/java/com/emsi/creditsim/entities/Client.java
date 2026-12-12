package com.emsi.creditsim.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.Period;

/** Informations propres au client (table "clients", même identifiant que l'utilisateur). */
@Entity
@Table(name = "clients")
@PrimaryKeyJoinColumn(name = "id")
@Getter
@Setter
@NoArgsConstructor
public class Client extends Utilisateur {

    @Column(nullable = false, unique = true, length = 20)
    private String cin;

    @Column(nullable = false, length = 20)
    private String telephone;

    @Column(length = 255)
    private String adresse;

    @Column(name = "date_naissance", nullable = false)
    private LocalDate dateNaissance;

    /** L'âge n'est pas stocké : il est calculé à partir de la date de naissance. */
    public int getAge() {
        return Period.between(dateNaissance, LocalDate.now()).getYears();
    }
}
