package com.openlab.qualitos.quality.itsm;

/**
 * La clé de chiffrement des secrets de connecteurs n'est pas configurée sur cette
 * installation : un secret ne sera ni enregistré en clair, ni relu. Mappée en 503
 * (ADR 0170).
 */
public class ConnectorVaultUnavailableException extends RuntimeException {

    public ConnectorVaultUnavailableException() {
        super("Le chiffrement des secrets de connecteurs n'est pas configuré sur cette installation "
                + "(QUALITOS_ITSM_CRYPTO_KEY). Un secret ne sera ni enregistré en clair, ni relu.");
    }
}
