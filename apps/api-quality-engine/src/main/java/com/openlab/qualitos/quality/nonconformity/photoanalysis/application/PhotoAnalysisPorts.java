package com.openlab.qualitos.quality.nonconformity.photoanalysis.application;

import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoReading;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoRef;

import java.util.Optional;
import java.util.UUID;

/** Ce dont le cas d'usage a besoin, déclaré par lui. */
public final class PhotoAnalysisPorts {

    private PhotoAnalysisPorts() {
    }

    /** Les pièces de l'écart, dans la portée du lecteur : ce qu'il ne voit pas n'existe pas (ADR 0081). */
    public interface NcPhotos {
        boolean isVisible(UUID tenantId, UUID ncId);

        Optional<PhotoRef> find(UUID tenantId, UUID ncId, UUID photoId);

        byte[] read(UUID tenantId, UUID ncId, UUID photoId);
    }

    /** Le modèle local qui regarde la photo. */
    public interface DefectReader {
        PhotoReading read(byte[] photo);
    }

    /** Le client est épinglé sur un fournisseur externe : la photo ne part pas. */
    public static class ExternalProviderException extends RuntimeException {
        public ExternalProviderException(Throwable cause) {
            super("Photo non envoyée à un fournisseur externe", cause);
        }
    }

    /** Le modèle local installé ne lit pas les images. */
    public static class ModelWithoutImagesException extends RuntimeException {
        public ModelWithoutImagesException(Throwable cause) {
            super("Le modèle local ne lit pas les images", cause);
        }
    }

    /** Le modèle a répondu hors du format demandé. */
    public static class UnusableAnswerException extends RuntimeException {
        public UnusableAnswerException(String message) {
            super(message);
        }
    }

    /** Le fil de fond. */
    public interface Executor {
        enum Admission { ACCEPTED, FULL, TENANT_BUSY }

        Admission submit(UUID tenantId, UUID analysisId, Runnable work);
    }

    public interface TenantProvider {
        UUID requireTenantId();
    }

    public interface ActorProvider {
        UUID requireActorId();
    }
}
