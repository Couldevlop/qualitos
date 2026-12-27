package com.openlab.qualitos.quality.pdca.application;

import java.time.Duration;

/** Ce que les preuves d'étape attendent du stockage des binaires. */
public interface EvidenceStoragePort {

    /** Lève l'exception « stockage coupé » (503) quand l'environnement n'en a pas. */
    void requireAvailable();

    void put(String key, String contentType, byte[] content);

    /** Lien de lecture à durée courte, ou {@code null} si le stockage n'a pas su en produire. */
    String readUrl(String key, Duration ttl);

    void delete(String key);
}
