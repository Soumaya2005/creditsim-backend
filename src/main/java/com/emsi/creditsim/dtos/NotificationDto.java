package com.emsi.creditsim.dtos;

import com.emsi.creditsim.entities.Notification;
import com.emsi.creditsim.enums.TypeNotification;

import java.time.LocalDateTime;

/** Notification renvoyée au client. */
public record NotificationDto(
        Long id,
        Long demandeId,
        TypeNotification type,
        String message,
        boolean lue,
        LocalDateTime dateCreation) {

    public static NotificationDto from(Notification n) {
        return new NotificationDto(n.getId(), n.getDemandeId(), n.getType(), n.getMessage(), n.isLue(),
                n.getDateCreation());
    }
}
