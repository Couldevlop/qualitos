package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.offboarding.application.OffboardingPorts;

import java.util.UUID;

/** Supprime la collection vectorielle du client par la passerelle ai-service (jeton de service). */
public class AiRagCollectionEraser implements OffboardingPorts.RagCollectionEraser {

    private final AiGatewayClient client;

    public AiRagCollectionEraser(AiGatewayClient client) {
        this.client = client;
    }

    @Override
    public String forget(UUID tenantId) {
        return client.forgetRagCollection(tenantId);
    }
}
