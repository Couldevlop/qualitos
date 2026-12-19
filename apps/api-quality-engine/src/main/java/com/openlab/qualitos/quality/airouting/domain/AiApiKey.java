package com.openlab.qualitos.quality.airouting.domain;

import java.util.regex.Pattern;

/**
 * Une clé d'API en clair, le temps de la chiffrer (ADR 0169).
 *
 * <p>Elle ne se montre jamais : {@link #toString()} la masque, et aucune exception
 * ne la cite. Ce que l'on garde lisible, c'est {@link #lastFour()} — de quoi
 * reconnaître la clé saisie sans pouvoir la reconstituer.
 *
 * <p>Les caractères admis sont l'ASCII visible, sans espace : c'est ce qu'émettent
 * les fournisseurs, et c'est ce qui peut voyager dans un en-tête HTTP. Un retour à
 * la ligne glissé dans la valeur deviendrait un en-tête de plus dans l'appel au
 * fournisseur (injection d'en-tête). La longueur minimale garantit que les quatre
 * derniers caractères affichés ne livrent qu'une petite part du secret. Les bornes
 * sont celles que l'ai-service applique à l'en-tête qu'il reçoit.
 */
public final class AiApiKey {

    public static final int MIN_LENGTH = 16;
    public static final int MAX_LENGTH = 512;

    private static final Pattern ALLOWED = Pattern.compile("[\\x21-\\x7e]+");

    private final String value;

    private AiApiKey(String value) {
        this.value = value;
    }

    /**
     * @throws InvalidAiApiKeyException si la valeur est absente, trop courte, trop
     *                                  longue ou porte un caractère non admis — sans
     *                                  jamais la citer
     */
    public static AiApiKey of(String raw) {
        String v = raw == null ? "" : raw.strip();
        if (v.length() < MIN_LENGTH || v.length() > MAX_LENGTH || !ALLOWED.matcher(v).matches()) {
            throw new InvalidAiApiKeyException();
        }
        return new AiApiKey(v);
    }

    /** La valeur, pour le chiffrement seulement. */
    public String reveal() {
        return value;
    }

    public String lastFour() {
        return value.substring(value.length() - 4);
    }

    @Override
    public String toString() {
        return "AiApiKey[****" + lastFour() + "]";
    }
}
