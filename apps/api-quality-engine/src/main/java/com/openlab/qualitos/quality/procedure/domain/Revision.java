package com.openlab.qualitos.quality.procedure.domain;

import java.time.LocalDate;

/** Une ligne de l'historique des révisions : version, date, nature, auteur. */
public record Revision(String version, LocalDate date, String nature, String auteur) {
}
