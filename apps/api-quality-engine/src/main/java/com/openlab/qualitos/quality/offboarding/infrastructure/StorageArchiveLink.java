package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.offboarding.application.OffboardingPorts;

import java.net.URL;
import java.time.Duration;

/** Lien présigné de téléchargement de l'archive, en pièce jointe. */
public class StorageArchiveLink implements OffboardingPorts.ArchiveLink {

    private final ObjectStorage storage;

    public StorageArchiveLink(ObjectStorage storage) {
        this.storage = storage;
    }

    @Override
    public URL link(String archiveKey, Duration ttl, String filename) {
        if (storage == null) {
            throw new IllegalStateException("stockage objet non configuré");
        }
        return storage.presignGet(archiveKey, ttl, filename, true);
    }
}
