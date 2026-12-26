package com.emsi.creditsim.repositories;

import com.emsi.creditsim.entities.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findTop50ByClientIdOrderByDateCreationDescIdDesc(Long clientId);

    List<Notification> findByClientIdAndLueFalse(Long clientId);

    Optional<Notification> findByIdAndClientId(Long id, Long clientId);
}
