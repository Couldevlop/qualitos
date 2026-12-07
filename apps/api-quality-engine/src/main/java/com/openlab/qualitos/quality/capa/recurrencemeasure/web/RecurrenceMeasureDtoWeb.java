package com.openlab.qualitos.quality.capa.recurrencemeasure.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Ce que l'écran envoie pour confirmer, ou refuser, l'efficacité. */
public final class RecurrenceMeasureDtoWeb {

    private RecurrenceMeasureDtoWeb() {
    }

    /**
     * @param effective la réponse : « oui » ou « non ». Obligatoire — ne pas
     *                  répondre n'est pas répondre non.
     * @param observed  ce qui a été constaté. Facultatif ici : le relevé, ce
     *                  sont les récidives elles-mêmes, et elles sont en base.
     */
    public record ConfirmRequest(@NotNull Boolean effective,
                                 @Size(max = 120) String observed) {
    }
}
