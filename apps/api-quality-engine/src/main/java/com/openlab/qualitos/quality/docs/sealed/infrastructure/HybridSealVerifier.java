package com.openlab.qualitos.quality.docs.sealed.infrastructure;

import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.crypto.domain.model.SignatureEnvelope;
import com.openlab.qualitos.quality.docs.sealed.domain.SealVerifier;

/**
 * La vérification par le service de signature commun : toutes les parties de
 * l'enveloppe (Ed25519 + ML-DSA) contre les clés de confiance de la plateforme.
 * Une enveloppe illisible vaut une signature invalide, jamais une erreur qui
 * laisserait passer.
 */
public class HybridSealVerifier implements SealVerifier {

    private final HybridSignatureService signer;

    public HybridSealVerifier(HybridSignatureService signer) {
        this.signer = signer;
    }

    @Override
    public boolean verifies(byte[] message, String encodedSignature) {
        try {
            return signer.verify(message, SignatureEnvelope.decode(encodedSignature));
        } catch (RuntimeException e) {
            return false;
        }
    }
}
