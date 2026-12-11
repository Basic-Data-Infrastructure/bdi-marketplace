package org.bdinetwork.marketplace.asr.eherkenning.internal;

import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jose4j.http.Get;
import org.jose4j.jwk.HttpsJwks;
import org.jose4j.keys.resolvers.HttpsJwksVerificationKeyResolver;

import io.smallrye.jwt.util.KeyUtils;

/// Produces the [EHerkenningTokenVerifier] bean the step-up completion path consumes, from the `eherkenning.token.*`
/// configuration.
///
/// @apiNote With `eherkenning.token.public-key-location` unset there is no trusted key, and the first call refuses
///          loudly rather than yielding a verifier that would accept an unsigned token. The end-to-end test supplies a
///          self-signed key through that property. `eherkenning.token.trust-own-realm` derives the location from the
///          expected issuer instead. An `https://` location is a realm's JWKS endpoint (TDR-MARKETPLACE-0096): the
///          verifier follows the realm's key rotation, and because every client of that realm can get a token signed
///          with those keys, an issuer and an authorized party are then mandatory.
@ApplicationScoped
public class EHerkenningTokenVerifierProducer {

    private static final String JWKS_SCHEME = "https://";
    private static final String OWN_REALM_JWKS_PATH = "/protocol/openid-connect/certs";
    private static final int KEY_SET_CONNECT_TIMEOUT_MILLIS = 2_000;
    private static final int KEY_SET_READ_TIMEOUT_MILLIS = 3_000;
    private static final long KEY_SET_REFRESH_REPRIEVE_MILLIS = 60_000;
    private static final long KEY_SET_RETAIN_ON_ERROR_SECONDS = 4 * 60 * 60;

    private final Optional<String> publicKeyLocation;
    private final EHerkenningTokenVerifier.ExpectedOrigin expectedOrigin;
    private final String expectedAudience;
    private final Duration allowedSkew;
    private final EHerkenningTokenVerifier.ClaimNames claimNames;

    EHerkenningTokenVerifierProducer(
            @ConfigProperty(name = "eherkenning.token.public-key-location") Optional<String> publicKeyLocation,
            @ConfigProperty(name = "eherkenning.token.trust-own-realm", defaultValue = "false") boolean trustOwnRealm,
            @ConfigProperty(name = "eherkenning.token.expected-issuer") Optional<String> expectedIssuer,
            @ConfigProperty(name = "eherkenning.token.expected-authorized-party") Optional<String> expectedAuthorizedParty,
            @ConfigProperty(name = "eherkenning.token.expected-audience") String expectedAudience,
            @ConfigProperty(name = "eherkenning.token.allowed-skew-seconds") long allowedSkewSeconds,
            @ConfigProperty(name = "eherkenning.token.claim.kvk", defaultValue = "kvk") String kvkClaim,
            @ConfigProperty(name = "eherkenning.token.claim.loa", defaultValue = "loa") String loaClaim,
            @ConfigProperty(name = "eherkenning.token.claim.acting-subject", defaultValue = "acting_subject") String actingSubjectClaim,
            @ConfigProperty(name = "eherkenning.token.claim.represents", defaultValue = "represents") String representsClaim) {
        this.expectedOrigin = new EHerkenningTokenVerifier.ExpectedOrigin(nonBlank(expectedIssuer),
                nonBlank(expectedAuthorizedParty));
        this.publicKeyLocation = keyLocation(nonBlank(publicKeyLocation), trustOwnRealm, this.expectedOrigin);
        this.expectedAudience = expectedAudience;
        this.allowedSkew = Duration.ofSeconds(allowedSkewSeconds);
        this.claimNames = new EHerkenningTokenVerifier.ClaimNames(kvkClaim, loaClaim, actingSubjectClaim,
                representsClaim);
    }

    /// Produces the verifier from the resolved configuration.
    ///
    /// @implNote `@ApplicationScoped` keeps this lazy, so a deployment without a configured key boots and refuses when
    ///           the token endpoint is called.
    @Produces
    @ApplicationScoped
    EHerkenningTokenVerifier verifier() {
        return build(publicKeyLocation, expectedOrigin, expectedAudience, allowedSkew, claimNames);
    }

