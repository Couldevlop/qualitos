package com.openlab.qualitos.quality.airouting.domain;

/** Le modèle local n'a pas de clé d'API : en saisir une n'a pas de sens. Mappée en 400. */
public class KeylessAiProviderException extends RuntimeException {

    public KeylessAiProviderException(AiProvider provider) {
        super("Le fournisseur « " + provider.wireName() + " » n'utilise pas de clé d'API.");
    }
}
