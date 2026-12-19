package com.openlab.qualitos.quality.airouting.domain;

/**
 * La clé saisie n'a pas la forme d'une clé d'API. Mappée en 400.
 *
 * <p>Le message ne cite jamais la valeur refusée : une erreur de saisie se
 * retrouve dans les réponses, les traces et les journaux.
 */
public class InvalidAiApiKeyException extends RuntimeException {

    public InvalidAiApiKeyException() {
        super("La clé d'API est invalide : entre " + AiApiKey.MIN_LENGTH + " et " + AiApiKey.MAX_LENGTH
                + " caractères visibles, sans espace.");
    }
}
