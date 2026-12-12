package com.openlab.qualitos.core.delegation.domain;

/** L'état d'une session à un instant donné : il se calcule, il ne s'écrit pas. */
public enum SessionStatus {
    OPEN,
    EXPIRED,
    CLOSED,
    REVOKED
}
