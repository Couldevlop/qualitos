package com.openlab.qualitos.quality.export.web;

import com.openlab.qualitos.quality.export.domain.ExportRefusedException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * UN REFUS D'EXTRACTION, rendu lisible.
 *
 * <p>En tête de précédence : un gestionnaire plus général répondrait 500, et
 * celui qui a demandé l'extraction lirait « erreur serveur » pour une colonne
 * décochée — sans savoir qu'il suffit d'en cocher une.
 *
 * <p>{@code userMessage} est le canal DÉCLARÉ (ADR 0148) : le front n'affiche
 * jamais {@code detail} ni {@code title}, qui peuvent trahir un nom de classe
 * ou une contrainte de base (OWASP A09). {@code reasons} nomme le geste qui
 * lève le refus — un refus qui ne dit pas quoi faire est un verrou sans clé.
 *
 * <p>Un seul gestionnaire pour toutes les extractions : seul le code
 * d'extraction lève cette exception, et deux copies auraient fini par répondre
 * deux choses différentes au même refus.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class ExportExceptionHandler {

    @ExceptionHandler(ExportRefusedException.class)
    public ProblemDetail onRefus(ExportRefusedException e) {
        ProblemDetail detail = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        detail.setProperty("userMessage", e.userMessage());
        detail.setProperty("reasons", e.reasons());
        return detail;
    }
}
