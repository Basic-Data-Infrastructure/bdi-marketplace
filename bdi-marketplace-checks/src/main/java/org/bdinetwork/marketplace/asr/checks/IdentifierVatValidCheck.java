package org.bdinetwork.marketplace.asr.checks;

import java.util.List;
import java.util.Set;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.AttestationType;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.ConsumedAttestation;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`identifier.vat-valid`) that requires the request's VAT number to be valid according to EU
/// VIES. It judges the newest VIES verdict's `active` attestation on the request's VAT identifier: `SATISFIED` when that
/// verdict is approved (valid), `FAILED` when it is rejected (invalid) or expired, and `PENDING` while it awaits a
/// verdict or none is recorded. A request without a VAT identifier is `NOT_APPLICABLE`.
///
/// @apiNote The outcome is read from the verdict a prior Enrichment Run recorded, so the check makes no VIES call of
///          its own.
@Singleton
public class IdentifierVatValidCheck implements OnboardingCheck {

    @Override
    public String checkId() {
        return "identifier.vat-valid";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        boolean hasVatIdentifier = request.identifiers().stream()
                .anyMatch(id -> EnrichedAttestations.VAT_SCHEME.equals(id.identifierUri().scheme()));
        if (!hasVatIdentifier) {
            return CheckFinding.of(CheckOutcome.NOT_APPLICABLE, List.of());
        }
        var verdict = EnrichedAttestations.vatValidation(request);
        var outcome = verdict.map(read -> EnrichedAttestations.outcomeOf(read.support())).orElse(CheckOutcome.PENDING);
        return CheckFinding.of(outcome, EnrichedAttestations.asReads(verdict));
    }

    /// Reads the VIES verdict, the `active` attestation on the VAT scheme.
    @Override
    public Set<ConsumedAttestation> consumedAttestations() {
        return Set.of(new ConsumedAttestation(EnrichedAttestations.VAT_SCHEME, AttestationType.ACTIVE));
    }

    /// The VIES verdict this check reads is evidence an administrator may reject, which turns the outcome `FAILED`.
    @Override
    public boolean restatableByAdmin() {
        return true;
    }

    @Override
    public String defaultMessage() {
        return "VAT number is valid";
    }
}
