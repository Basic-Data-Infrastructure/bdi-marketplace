package org.bdinetwork.marketplace.asr.checks;

import java.util.Set;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.AttestationType;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.ConsumedAttestation;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`register.entry-present`) that requires the company entry to be present in the external
/// business register. It judges the newest `present` attestation on the request's register identifier, from an automatic
/// register extract or one the applicant uploaded: `SATISFIED` when that evidence is approved, `FAILED` when it is
/// rejected or expired, and `PENDING` while it awaits a verdict or neither exists yet.
///
/// @apiNote A register that did not find the entry records its extract as rejected, so a not-found answer and an
///          administrator's rejection both read as `FAILED`.
@Singleton
public class RegisterEntryPresentCheck implements OnboardingCheck {

    @Override
    public String checkId() {
        return "register.entry-present";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        var extract = EnrichedAttestations.registerEntryPresence(request);
        var outcome = extract.map(read -> EnrichedAttestations.outcomeOf(read.support())).orElse(CheckOutcome.PENDING);
        return CheckFinding.of(outcome, EnrichedAttestations.asReads(extract));
    }

    /// Reads the register extract's `present` attestation, on whichever register scheme the country uses.
    @Override
    public Set<ConsumedAttestation> consumedAttestations() {
        return RegisterSchemes.attested(AttestationType.PRESENT);
    }

    /// The register extract this check reads is evidence an administrator may reject, which turns the outcome `FAILED`.
    @Override
    public boolean restatableByAdmin() {
        return true;
    }

    @Override
    public String defaultMessage() {
        return "Company entry is present in the business register";
    }
}
