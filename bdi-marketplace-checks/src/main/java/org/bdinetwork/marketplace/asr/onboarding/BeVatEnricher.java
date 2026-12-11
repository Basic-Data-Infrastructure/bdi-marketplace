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

/// An [EnrichmentStep] that mints a Belgian company's VAT number from its stored ISO 6523 `0208` (KBO/BCE) identifier
/// and adds it as a further identifier. A Belgian VAT number is the enterprise number rendered as `"BE" + <10 digits>`,
/// so the derivation is offline string concatenation, minted under the BDI VAT scheme `urn:bdi:legal-id:vat`.
///
/// @apiNote The enterprise number's mod-97 check digits are validated before minting, so a typo cannot produce a
///          plausible but wrong VAT number. A value that fails the check, or has the wrong shape, derives nothing and
///          throws nothing: a broken check digit leaves the rest of the Enrichment Run untouched.
@Singleton
public class BeVatEnricher implements EnrichmentStep<DerivedIdentifier> {

    /// The evidence type this step writes for a derived BE VAT number.
    public static final String EVIDENCE_TYPE = "VatDerivation";

    private static final String BE = "BE";
    private static final SchemeUri KBO_SCHEME = new SchemeUri("urn:iso6523:0208");
    private static final SchemeUri VAT_SCHEME = new SchemeUri("urn:bdi:legal-id:vat");
    private static final SchemeMint SCHEME_MINT = SchemeMint.defaults();
    /// Belgian enterprise number shape: 10 digits, first digit 0 (registered pre-2014) or 1 (2014+).
    private static final Pattern ENTERPRISE_NUMBER = Pattern.compile("[01]\\d{9}");

    private final OnboardingRequestWriter requestWriter;

    public BeVatEnricher(OnboardingRequestWriter requestWriter) {
        this.requestWriter = requestWriter;
    }

    @Override
    public String getName() {
        return "BeVatEnricher";
    }

    @Override
    public Set<String> producedEvidenceTypes() {
        return Set.of(EVIDENCE_TYPE);
    }

    @Override
    public EnrichmentResult<DerivedIdentifier> enrich(EnrichmentView request) {
        // Every 0208 identifier passing the mod-97 check yields one VAT number, in request order; the rest are dropped
        // silently. A downstream guard narrows to one value per company.
        List<DerivedIdentifier> derived = request.identifiersUnder(KBO_SCHEME).stream()
                .filter(kbo -> isValidEnterpriseNumber(kbo.value()))
                .map(kbo -> new DerivedIdentifier(SCHEME_MINT.mint(VAT_SCHEME, BE + kbo.value()), kbo, EVIDENCE_TYPE))
                .toList();
        return new EnrichmentResult<>(derived);
    }

    /// Returns whether `value` is a mod-97-valid Belgian enterprise number: the right shape, with its last two digits
    /// equal to `97 - (first 8 digits mod 97)`.
    private static boolean isValidEnterpriseNumber(String value) {
        if (!ENTERPRISE_NUMBER.matcher(value).matches()) {
            return false;
        }
        int body = Integer.parseInt(value.substring(0, 8));
        int checkDigits = Integer.parseInt(value.substring(8));
        return checkDigits == 97 - body % 97;
    }

    /// Writes each derived VAT number to the request through the core-owned [OnboardingRequestWriter].
    @Override
    public void write(List<DerivedIdentifier> survivors, OnboardingRequest request) {
        for (var derived : survivors) {
            requestWriter.writeIdentifier(request, derived.identifier(), derived.source(), derived.evidenceType(),
                    derived.note());
        }
    }
}
