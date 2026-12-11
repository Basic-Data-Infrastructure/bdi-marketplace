package org.bdinetwork.marketplace.asr.onboarding;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.common.SchemeMint;
import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.asr.onboarding.DerivedIdentifier;
import org.bdinetwork.asr.onboarding.EnrichmentResult;
import org.bdinetwork.asr.onboarding.EnrichmentStep;
import org.bdinetwork.asr.onboarding.EnrichmentView;
import org.bdinetwork.asr.onboarding.OnboardingRequestWriter;
import org.bdinetwork.asr.onboarding.entity.OnboardingRequest;

/// An [EnrichmentStep] that mints a Belgian company's EUID from its stored ISO 6523 `0208` (KBO/BCE) identifier and
/// adds it as a further identifier. The derivation is offline string formatting: the 10-digit KBO number is grouped
/// 4-3-3 with dots, `"BEKBOBCE." + "0108.000.986"`, and minted under the BDI EUID scheme `urn:bdi:legal-id:euid` via
/// [SchemeMint]. A stored `0208` value that is not exactly 10 digits starting with 0 or 1 derives no EUID.
///
/// @apiNote The EUID scheme normalises by identity, so the dots survive minting. The source KBO identifier and the
///          derived VAT number stay undotted.
@Singleton
public class BeEuidEnricher implements EnrichmentStep<DerivedIdentifier> {

    /// The evidence type this step writes for a derived EUID. [NlEuidEnricher] writes the same spelling for the Dutch
    /// derivation; the two are deliberately independent constants, so neither country plugin depends on the other.
    /// `EvidenceTypesTest` pins them equal.
    public static final String EVIDENCE_TYPE = "EuidDerivation";

    private static final SchemeUri KBO_SCHEME = new SchemeUri("urn:iso6523:0208");
    private static final SchemeUri EUID_SCHEME = new SchemeUri("urn:bdi:legal-id:euid");
    private static final String BE_EUID_PREFIX = "BEKBOBCE.";
    private static final Pattern KBO_DIGITS = Pattern.compile("[01]\\d{9}");
    private static final SchemeMint SCHEME_MINT = SchemeMint.defaults();

    private final OnboardingRequestWriter requestWriter;

    public BeEuidEnricher(OnboardingRequestWriter requestWriter) {
        this.requestWriter = requestWriter;
    }

    @Override
    public String getName() {
        return "BeEuidEnricher";
    }

    @Override
    public Set<String> producedEvidenceTypes() {
        return Set.of(EVIDENCE_TYPE);
    }

    @Override
    public EnrichmentResult<DerivedIdentifier> enrich(EnrichmentView request) {
        // Every 0208 identifier of 10 digits starting with 0 or 1 yields one EUID, in request order; a downstream guard
        // narrows to one value per company.
        List<DerivedIdentifier> derived = request.identifiersUnder(KBO_SCHEME).stream()
                .filter(kbo -> KBO_DIGITS.matcher(kbo.value()).matches())
                .map(kbo -> new DerivedIdentifier(
                        SCHEME_MINT.mint(EUID_SCHEME, BE_EUID_PREFIX + dotted(kbo.value())), kbo, EVIDENCE_TYPE))
                .toList();
        return new EnrichmentResult<>(derived);
    }

    private static String dotted(String kbo) {
        return kbo.substring(0, 4) + "." + kbo.substring(4, 7) + "." + kbo.substring(7);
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
