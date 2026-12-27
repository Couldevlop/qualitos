package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.nonconformity.storage.StorageDisabledException;
import com.openlab.qualitos.quality.pdca.application.EvidenceStoragePort;
import org.springframework.beans.factory.ObjectProvider;

import java.net.URL;
import java.time.Duration;

/** Les binaires des preuves dans le stockage objet de la plateforme, quand il est actif. */
class ObjectEvidenceStorage implements EvidenceStoragePort {

    private final ObjectProvider<ObjectStorage> provider;

    ObjectEvidenceStorage(ObjectProvider<ObjectStorage> provider) {
        this.provider = provider;
    }

    @Override
    public void requireAvailable() {
        storage();
    }

    @Override
    public void put(String key, String contentType, byte[] content) {
        storage().put(key, contentType, content);
    }

    @Override
    public String readUrl(String key, Duration ttl) {
        URL url = storage().presignGet(key, ttl);
        return url == null ? null : url.toString();
    }

    @Override
    public void delete(String key) {
        storage().delete(key);
    }

    private ObjectStorage storage() {
        ObjectStorage storage = provider.getIfAvailable();
        if (storage == null) {
            throw new StorageDisabledException();
        }
        return storage;
    }
}
