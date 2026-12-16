package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.offboarding.application.OffboardingPorts;

import java.util.List;
import java.util.UUID;

/**
 * Efface les objets d'un client ({@code tenants/{id}/}) et ses archives
 * d'export ({@code offboarding/{id}/}), puis relit les deux préfixes : un
 * objet qui aurait survécu fait échouer l'étape plutôt que d'être compté
 * effacé. Sans stockage configuré, aucun objet n'a pu être déposé.
 */
public class StorageTenantFilesEraser implements OffboardingPorts.TenantFilesEraser {

    private static final int PAGE = 1000;

    private final ObjectStorage storage;

    public StorageTenantFilesEraser(ObjectStorage storage) {
        this.storage = storage;
    }

    @Override
    public OffboardingPorts.FilesErasure erase(UUID tenantId) {
        if (storage == null) {
            return new OffboardingPorts.FilesErasure(0, 0);
        }
        long files = eraseAll(ZipTenantArchiveAdapter.filesPrefix(tenantId));
        long archives = eraseAll(ZipTenantArchiveAdapter.archivePrefix(tenantId));
        return new OffboardingPorts.FilesErasure(files, archives);
    }

    @Override
    public boolean nothingLeft(UUID tenantId) {
        if (storage == null) {
            return true;
        }
        return storage.list(ZipTenantArchiveAdapter.filesPrefix(tenantId), null, 1).isEmpty()
                && storage.list(ZipTenantArchiveAdapter.archivePrefix(tenantId), null, 1).isEmpty();
    }

    private long eraseAll(String prefix) {
        long deleted = 0;
        List<ObjectStorage.StoredObject> page;
        while (!(page = storage.list(prefix, null, PAGE)).isEmpty()) {
            for (ObjectStorage.StoredObject o : page) {
                storage.delete(o.key());
                deleted++;
            }
            if (deleted > 0 && storage.list(prefix, null, PAGE).equals(page)) {
                throw new IllegalStateException("des objets sous " + prefix + " résistent à l'effacement");
            }
        }
        return deleted;
    }
}
