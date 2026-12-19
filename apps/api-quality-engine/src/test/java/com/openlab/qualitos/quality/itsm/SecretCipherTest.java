package com.openlab.qualitos.quality.itsm;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecretCipherTest {

    /** Cles de banc construites, jamais ecrites : rien ici ne ressemble a un secret. */
    private static final String KEY = "k".repeat(SecretCipher.MIN_KEY_LENGTH + 8);
    private static final String OTHER_KEY = "j".repeat(SecretCipher.MIN_KEY_LENGTH + 8);

    private SecretCipher cipher;

    @BeforeEach
    void setup() {
        cipher = new SecretCipher(KEY);
        cipher.init();
    }

    @Test
    void encrypt_then_decrypt_roundTrip() {
        String pt = "ServiceNow-API-Token-xyzzy";
        String ct = cipher.encrypt(pt);
        assertThat(ct).isNotEqualTo(pt).isNotBlank();
        assertThat(cipher.decrypt(ct)).isEqualTo(pt);
    }

    @Test
    void encrypt_isNonDeterministic_acrossCalls() {
        // GCM IV aléatoire ⇒ même plaintext ⇒ ciphertexts différents.
        String ct1 = cipher.encrypt("same");
        String ct2 = cipher.encrypt("same");
        assertThat(ct1).isNotEqualTo(ct2);
        assertThat(cipher.decrypt(ct1)).isEqualTo("same");
        assertThat(cipher.decrypt(ct2)).isEqualTo("same");
    }

    @Test
    void encrypt_null_returnsNull() {
        assertThat(cipher.encrypt(null)).isNull();
    }

    @Test
    void decrypt_null_returnsNull() {
        assertThat(cipher.decrypt(null)).isNull();
    }

    @Test
    void decrypt_tamperedCiphertext_throws() {
        String ct = cipher.encrypt("payload");
        String tampered = ct.substring(0, ct.length() - 4) + "AAAA";
        assertThatThrownBy(() -> cipher.decrypt(tampered))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void decrypt_shortCiphertext_throws() {
        assertThatThrownBy(() -> cipher.decrypt("c2hvcnQ=")) // "short"
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void differentKeys_cannotDecrypt() {
        SecretCipher other = new SecretCipher(OTHER_KEY);
        other.init();
        String ct = cipher.encrypt("secret");
        assertThatThrownBy(() -> other.decrypt(ct))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void withoutKey_encryptAndDecrypt_failExplicitly() {
        SecretCipher absent = new SecretCipher(null);
        absent.init();
        String ct = cipher.encrypt("secret");
        assertThatThrownBy(() -> absent.encrypt("secret"))
                .isInstanceOf(ConnectorVaultUnavailableException.class)
                .hasMessageContaining("QUALITOS_ITSM_CRYPTO_KEY");
        assertThatThrownBy(() -> absent.decrypt(ct))
                .isInstanceOf(ConnectorVaultUnavailableException.class);
    }

    @Test
    void blankKey_isTreatedAsAbsent() {
        SecretCipher blank = new SecretCipher(" ".repeat(SecretCipher.MIN_KEY_LENGTH + 4));
        blank.init();
        assertThatThrownBy(() -> blank.encrypt("secret"))
                .isInstanceOf(ConnectorVaultUnavailableException.class);
    }

    @Test
    void keyShorterThanMinimum_isRefused() {
        SecretCipher shortKey = new SecretCipher("k".repeat(SecretCipher.MIN_KEY_LENGTH - 1));
        shortKey.init();
        assertThatThrownBy(() -> shortKey.encrypt("secret"))
                .isInstanceOf(ConnectorVaultUnavailableException.class);
    }

    @Test
    void keyOfExactlyMinimumLength_isAccepted() {
        SecretCipher exact = new SecretCipher("k".repeat(SecretCipher.MIN_KEY_LENGTH));
        exact.init();
        assertThat(exact.decrypt(exact.encrypt("secret"))).isEqualTo("secret");
    }

    @Test
    void withoutKey_nullValues_stayNull() {
        SecretCipher absent = new SecretCipher("");
        absent.init();
        assertThat(absent.encrypt(null)).isNull();
        assertThat(absent.decrypt(null)).isNull();
    }
}
