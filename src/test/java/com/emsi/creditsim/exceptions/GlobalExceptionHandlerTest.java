package com.emsi.creditsim.exceptions;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Format des erreurs JSON renvoyées par l'API : {"message": "..."}. */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void uneRessourceIntrouvableDonneUn404AvecSonMessage() {
        ResponseEntity<Map<String, String>> reponse =
                handler.handleNotFound(new ResourceNotFoundException("Demande introuvable."));

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(reponse.getBody()).containsEntry("message", "Demande introuvable.");
    }

    @Test
    void uneValidationEchoueeDonneUn400QuiListeLesChamps() {
        BeanPropertyBindingResult resultat = new BeanPropertyBindingResult(new Object(), "demande");
        resultat.addError(new FieldError("demande", "montant", "doit être supérieur à 0"));
        resultat.addError(new FieldError("demande", "situationPro", "ne doit pas être vide"));
        MethodArgumentNotValidException exception = mock(MethodArgumentNotValidException.class);
        when(exception.getBindingResult()).thenReturn(resultat);

        ResponseEntity<Map<String, String>> reponse = handler.handleValidation(exception);

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(reponse.getBody()).isNotNull();
        assertThat(reponse.getBody().get("message"))
                .contains("montant : doit être supérieur à 0")
                .contains("situationPro : ne doit pas être vide")
                .contains(" ; ");
    }
}
