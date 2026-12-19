package com.openlab.qualitos.quality.airouting.application;

/**
 * Le chiffrement des clés de fournisseur n'est pas configuré sur cette
 * installation : une clé ne sera pas enregistrée en clair. Mappée en 503.
 */
public class AiKeyVaultUnavailableException extends RuntimeException {

    public AiKeyVaultUnavailableException() {
        super("Le chiffrement des clés de fournisseur d'IA n'est pas configuré sur cette installation "
                + "(QUALITOS_AI_KEYS_SECRET_KEY). Une clé ne sera pas enregistrée en clair.");
    }
}
