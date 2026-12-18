package com.openlab.qualitos.quality.procedure.application;

/**
 * Mise en page d'une procédure en PDF et en Word, dès le brouillon. Le port est
 * déclaré ici, par le service qui s'en sert ; l'infrastructure le réalise.
 */
public interface ProcedureRenderPort {

    /** Le document PDF (A4, en-tête et pied de page numérotés, schémas vectoriels). */
    byte[] renderPdf(RenderableProcedure p);

    /** Le document Word (.docx), mêmes contenus, schémas en images. */
    byte[] renderDocx(RenderableProcedure p);
}
