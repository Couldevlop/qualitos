package com.openlab.qualitos.quality.itsm;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Chiffrement symétrique AES-256-GCM des secrets ITSM stockés en DB.
 *
 * Clé maître : propriété {@code qualitos.itsm.crypto.key} (variable
 * {@code QUALITOS_ITSM_CRYPTO_KEY}), tirée d'un secret Kubernetes engendré une
 * fois par {@code deploy.sh}, dérivée par SHA-256 en clé AES-256. SANS valeur par
 * défaut (ADR 0170) : absente ou de moins de {@value #MIN_KEY_LENGTH} caractères,
 * l'application démarre, mais chiffrer comme déchiffrer lèvent
 * {@link ConnectorVaultUnavailableException} (503) — un secret n'est jamais
 * chiffré sous une clé connue de tous.
 *
 * Format ciphertext : base64( IV(12 bytes) || ciphertext+tag(GCM) ).
 */
@Component
public class SecretCipher {

    private static final int IV_LEN = 12;     // GCM recommandé
    private static final int TAG_BITS = 128;  // tag d'authenticité GCM
    /** Une clé engendrée par {@code deploy.sh} fait 44 caractères (32 octets en base64). */
    static final int MIN_KEY_LENGTH = 32;

    private static final Logger log = LoggerFactory.getLogger(SecretCipher.class);

    private final String rawKey;
    private SecretKey key;
    private final SecureRandom rng = new SecureRandom();

    public SecretCipher(@Value("${qualitos.itsm.crypto.key:}") String rawKey) {
        this.rawKey = rawKey;
    }

    @PostConstruct
    public void init() {
        // SHA-256 → 32 octets pour AES-256. Pour Vault Transit, on remplacera cette
        // dérivation par un appel au backend Transit (encrypt/decrypt par alias).
        if (rawKey == null || rawKey.strip().length() < MIN_KEY_LENGTH) {
            // Jamais la valeur, ni sa longueur exacte : seulement le constat.
            log.warn("Clé de chiffrement des secrets de connecteurs absente ou trop courte "
                    + "(QUALITOS_ITSM_CRYPTO_KEY, {} caractères minimum) : "
                    + "les connecteurs répondront 503.", MIN_KEY_LENGTH);
            this.key = null;
            return;
        }
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] derived = sha.digest(rawKey.getBytes(StandardCharsets.UTF_8));
            this.key = new SecretKeySpec(derived, "AES");
        } catch (Exception e) {
            throw new IllegalStateException("Cannot initialise SecretCipher", e);
        }
    }

    public String encrypt(String plaintext) {
        if (plaintext == null) return null;
        requireKey();
        try {
            byte[] iv = new byte[IV_LEN];
            rng.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ct = c.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            throw new IllegalStateException("Encryption failure", e);
        }
    }

    public String decrypt(String cipherB64) {
        if (cipherB64 == null) return null;
        requireKey();
        try {
            byte[] all = Base64.getDecoder().decode(cipherB64);
            if (all.length < IV_LEN + 16) throw new IllegalArgumentException("ciphertext too short");
            byte[] iv = new byte[IV_LEN];
            System.arraycopy(all, 0, iv, 0, IV_LEN);
            byte[] ct = new byte[all.length - IV_LEN];
            System.arraycopy(all, IV_LEN, ct, 0, ct.length);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return new String(c.doFinal(ct), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception e) {
            throw new IllegalStateException("Decryption failure", e);
        }
    }

    /** Hors du {@code try} : l'exception doit sortir telle quelle, pour son 503. */
    private void requireKey() {
        if (key == null) {
            throw new ConnectorVaultUnavailableException();
        }
    }
}
