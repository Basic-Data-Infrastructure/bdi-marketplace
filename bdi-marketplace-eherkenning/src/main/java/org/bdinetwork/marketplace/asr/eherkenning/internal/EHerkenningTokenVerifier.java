package org.bdinetwork.marketplace.asr.eherkenning.internal;

import java.io.IOException;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.jose4j.jwa.AlgorithmConstraints;
import org.jose4j.jwa.AlgorithmConstraints.ConstraintType;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jwt.consumer.InvalidJwtException;
import org.jose4j.jwt.consumer.JwtConsumer;
import org.jose4j.jwt.consumer.JwtConsumerBuilder;
import org.jose4j.keys.resolvers.VerificationKeyResolver;

/// A verifier of the short-lived signed token that carries eHerkenning claims as transient transport. Signature,
/// algorithm (RS256 only), audience, freshness and, when configured, issuer and authorized party are checked before any
/// claim is read. A token that fails a check throws [EHerkenningTokenException] instead of returning claims, so nothing
/// from an unverified token is compared or persisted.
///
/// @apiNote Every claim value comes from the verified token payload; the verifier reads no Keycloak user attribute and
///          no OIDC userinfo. The token is a compact RS256 JWS whose claim key names are configurable, so a
///          re-configured broker facade or IdP mapper can rename them without a code change here.
public class EHerkenningTokenVerifier {

    /// The four token-payload key names each eHerkenning claim is read under. Only the key names are configurable; the
    /// values still come from the verified token.
    ///
    /// @param kvk           key carrying the KvK number, default `kvk`
    /// @param loa           key carrying the level-of-assurance value, default `loa`
    /// @param actingSubject key carrying the acting-subject pseudonym, default `acting_subject`
    /// @param represents    key carrying the representation flag, default `represents`
    public record ClaimNames(String kvk, String loa, String actingSubject, String represents) {
    }

    /// Who must have issued the token, and for which client. A signing key that a realm shares with every client proves
    /// only that the realm signed the token; these two pin it to the one realm and the one client whose tokens carry
    /// brokered eHerkenning claims (TDR-MARKETPLACE-0096).
    ///
    /// @param issuer          the required `iss`, or empty to skip the check
    /// @param authorizedParty the required `azp`, or empty to skip the check
    public record ExpectedOrigin(Optional<String> issuer, Optional<String> authorizedParty) {

        /// No issuer or authorized-party check: only for tests and dev, where the trusted key is not a realm key.
        public static final ExpectedOrigin UNCHECKED = new ExpectedOrigin(Optional.empty(), Optional.empty());
    }

    private static final String AUTHORIZED_PARTY = "azp";

    private final JwtConsumer consumer;
    private final ClaimNames claimNames;
    private final Optional<String> expectedAuthorizedParty;

    /// @param trustedKey   the only public key whose signature is accepted
    /// @param expectedAudience the audience this service requires on the token
    /// @param allowedSkew      the clock skew tolerated on the freshness checks
    public EHerkenningTokenVerifier(
            RSAPublicKey trustedKey,
            String expectedAudience,
            Duration allowedSkew,
            ClaimNames claimNames) {
        this(new JwtConsumerBuilder().setVerificationKey(trustedKey), ExpectedOrigin.UNCHECKED, expectedAudience,
                allowedSkew, claimNames);
    }

    /// @param trustedKey the only public key whose signature is accepted
    /// @param expectedOrigin the issuer and authorized party the token must carry
    public EHerkenningTokenVerifier(
            RSAPublicKey trustedKey,
            ExpectedOrigin expectedOrigin,
            String expectedAudience,
            Duration allowedSkew,
            ClaimNames claimNames) {
        this(new JwtConsumerBuilder().setVerificationKey(trustedKey), expectedOrigin, expectedAudience, allowedSkew,
                claimNames);
    }

    /// @param trustedKeys resolves the signing key from a key set (a realm's JWKS endpoint), by the token's `kid`
    /// @param expectedOrigin the issuer and authorized party the token must carry; both are mandatory, because every
    ///                       client of a realm gets tokens signed with that realm's keys
    /// @throws IllegalArgumentException when `expectedOrigin` leaves the issuer or the authorized party unchecked
    public EHerkenningTokenVerifier(
            VerificationKeyResolver trustedKeys,
            ExpectedOrigin expectedOrigin,
            String expectedAudience,
            Duration allowedSkew,
            ClaimNames claimNames) {
        this(new JwtConsumerBuilder().setVerificationKeyResolver(trustedKeys), requireBoth(expectedOrigin),
                expectedAudience, allowedSkew, claimNames);
    }

