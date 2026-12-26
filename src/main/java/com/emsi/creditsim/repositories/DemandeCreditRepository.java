package com.emsi.creditsim.repositories;

import com.emsi.creditsim.entities.DemandeCredit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DemandeCreditRepository extends JpaRepository<DemandeCredit, Long> {

    List<DemandeCredit> findByClientIdOrderByDateSoumissionDesc(Long clientId);

    List<DemandeCredit> findAllByOrderByDateSoumissionDesc();

    List<DemandeCredit> findByAnalyseEnCoursTrue();

    boolean existsByClientId(Long clientId);

    boolean existsByGestionnaireId(Long gestionnaireId);
}
