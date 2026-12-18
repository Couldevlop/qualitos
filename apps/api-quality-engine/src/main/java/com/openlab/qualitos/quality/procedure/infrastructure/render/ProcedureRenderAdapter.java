package com.openlab.qualitos.quality.procedure.infrastructure.render;

import com.openlab.qualitos.quality.procedure.application.ProcedureRenderPort;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;

/** Réalise le port de rendu : le PDF par PDFBox, le Word par Apache POI. */
@Component
public class ProcedureRenderAdapter implements ProcedureRenderPort {

    private final PdfProcedureWriter pdf = new PdfProcedureWriter();
    private final DocxProcedureWriter docx = new DocxProcedureWriter();

    @Override
    public byte[] renderPdf(RenderableProcedure p) {
        Objects.requireNonNull(p, "procédure à rendre");
        try {
            return pdf.write(p);
        } catch (IOException e) {
            throw new UncheckedIOException("Rendu PDF de la proc\u00e9dure impossible", e);
        }
    }

    @Override
    public byte[] renderDocx(RenderableProcedure p) {
        Objects.requireNonNull(p, "procédure à rendre");
        try {
            return docx.write(p);
        } catch (IOException e) {
            throw new UncheckedIOException("Rendu Word de la proc\u00e9dure impossible", e);
        }
    }
}
