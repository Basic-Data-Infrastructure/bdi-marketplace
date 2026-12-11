package org.bdinetwork.marketplace.asr.onboarding;

import java.util.List;
import java.util.Set;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.common.SchemeMint;
import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.asr.onboarding.DerivedIdentifier;
import org.bdinetwork.asr.onboarding.EnrichmentResult;
import org.bdinetwork.asr.onboarding.EnrichmentStep;
import org.bdinetwork.asr.onboarding.EnrichmentView;
import org.bdinetwork.asr.onboarding.OnboardingRequestWriter;
import org.bdinetwork.asr.onboarding.entity.OnboardingRequest;

/// An [EnrichmentStep] that mints a Dutch company's EUID from its stored ISO 6523 `0106` (KvK) identifier and adds it
/// as a further identifier. The derivation is offline string concatenation, `"NLNHR." + kvkNumber`, minted under the BDI
/// EUID scheme `urn:bdi:legal-id:euid` via [SchemeMint].
///
/// @apiNote The EUID scheme normalises by identity, so the dot in the prefix survives minting.
@Singleton
public class NlEuidEnricher implements EnrichmentStep<DerivedIdentifier> {

    /// The evidence type this step writes for a derived EUID. [BeEuidEnricher] writes the same spelling for the Belgian
    /// derivation; the two are deliberately independent constants, so neither country plugin depends on the other.
    /// `EvidenceTypesTest` pins them equal.
    public static final String EVIDENCE_TYPE = "EuidDerivation";

    private static final SchemeUri KVK_SCHEME = new SchemeUri("urn:iso6523:0106");
    private static final SchemeUri EUID_SCHEME = new SchemeUri("urn:bdi:legal-id:euid");
    private static final String NL_EUID_PREFIX = "NLNHR.";
    private static final SchemeMint SCHEME_MINT = SchemeMint.defaults();

    private final OnboardingRequestWriter requestWriter;

    public NlEuidEnricher(OnboardingRequestWriter requestWriter) {
        this.requestWriter = requestWriter;
    }

    @Override
    public String getName() {
        return "NlEuidEnricher";
    }

    @Override
    public Set<String> producedEvidenceTypes() {
        return Set.of(EVIDENCE_TYPE);
    }

    @Override
    public EnrichmentResult<DerivedIdentifier> enrich(EnrichmentView request) {
        // Every 0106 identifier yields one EUID, in request order; a downstream guard narrows to one value per company.
        List<DerivedIdentifier> derived = request.identifiersUnder(KVK_SCHEME).stream()
                .map(kvk -> new DerivedIdentifier(SCHEME_MINT.mint(EUID_SCHEME, NL_EUID_PREFIX + kvk.value()), kvk,
                        EVIDENCE_TYPE))
                .toList();
        return new EnrichmentResult<>(derived);
    }

    /// Writes each derived EUID to the request through the core-owned [OnboardingRequestWriter].
    @Override
    public void write(List<DerivedIdentifier> survivors, OnboardingRequest request) {
        for (var derived : survivors) {
            requestWriter.writeIdentifier(request, derived.identifier(), derived.source(), derived.evidenceType(),
                    derived.note());
        }
    }
}
