package com.openlab.qualitos.quality.airouting.infrastructure;

import com.openlab.qualitos.quality.airouting.application.AiKeyCipher;
import com.openlab.qualitos.quality.airouting.application.AiKeyVaultUnavailableException;
import com.openlab.qualitos.quality.itsm.SecretCipher;

/**
 * Le chiffrement AES-256-GCM du moteur ({@link SecretCipher}, celui des secrets
 * de connecteurs) appliqué aux clés de fournisseur d'IA — avec SA clé maître.
 *
 * <p>Pourquoi une instance à part, et non le composant des connecteurs : chacun a
 * sa clé maître (celle des connecteurs est {@code QUALITOS_ITSM_CRYPTO_KEY}, ADR
 * 0170), de sorte que la fuite ou la rotation de l'une n'atteint pas les secrets
 * chiffrés par l'autre. Ici la clé maître vient de
 * {@code qualitos.ai.provider-keys.secret-key} (variable
 * {@code QUALITOS_AI_KEYS_SECRET_KEY}), SANS valeur par défaut ; absente ou trop
 * courte, le coffre refuse d'écrire comme de relire. Rien n'est jamais stocké en
 * clair, et une clé déjà enregistrée ne se lit pas « à peu près ».
 */
public class SecretCipherAiKeyCipher implements AiKeyCipher {

    /** Une clé maître engendrée par {@code deploy.sh} fait 44 caractères (32 octets en base64). */
    static final int MIN_MASTER_KEY_LENGTH = 32;

    private final SecretCipher delegate;

    public SecretCipherAiKeyCipher(String masterKey) {
        if (masterKey == null || masterKey.strip().length() < MIN_MASTER_KEY_LENGTH) {
            this.delegate = null;
            return;
        }
        SecretCipher cipher = new SecretCipher(masterKey.strip());
        cipher.init();
        this.delegate = cipher;
    }

    @Override
    public boolean available() {
        return delegate != null;
    }

    @Override
    public String encrypt(String clear) {
        return vault().encrypt(clear);
    }

    @Override
    public String decrypt(String cipherText) {
        return vault().decrypt(cipherText);
    }

    private SecretCipher vault() {
        if (delegate == null) {
            throw new AiKeyVaultUnavailableException();
        }
        return delegate;
    }
}
