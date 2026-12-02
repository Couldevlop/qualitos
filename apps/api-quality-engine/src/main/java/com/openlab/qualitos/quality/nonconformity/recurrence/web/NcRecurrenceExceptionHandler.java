package com.openlab.qualitos.quality.nonconformity.recurrence.web;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceDeclarationException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;

/**
 * Traduit le refus de declaration en reponse lisible.
 *
 * <p>400 et non 409 : rien n'est en conflit dans l'etat du dossier -- il manque
 * une donnee a la demande, et le declarant l'a sous les yeux.
 *
 * <p>{@code userMessage} et {@code reasons} sont le CANAL DECLARE, le seul que
 * l'ecran affiche. Le {@code detail} n'y parvient jamais, par choix : il
 * laisserait fuir des noms de classes et des contraintes de base (OWASP A09).
 *
 * <p>{@code @Order(HIGHEST_PRECEDENCE)} : Spring consulte les conseils dans
 * l'ordre et retient le PREMIER qui possede un gestionnaire applicable. Le socle
 * garde un filet {@code @ExceptionHandler(Exception.class)} qui accepte tout ;
 * sans cette priorite, il repondrait 500 a la place de ce module -- et c'est
 * exactement ce qu'un banc a constate avant que cette ligne n'existe.
 *
 * <p>La portee reste GLOBALE, sans {@code assignableTypes} : le refus est leve
 * pendant une requete adressee au controleur des ecarts, pas a celui de ce
 * module, et il doit y garder son statut.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class NcRecurrenceExceptionHandler {

    @ExceptionHandler(RecurrenceDeclarationException.class)
    public ProblemDetail handleDeclaration(RecurrenceDeclarationException ex) {
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setType(URI.create("https://qualitos.io/errors/nc-recurrence-declaration"));
        problem.setTitle("Recurrence Declaration Incomplete");
        problem.setProperty("userMessage", ex.getMessage());
        problem.setProperty("reasons", ex.reasons());
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
