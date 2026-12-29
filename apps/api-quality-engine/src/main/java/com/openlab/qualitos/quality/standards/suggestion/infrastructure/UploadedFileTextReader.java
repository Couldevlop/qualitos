package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** Lit un fichier reçu avec les mêmes bornes qu'un document de la GED, sans l'enregistrer. */
@Component
public class UploadedFileTextReader implements RequirementProposalPorts.FileTextReader {

    @Override
    public Optional<List<String>> read(String contentType, byte[] content) {
        return DocumentTextExtractor.extract(contentType, content, GedDocumentContentReader.EXTRACTION_CAP_CHARS)
                .map(DocumentTextExtractor.Extracted::pages)
                .filter(pages -> pages.stream().anyMatch(p -> !p.isBlank()));
    }
}