    private static ExpectedOrigin requireBoth(ExpectedOrigin expectedOrigin) {
        if (expectedOrigin.issuer().isEmpty() || expectedOrigin.authorizedParty().isEmpty()) {
            throw new IllegalArgumentException("A verifier trusting a realm's key set needs an expected issuer and an "
                    + "expected authorized party: every client of that realm gets tokens signed with its keys "
                    + "(TDR-MARKETPLACE-0096)");
        }
        return expectedOrigin;
    }

    private EHerkenningTokenVerifier(
            JwtConsumerBuilder keyedBuilder,
            ExpectedOrigin expectedOrigin,
            String expectedAudience,
            Duration allowedSkew,
            ClaimNames claimNames) {
        this.claimNames = claimNames;
        this.expectedAuthorizedParty = expectedOrigin.authorizedParty();
        keyedBuilder
                .setJwsAlgorithmConstraints(
                        new AlgorithmConstraints(ConstraintType.PERMIT, AlgorithmIdentifiers.RSA_USING_SHA256))
                .setExpectedAudience(expectedAudience).setRequireExpirationTime()
                .setAllowedClockSkewInSeconds((int) allowedSkew.toSeconds()).setRequireIssuedAt();
        expectedOrigin.issuer().ifPresent(issuer -> keyedBuilder.setExpectedIssuer(true, issuer));
        this.consumer = keyedBuilder.build();
    }

    /// Returns the token-payload claim names this verifier reads, derived from its configured [ClaimNames]. These are
    /// the only inputs a verified fact can come from.
    public Set<String> tokenClaimNames() {
        return Set.of(claimNames.kvk(), claimNames.loa(), claimNames.actingSubject(), claimNames.represents());
    }

    /// Verifies the token's signature, audience, freshness and origin, then returns the claims its payload carries.
    ///
    /// @return the eHerkenning claims, read only from the verified payload
    /// @throws EHerkenningTokenException                on any verification failure; no claim is read in that case
    /// @throws EHerkenningKeySourceUnavailableException when the key set could not be fetched, so the token was not
    ///                                                  judged at all
    public EHerkenningClaims verify(String token) {
        try {
            var claims = consumer.processToClaims(token);
            var authorizedParty = claims.getClaimValueAsString(AUTHORIZED_PARTY);
            if (expectedAuthorizedParty.isPresent() && !expectedAuthorizedParty.get().equals(authorizedParty)) {
                throw new EHerkenningTokenException(
                        "eHerkenning token failed verification: authorized party (azp) is not the expected client");
            }
            return new EHerkenningClaims(claims.getStringClaimValue(claimNames.kvk()),
                    claims.getStringClaimValue(claimNames.loa()),
                    claims.getStringClaimValue(claimNames.actingSubject()),
                    Boolean.TRUE.equals(claims.getClaimValue(claimNames.represents(), Boolean.class)));
        } catch (EHerkenningTokenException e) {
            throw e;
        } catch (InvalidJwtException e) {
            if (keySourceFailed(e)) {
                throw new EHerkenningKeySourceUnavailableException(
                        "eHerkenning verification keys could not be fetched; the token was not judged", e);
            }
            throw new EHerkenningTokenException("eHerkenning token failed verification: " + firstDetail(e), e);
        } catch (Exception e) {
            throw new EHerkenningTokenException("eHerkenning token could not be processed", e);
        }
    }

    /// A key-set resolver that cannot reach its endpoint wraps the I/O failure as the cause of its unresolvable-key
    /// error; a key set that simply holds no matching key carries no cause. Only the former is an outage.
    private static boolean keySourceFailed(InvalidJwtException e) {
        for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof IOException) {
                return true;
            }
        }
        return false;
    }

    private static String firstDetail(InvalidJwtException e) {
        List<org.jose4j.jwt.consumer.ErrorCodeValidator.Error> errors = e.getErrorDetails();
        return errors.isEmpty() ? "invalid" : errors.get(0).getErrorMessage();
    }
}
