package com.openlab.qualitos.quality.procedure.domain;

import java.time.Instant;

/** Une ligne du journal d'audit de la procédure : quand, qui, quoi. */
public record JournalEntry(Instant at, String actorName, String message) {
}
