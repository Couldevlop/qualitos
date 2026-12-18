package com.openlab.qualitos.quality.procedure.domain;

/**
 * Une source qui a nourri la rédaction, montrée à l'utilisateur (IA explicable,
 * §22 #13) : un document de sa GED, une norme adoptée, une page web.
 *
 * @param reference le code du document, le code de la norme ou l'adresse de la page
 */
public record AiSource(SourceKind kind, String title, String reference, String excerpt) {

    public AiSource {
        title = ProcedureText.clean(title, ProcedureText.TITLE, "titre de source");
        reference = ProcedureText.clean(reference, ProcedureText.CELL, "référence de source");
        excerpt = ProcedureText.clean(excerpt, ProcedureText.CELL, "extrait de source");
    }
}
