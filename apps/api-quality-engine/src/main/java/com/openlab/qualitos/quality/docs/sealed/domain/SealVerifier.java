package com.openlab.qualitos.quality.docs.sealed.domain;

/**
 * Vérifie une signature hybride de la plateforme sur un message. Déclaré par le
 * domaine, qui s'en sert pour refuser un sceau invérifiable ; réalisé en
 * infrastructure par le service de signature commun.
 */
public interface SealVerifier {

    /**
     * @return {@code true} seulement si la signature encodée est valide sur
     *         {@code message} contre les clés de confiance de la plateforme ;
     *         {@code false} pour toute signature illisible ou invalide
     */
    boolean verifies(byte[] message, String encodedSignature);
}
