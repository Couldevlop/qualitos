package com.openlab.qualitos.quality.auditlog;

/** Une combinaison de filtres que la liste du journal ne sait pas servir sans en ignorer un. */
public class AuditEventFilterException extends RuntimeException {
    public AuditEventFilterException(String msg) { super(msg); }
}
