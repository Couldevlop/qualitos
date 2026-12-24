package com.openlab.qualitos.quality.aigateway;

/**
 * Une image ne part pas chez un fournisseur externe : le caviardage des données
 * personnelles ne lit que du texte (§18.2 #4).
 */
public class AiExternalImageException extends RuntimeException {

    public AiExternalImageException(String provider) {
        super("Image non envoyée au fournisseur externe " + provider);
    }
}
