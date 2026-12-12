package com.openlab.qualitos.core.delegation.infrastructure;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.openlab.qualitos.core.delegation.application.DelegationPorts.DelegationClaims;
import com.openlab.qualitos.core.delegation.application.DelegationPorts.DelegationTokens;
import com.openlab.qualitos.core.delegation.domain.DelegatedSession;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationScope;
import com.openlab.qualitos.core.delegation.domain.DelegationUnavailableException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Le jeton de délégation : un JWS HS256 émis et vérifié par {@code api-core}
 * seul (ADR 0158 §1-2).
 *
 * <p>La clé dérive de {@code QUALITOS_SECRET_KEY} par
 * {@code HMAC-SHA256(cle, "qualitos/delegation/v1")} : aucun secret nouveau à
 * distribuer, et toutes les répliques signent pareil. Sans clé, on refuse en
 * {@link DelegationUnavailableException} ; on ne signe jamais avec une clé par
 * défaut.
 *
 * <p>Le jeton ne prouve que ce qu'il dit : il désigne une session. Ce qu'elle
 * ouvre se revérifie à chaque requête, en base.
 */
public class HmacDelegationTokenAdapter implements DelegationTokens {

    static final String ISSUER = "qualitos-api-core/delegation";
    static final String AUDIENCE = "qualitos";
    static final String CLAIM_TENANT = "tenant_id";
    static final String CLAIM_SESSION = "sid";
    static final String CLAIM_SCOPE = "scope";
    private static final byte[] LIBELLE = "qualitos/delegation/v1".getBytes(StandardCharsets.US_ASCII);

    private final Supplier<byte[]> masterKey;
    private final Clock clock;

    /**
     * @param masterKey rend les 32 octets de {@code QUALITOS_SECRET_KEY}, ou lève
     *                  si la clé est absente ou malformée
     */
    public HmacDelegationTokenAdapter(Supplier<byte[]> masterKey, Clock clock) {
        this.masterKey = masterKey;
        this.clock = clock;
    }

    @Override
    public String issue(DelegatedSession session) {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject(session.accountId().toString())
                .jwtID(session.id().toString())
                .claim(CLAIM_SESSION, session.id().toString())
                .claim(CLAIM_TENANT, session.tenantId().toString())
                .claim(CLAIM_SCOPE, session.scope().name())
                .issueTime(Date.from(session.openedAt()))
                .expirationTime(Date.from(session.expiresAt()))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try {
            jwt.sign(new MACSigner(key()));
        } catch (JOSEException e) {
            throw new DelegationUnavailableException("Le jeton de délégation n'a pas pu être signé.");
        }
        return jwt.serialize();
    }

    @Override
    public DelegationClaims verify(String token) {
        byte[] cle = key();
        SignedJWT jwt;
        JWTClaimsSet claims;
        try {
            jwt = SignedJWT.parse(token);
            claims = jwt.getJWTClaimsSet();
        } catch (ParseException e) {
            throw new DelegationRefusedException("Jeton de délégation illisible.");
        }
        // L'algorithme est imposé, pas lu dans le jeton : un en-tête « none » ou
        // un autre algorithme ne doit jamais choisir la vérification.
        if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())) {
            throw new DelegationRefusedException("Jeton de délégation non conforme.");
        }
        try {
            if (!jwt.verify(new MACVerifier(cle))) {
                throw new DelegationRefusedException("Jeton de délégation falsifié.");
            }
        } catch (JOSEException e) {
            throw new DelegationRefusedException("Jeton de délégation non vérifiable.");
        }
        if (!ISSUER.equals(claims.getIssuer())
                || claims.getAudience() == null || !claims.getAudience().equals(List.of(AUDIENCE))) {
            throw new DelegationRefusedException("Jeton de délégation d'un autre émetteur.");
        }
        Date exp = claims.getExpirationTime();
        Instant now = clock.instant();
        if (exp == null || !now.isBefore(exp.toInstant())) {
            throw new DelegationRefusedException("Le jeton de délégation a expiré.");
        }
        try {
            return new DelegationClaims(
                    UUID.fromString(claims.getStringClaim(CLAIM_SESSION)),
                    UUID.fromString(claims.getSubject()),
                    UUID.fromString(claims.getStringClaim(CLAIM_TENANT)),
                    DelegationScope.valueOf(claims.getStringClaim(CLAIM_SCOPE)),
                    exp.toInstant());
        } catch (ParseException | IllegalArgumentException | NullPointerException e) {
            throw new DelegationRefusedException("Jeton de délégation incomplet.");
        }
    }

    private byte[] key() {
        byte[] maitre;
        try {
            maitre = masterKey.get();
        } catch (IllegalStateException e) {
            throw new DelegationUnavailableException(
                    "La délégation n'est pas configurée sur cette installation (QUALITOS_SECRET_KEY).");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(maitre, "HmacSHA256"));
            return mac.doFinal(LIBELLE);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new DelegationUnavailableException("La clé de délégation n'a pas pu être dérivée.");
        }
    }
}
