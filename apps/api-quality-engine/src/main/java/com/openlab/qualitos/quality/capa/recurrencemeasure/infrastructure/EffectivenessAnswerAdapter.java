package com.openlab.qualitos.quality.capa.recurrencemeasure.infrastructure;

import com.openlab.qualitos.quality.capa.CapaDto;
import com.openlab.qualitos.quality.capa.CapaService;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.EffectivenessAnswerPort;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Écrit le verdict par LE chemin qui existe déjà.
 *
 * <p>La spécification dit « l'efficacité dans la fenêtre Évaluations devient
 * Ineffective » : c'est la même donnée, et elle n'a qu'un écrivain. Un second
 * aurait fait deux réponses à une seule question — et le droit de juger, les
 * journaux et l'ancrage auraient dû être réécrits à l'identique, donc
 * divergeraient un jour.
 */
@Component
public class EffectivenessAnswerAdapter implements EffectivenessAnswerPort {

    private final CapaService capas;

    public EffectivenessAnswerAdapter(CapaService capas) {
        this.capas = capas;
    }

    @Override
    public void answer(UUID capaId, boolean effective, String observed) {
        capas.verifyEffectiveness(capaId,
                new CapaDto.EffectivenessRequest(effective, null, null, null, observed, null));
    }
}
