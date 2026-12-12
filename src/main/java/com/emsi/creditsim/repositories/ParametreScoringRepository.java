package com.emsi.creditsim.repositories;

import com.emsi.creditsim.entities.ParametreScoring;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ParametreScoringRepository extends JpaRepository<ParametreScoring, Long> {
    Optional<ParametreScoring> findByNomParametre(String nomParametre);
}
