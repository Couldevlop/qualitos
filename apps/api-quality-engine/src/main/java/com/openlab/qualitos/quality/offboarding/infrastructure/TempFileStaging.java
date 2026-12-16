package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.openlab.qualitos.quality.offboarding.application.OffboardingPorts;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Dépose la part d'export reçue d'api-core dans un fichier temporaire
 * ({@code java.io.tmpdir}, monté en volume inscriptible dans le pod) : elle est
 * relue par la tâche de fond, après la fin de la requête qui l'a apportée.
 */
public class TempFileStaging implements OffboardingPorts.Staging {

    @Override
    public Path stage(InputStream body) {
        try {
            Path file = Files.createTempFile("qualitos-offboarding-part-", ".zip");
            Files.copy(body, file, StandardCopyOption.REPLACE_EXISTING);
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException("part d'export illisible", e);
        }
    }

    @Override
    public void discard(Path staged) {
        try {
            Files.deleteIfExists(staged);
        } catch (IOException e) {
            throw new UncheckedIOException("fichier temporaire impossible à effacer : " + staged, e);
        }
    }
}
