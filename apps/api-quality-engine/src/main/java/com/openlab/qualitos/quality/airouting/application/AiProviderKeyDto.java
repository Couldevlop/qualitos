package com.openlab.qualitos.quality.airouting.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Vues et commandes des clés de fournisseur (ADR 0169).
 *
 * <p>Aucune vue ne porte la clé ni son chiffré : une clé enregistrée ne se
 * réaffiche jamais. On montre qu'elle existe, ses quatre derniers caractères,
 * la date et l'auteur.
 */
public final class AiProviderKeyDto {

    private AiProviderKeyDto() {}

    /**
     * Poser ou remplacer une clé. {@link #toString()} la masque : un record
     * l'imprimerait sinon en entier dans la moindre trace.
     */
    public record SetCommand(String provider, String apiKey) {
        @Override
        public String toString() {
            return "SetCommand[provider=" + provider + ", apiKey=****]";
        }
    }

    /**
     * @param scope          {@code PLATFORM} ou {@code TENANT}
     * @param vaultAvailable le chiffrement est configuré : une clé peut être enregistrée
     * @param keys           un élément par fournisseur externe, dans un ordre stable
     */
    public record Listing(String scope, boolean vaultAvailable, List<KeyView> keys) {}

    /**
     * @param configured une clé est enregistrée pour ce fournisseur et cette portée
     * @param lastFour   ses quatre derniers caractères, {@code null} sans clé
     */
    public record KeyView(String provider, boolean configured, String lastFour,
                          Instant updatedAt, UUID updatedBy) {}
}
