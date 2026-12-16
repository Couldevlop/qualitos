package com.openlab.qualitos.quality.nonconformity.storage;

import java.net.URL;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Port de stockage binaire S3-compatible (MinIO/S3). Les adaptateurs ne
 * connaissent rien du domaine NC : ils manipulent des objets opaques (clé +
 * octets). La tenantisation est portée par la clé, construite en amont par le
 * service (jamais ici).
 *
 * <p>Deux implémentations : {@link S3ObjectStorage} (prod/dev MinIO, activée par
 * {@code qualitos.storage.s3.enabled=true}) et {@code InMemoryObjectStorage}
 * (tests). Quand aucune n'est active, le stockage est désactivé et les endpoints
 * photos répondent 503 (cf. {@link StorageDisabledException}).</p>
 */
public interface ObjectStorage {

    /**
     * Téléverse un objet. La taille est fournie explicitement (l'adaptateur S3
     * en a besoin pour le header Content-Length sans bufferiser entièrement).
     */
    void put(String key, String contentType, byte[] content);

    /**
     * Téléverse un objet stocké sous un encodage ({@code gzip}) : le stockage le
     * resservira avec l'en-tête {@code Content-Encoding}, et le navigateur le
     * décompressera de lui-même. {@code null} revient à {@link #put}.
     */
    void put(String key, String contentType, String contentEncoding, byte[] content);

    /**
     * Génère une URL pré-signée de lecture (GET) valable {@code ttl}.
     * L'objet n'est jamais exposé en accès public.
     */
    URL presignGet(String key, Duration ttl);

    /**
     * Comme {@link #presignGet(String, Duration)}, la réponse portant en plus son
     * nom de fichier : en pièce jointe pour un téléchargement ({@code attachment}),
     * en ligne pour un aperçu. Le nom doit déjà être assaini par l'appelant.
     */
    URL presignGet(String key, Duration ttl, String filename, boolean attachment);

    /** Supprime l'objet. Idempotent : aucune erreur si la clé n'existe pas. */
    void delete(String key);

    /**
     * Énumère les objets dont la clé commence par {@code prefix}, au plus
     * {@code limit}, en reprenant STRICTEMENT APRÈS {@code startAfter}.
     *
     * <p>Sert exclusivement au balayage des binaires orphelins : un objet écrit
     * juste avant qu'une transaction n'échoue survit à la ligne qui le
     * désignait, et devient alors invisible pour l'application — et facturé
     * indéfiniment. Sans énumération, ces objets sont indétectables : rien, dans
     * la base, ne dit qu'ils existent.
     *
     * <p>{@code limit} est exigé plutôt que suggéré : un bucket de production
     * compte des dizaines de milliers d'objets, et un balayage sans borne
     * chargerait tout en mémoire pour n'en supprimer, presque toujours, aucun.
     *
     * <p>{@code startAfter} ({@code null} = depuis le début) est ce qui rend le
     * balayage REPRENABLE, et il n'est pas facultatif au sens fonctionnel : les
     * clés sont rendues en ordre binaire croissant, donc sans reprise, chaque
     * passage réexaminerait indéfiniment les mêmes {@code limit} premières clés.
     * Un tenant dont l'identifiant trie en tête et qui porte plus d'un lot de
     * preuves masquerait alors tous les orphelins des autres — sans que rien ne
     * le signale, puisqu'il n'y aurait jamais rien à supprimer.
     */
    List<StoredObject> list(String prefix, String startAfter, int limit);

    /**
     * Un objet vu côté stockage, réduit à ce que le balayage exige.
     *
     * <p>{@code lastModified} n'est pas décoratif : c'est lui qui distingue un
     * orphelin d'un objet tout juste écrit par une transaction encore ouverte.
     * Sans cette date, le balayage supprimerait des preuves en cours de dépôt.
     */
    /**
     * Ouvre un objet en lecture, tel qu'il est stocké : un objet déposé
     * compressé ({@code Content-Encoding: gzip}, ADR 0094) est rendu compressé,
     * et {@link StoredContent#contentEncoding()} le dit. L'appelant ferme le flux.
     *
     * <p>Ajouté pour l'export de fin de contrat (ADR 0163) ; un stockage qui ne
     * sait pas relire ses objets le refuse.
     */
    default StoredContent open(String key) {
        throw new UnsupportedOperationException("ce stockage ne relit pas ses objets");
    }

    /**
     * Dépose un fichier local sans le charger en mémoire : l'archive de fin de
     * contrat d'un client peut dépasser ce qu'on tient en tas (ADR 0163).
     */
    default void putFile(String key, String contentType, java.nio.file.Path file) {
        throw new UnsupportedOperationException("ce stockage ne dépose pas de fichier");
    }

    /** Le contenu d'un objet ouvert en lecture. */
    record StoredContent(java.io.InputStream body, String contentEncoding, long sizeBytes)
            implements java.io.Closeable {
        @Override
        public void close() throws java.io.IOException {
            body.close();
        }
    }

    record StoredObject(String key, Instant lastModified, long sizeBytes) {}
}
