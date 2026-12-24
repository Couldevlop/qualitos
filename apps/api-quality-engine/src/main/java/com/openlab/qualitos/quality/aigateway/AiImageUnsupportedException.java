package com.openlab.qualitos.quality.aigateway;

/** Le modèle local installé ne lit pas les images : il n'a pas été interrogé. */
public class AiImageUnsupportedException extends RuntimeException {

    public AiImageUnsupportedException(Throwable cause) {
        super("Le modèle local ne lit pas les images", cause);
    }
}
