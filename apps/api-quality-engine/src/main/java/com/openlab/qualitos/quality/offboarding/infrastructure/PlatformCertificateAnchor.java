package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.openlab.qualitos.quality.blockchain.domain.BlockchainAnchorPort;
import com.openlab.qualitos.quality.common.TenantScope;
import com.openlab.qualitos.quality.offboarding.application.OffboardingPorts;

import java.util.UUID;

/**
 * Ancre l'empreinte d'un certificat d'effacement sur la chaîne de la
 * PLATEFORME (identifiant nul), jamais sur celle du client : après
 * l'effacement, plus rien ne s'écrit dans le moteur sous son identifiant.
 */
public class PlatformCertificateAnchor implements OffboardingPorts.CertificateAnchor {

    static final UUID PLATFORM = new UUID(0L, 0L);

    private final BlockchainAnchorPort blockchain;

    public PlatformCertificateAnchor(BlockchainAnchorPort blockchain) {
        this.blockchain = blockchain;
    }

    @Override
    public String anchor(String sha256Hex) {
        return TenantScope.callAs(PLATFORM, () -> blockchain.submitRoot(PLATFORM, sha256Hex));
    }
}
