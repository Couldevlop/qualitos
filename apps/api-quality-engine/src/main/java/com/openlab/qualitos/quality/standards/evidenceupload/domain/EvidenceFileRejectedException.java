package com.openlab.qualitos.quality.standards.evidenceupload.domain;

/** Un fichier qui ne peut pas devenir une preuve : vide, ou sans nom. */
public class EvidenceFileRejectedException extends RuntimeException {

    public EvidenceFileRejectedException(String message) {
        super(message);
    }
}