    /// Builds a verifier, trusting the key at `keyLocation` and reading each claim under the name configured in
    /// `claimNames`.
    ///
    /// @param keyLocation    an `https://` JWKS endpoint, an inline PEM, or a classpath or `file:` location the SmallRye
    ///                       key loader accepts
    /// @param expectedOrigin the issuer and authorized party the token must carry; both mandatory for a JWKS location
    /// @throws IllegalStateException    when the location is unset or blank, or the key cannot be loaded
    /// @throws IllegalArgumentException when a JWKS location comes without an issuer and an authorized party
    static EHerkenningTokenVerifier build(
            Optional<String> keyLocation,
            EHerkenningTokenVerifier.ExpectedOrigin expectedOrigin,
            String expectedAudience,
            Duration allowedSkew,
            EHerkenningTokenVerifier.ClaimNames claimNames) {
        var location = keyLocation.filter(value -> !value.isBlank()).orElseThrow(
                () -> new IllegalStateException("eherkenning.token.public-key-location is unset: the eHerkenning token "
                        + "transport (KEYC-1192) is not configured, so no transient token can be " + "verified"));
        if (location.startsWith(JWKS_SCHEME)) {
            return new EHerkenningTokenVerifier(realmKeySet(location), expectedOrigin, expectedAudience, allowedSkew,
                    claimNames);
        }
        try {
            // An inline PEM carries its own header; anything else is a resource location.
            var key = location.contains("-----BEGIN") ? KeyUtils.decodePublicKey(location)
                    : KeyUtils.readPublicKey(location);
            return new EHerkenningTokenVerifier((RSAPublicKey) key, expectedOrigin, expectedAudience, allowedSkew,
                    claimNames);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load eHerkenning trusted verification key from configured location",
                    e);
        }
    }

    /// Resolves where the trusted key comes from. With `trustOwnRealm` it is the JWKS of the realm the token must be
    /// issued by, so the key source and the issuer pin are one value and cannot drift apart (TDR-MARKETPLACE-0096).
    ///
    /// @throws IllegalStateException when `trustOwnRealm` is combined with a key location, or comes without an
    ///                               expected issuer
    static Optional<String> keyLocation(
            Optional<String> configuredLocation,
            boolean trustOwnRealm,
            EHerkenningTokenVerifier.ExpectedOrigin expectedOrigin) {
        if (!trustOwnRealm) {
            return configuredLocation;
        }
        if (configuredLocation.isPresent()) {
            throw new IllegalStateException("eherkenning.token.trust-own-realm and "
                    + "eherkenning.token.public-key-location are both set; a deployment trusts one key source");
        }
        var issuer = expectedOrigin.issuer().orElseThrow(() -> new IllegalStateException(
                "eherkenning.token.trust-own-realm needs eherkenning.token.expected-issuer: the realm's JWKS is "
                        + "derived from it"));
        return Optional.of(issuer.replaceAll("/+$", "") + OWN_REALM_JWKS_PATH);
    }

    /// A JWKS resolver bounded so the step-up path cannot hang on, hammer, or be failed by a slow key endpoint.
    ///
    /// @implNote Short timeouts bound a request waiting on a fetch. The refresh reprieve stops a stream of tokens with
    ///           unknown `kid`s from forcing a refetch more than once a minute. Retaining the cache on a failed refresh
    ///           keeps verifying with the last good key set through a short key-endpoint outage.
    static HttpsJwksVerificationKeyResolver realmKeySet(String location) {
        var get = new Get();
        get.setConnectTimeout(KEY_SET_CONNECT_TIMEOUT_MILLIS);
        get.setReadTimeout(KEY_SET_READ_TIMEOUT_MILLIS);
        var keySet = new HttpsJwks(location);
        keySet.setSimpleHttpGet(get);
        keySet.setRefreshReprieveThreshold(KEY_SET_REFRESH_REPRIEVE_MILLIS);
        keySet.setRetainCacheOnErrorDuration(KEY_SET_RETAIN_ON_ERROR_SECONDS);
        return new HttpsJwksVerificationKeyResolver(keySet);
    }

    private static Optional<String> nonBlank(Optional<String> value) {
        return value.filter(v -> !v.isBlank());
    }
}
