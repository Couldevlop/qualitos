package com.openlab.qualitos.core.delegation.infrastructure;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.PlainHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.openlab.qualitos.core.delegation.application.DelegationPorts.DelegationClaims;
import com.openlab.qualitos.core.delegation.domain.AccessGrant;
import com.openlab.qualitos.core.delegation.domain.DelegateKind;
import com.openlab.qualitos.core.delegation.domain.DelegatedSession;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationScope;
import com.openlab.qualitos.core.delegation.domain.DelegationUnavailableException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le jeton de délégation : signé, vérifié, refusé dès qu'il ment (ADR 0158 §1-2). */
class HmacDelegationTokenAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");
    private static final byte[] CLE = new byte[32];

    static {
        Arrays.fill(CLE, (byte) 7);
    }

    private final HmacDelegationTokenAdapter adapter =
            new HmacDelegationTokenAdapter(() -> CLE, Clock.fixed(NOW, ZoneOffset.UTC));

    private static DelegatedSession session() {
        AccessGrant g = new AccessGrant(UUID.randomUUID(), UUID.randomUUID(), "Client", UUID.randomUUID(),
                "Cabinet", DelegateKind.PARTNER, UUID.randomUUID(), UUID.randomUUID(), "Jeanne",
                DelegationScope.INTERVENE, LocalDate.of(2027, 1, 1));
        return DelegatedSession.open(UUID.randomUUID(), g, NOW, ZoneOffset.UTC);
    }

    private static byte[] cleDerivee() throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(CLE, "HmacSHA256"));
        return mac.doFinal("qualitos/delegation/v1".getBytes(StandardCharsets.US_ASCII));
    }

    private static String signer(JWTClaimsSet claims, byte[] cle) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(cle));
        return jwt.serialize();
    }

    private static JWTClaimsSet.Builder claims(DelegatedSession s) {
        return new JWTClaimsSet.Builder()
                .issuer(HmacDelegationTokenAdapter.ISSUER)
                .audience(HmacDelegationTokenAdapter.AUDIENCE)
                .subject(s.accountId().toString())
                .claim("sid", s.id().toString())
                .claim("tenant_id", s.tenantId().toString())
                .claim("scope", "READ")
                .expirationTime(Date.from(NOW.plusSeconds(60)));
    }

    @Test
    @DisplayName("un jeton émis se vérifie et rend la session, le compte, le client et la portée")
    void aller_retour() {
        DelegatedSession s = session();
        DelegationClaims c = adapter.verify(adapter.issue(s));
        assertThat(c.sessionId()).isEqualTo(s.id());
        assertThat(c.accountId()).isEqualTo(s.accountId());
        assertThat(c.tenantId()).isEqualTo(s.tenantId());
        assertThat(c.scope()).isEqualTo(DelegationScope.INTERVENE);
        assertThat(c.expiresAt()).isEqualTo(s.expiresAt());
    }

    @Test
    @DisplayName("un jeton dont on a changé le client ne passe pas")
    void falsifie() {
        String jeton = adapter.issue(session());
        String[] parts = jeton.split("\\.");
        String autre = parts[0] + "." + parts[1].substring(0, parts[1].length() - 2) + "AA." + parts[2];
        assertThatThrownBy(() -> adapter.verify(autre)).isInstanceOf(DelegationRefusedException.class);
    }

    @Test
    @DisplayName("un jeton signé avec une autre clé ne passe pas")
    void autre_cle() throws Exception {
        byte[] autre = new byte[32];
        assertThatThrownBy(() -> adapter.verify(signer(claims(session()).build(), autre)))
                .isInstanceOf(DelegationRefusedException.class)
                .hasMessageContaining("falsifié");
    }

    @Test
    @DisplayName("un jeton échu ne passe pas")
    void echu() {
        DelegatedSession s = session();
        String jeton = adapter.issue(s);
        HmacDelegationTokenAdapter plusTard = new HmacDelegationTokenAdapter(() -> CLE,
                Clock.fixed(s.expiresAt(), ZoneOffset.UTC));
        assertThatThrownBy(() -> plusTard.verify(jeton))
                .isInstanceOf(DelegationRefusedException.class)
                .hasMessageContaining("expiré");
    }

    @Test
    @DisplayName("un jeton d'un autre émetteur ou d'une autre audience ne passe pas")
    void autre_emetteur() throws Exception {
        DelegatedSession s = session();
        assertThatThrownBy(() -> adapter.verify(signer(claims(s).issuer("keycloak").build(), cleDerivee())))
                .isInstanceOf(DelegationRefusedException.class).hasMessageContaining("émetteur");
        assertThatThrownBy(() -> adapter.verify(signer(claims(s).audience("autre").build(), cleDerivee())))
                .isInstanceOf(DelegationRefusedException.class).hasMessageContaining("émetteur");
        assertThatThrownBy(() -> adapter.verify(signer(claims(s).audience((String) null).build(), cleDerivee())))
                .isInstanceOf(DelegationRefusedException.class).hasMessageContaining("émetteur");
    }

    @Test
    @DisplayName("un jeton sans échéance ou incomplet ne passe pas")
    void incomplet() throws Exception {
        DelegatedSession s = session();
        assertThatThrownBy(() -> adapter.verify(signer(claims(s).expirationTime(null).build(), cleDerivee())))
                .isInstanceOf(DelegationRefusedException.class).hasMessageContaining("expiré");
        assertThatThrownBy(() -> adapter.verify(signer(claims(s).claim("sid", "pas-un-uuid").build(), cleDerivee())))
                .isInstanceOf(DelegationRefusedException.class).hasMessageContaining("incomplet");
        assertThatThrownBy(() -> adapter.verify(signer(claims(s).claim("scope", null).build(), cleDerivee())))
                .isInstanceOf(DelegationRefusedException.class).hasMessageContaining("incomplet");
    }

    @Test
    @DisplayName("un jeton non signé (« none ») ou illisible ne passe pas")
    void none_et_illisible() {
        String none = new PlainJWT(new PlainHeader(), claims(session()).build()).serialize();
        assertThatThrownBy(() -> adapter.verify(none)).isInstanceOf(DelegationRefusedException.class);
        assertThatThrownBy(() -> adapter.verify("pas.un.jeton")).isInstanceOf(DelegationRefusedException.class);
    }

    @Test
    @DisplayName("un autre algorithme HMAC n'est pas accepté")
    void autre_algorithme() throws Exception {
        byte[] longue = new byte[64];
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS512), claims(session()).build());
        jwt.sign(new MACSigner(longue));
        assertThatThrownBy(() -> adapter.verify(jwt.serialize()))
                .isInstanceOf(DelegationRefusedException.class).hasMessageContaining("non conforme");
    }

    @Test
    @DisplayName("sans clé maître : ni émission ni vérification, et aucune clé par défaut")
    void sans_cle() {
        HmacDelegationTokenAdapter sansCle = new HmacDelegationTokenAdapter(() -> {
            throw new IllegalStateException("absente");
        }, Clock.fixed(NOW, ZoneOffset.UTC));
        assertThatThrownBy(() -> sansCle.issue(session())).isInstanceOf(DelegationUnavailableException.class);
        assertThatThrownBy(() -> sansCle.verify("a.b.c")).isInstanceOf(DelegationUnavailableException.class);
    }

    @Test
    @DisplayName("une clé maître vide ne se dérive pas")
    void cle_vide() {
        HmacDelegationTokenAdapter vide = new HmacDelegationTokenAdapter(() -> new byte[0],
                Clock.fixed(NOW, ZoneOffset.UTC));
        assertThatThrownBy(() -> vide.issue(session())).isInstanceOf(DelegationUnavailableException.class);
    }
}
