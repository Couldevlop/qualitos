package com.openlab.qualitos.core.partnerbranding.domain;

/** Un consentement demandé sur un accord qui ne peut plus le recevoir. */
public class CoBrandingConflictException extends RuntimeException {

    public CoBrandingConflictException(String message) {
        super(message);
    }
}
