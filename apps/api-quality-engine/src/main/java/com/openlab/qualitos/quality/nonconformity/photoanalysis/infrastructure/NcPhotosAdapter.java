package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import com.openlab.qualitos.quality.authz.application.RecordScope;
import com.openlab.qualitos.quality.nonconformity.NcPhotoRepository;
import com.openlab.qualitos.quality.nonconformity.NcScope;
import com.openlab.qualitos.quality.nonconformity.NonConformityRepository;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoNotFoundException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoRef;
import com.openlab.qualitos.quality.nonconformity.NcPhoto;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.nonconformity.storage.StorageDisabledException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.UUID;

/** Les pièces jointes de l'écart, relues au stockage, dans la portée du lecteur. */
@Component
public class NcPhotosAdapter implements PhotoAnalysisPorts.NcPhotos {

    private final NcPhotoRepository photos;
    private final NonConformityRepository ncs;
    private final RecordScope scope;
    private final ObjectProvider<ObjectStorage> storage;

    public NcPhotosAdapter(NcPhotoRepository photos, NonConformityRepository ncs, RecordScope scope,
                           ObjectProvider<ObjectStorage> storage) {
        this.photos = photos;
        this.ncs = ncs;
        this.scope = scope;
        this.storage = storage;
    }

    @Override
    public boolean isVisible(UUID tenantId, UUID ncId) {
        Optional<UUID> only = NcScope.restriction(scope);
        return ncs.findByIdAndTenantId(ncId, tenantId).filter(nc -> NcScope.sees(only, nc)).isPresent();
    }

    @Override
    public Optional<PhotoRef> find(UUID tenantId, UUID ncId, UUID photoId) {
        return photo(tenantId, ncId, photoId).map(p -> new PhotoRef(p.getId(), p.getContentType()));
    }

    @Override
    public byte[] read(UUID tenantId, UUID ncId, UUID photoId) {
        NcPhoto photo = photo(tenantId, ncId, photoId).orElseThrow(() -> new PhotoNotFoundException(photoId));
        ObjectStorage store = storage.getIfAvailable();
        if (store == null) {
            throw new StorageDisabledException();
        }
        try (ObjectStorage.StoredContent content = store.open(photo.getObjectKey())) {
            return content.body().readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Optional<NcPhoto> photo(UUID tenantId, UUID ncId, UUID photoId) {
        return isVisible(tenantId, ncId)
                ? photos.findByIdAndTenantIdAndNcId(photoId, tenantId, ncId) : Optional.empty();
    }
}
