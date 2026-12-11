package org.bdinetwork.marketplace.asr.checks;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.AttestationType;
import org.bdinetwork.asr.attribute.RegisterExtracts;
import org.bdinetwork.asr.attribute.RegisterExtracts.RegisterView;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.ConsumedAttestation;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`register.active`) that requires the register to record no past registration end date for the
/// company. It judges the newest register extract's `active` attestation on the request's register identifier: `FAILED`
/// when the approved extract's end date lies before today, `SATISFIED` when that date is absent or still in the future.
///
/// @apiNote A rejected or expired extract, or one that found no entry, is `NOT_APPLICABLE` — `register.entry-present`
///          reports it — and one awaiting a verdict or not yet recorded is `PENDING`.
@Singleton
public class RegisterActiveCheck implements OnboardingCheck {

    private final RegisterExtracts registerExtracts;
    private final Clock clock;

    @Inject
    public RegisterActiveCheck(RegisterExtracts registerExtracts) {
        this(registerExtracts, Clock.systemDefaultZone());
    }

    RegisterActiveCheck(RegisterExtracts registerExtracts, Clock clock) {
        this.registerExtracts = registerExtracts;
        this.clock = clock;
    }

    @Override
    public String checkId() {
        return "register.active";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        var extract = EnrichedAttestations.registerExtract(request, AttestationType.ACTIVE);
        var outcome = extract
                .map(read -> EnrichedAttestations.judgeRegisterAnswer(read, registerExtracts, this::judge))
                .orElse(CheckOutcome.PENDING);
        return CheckFinding.of(outcome, EnrichedAttestations.asReads(extract));
    }

    private CheckOutcome judge(RegisterView answer) {
        LocalDate registrationEndDate = answer.registrationEndDate();
        if (registrationEndDate == null) {
            return CheckOutcome.SATISFIED;
        }
        return registrationEndDate.isBefore(LocalDate.now(clock)) ? CheckOutcome.FAILED : CheckOutcome.SATISFIED;
    }

    /// Reads the register extract's `active` attestation, on whichever register scheme the country uses.
    @Override
    public Set<ConsumedAttestation> consumedAttestations() {
        return RegisterSchemes.attested(AttestationType.ACTIVE);
    }

    /// The register extract this check reads is evidence an administrator may reject, which takes it out of play.
    @Override
    public boolean restatableByAdmin() {
        return true;
    }

    @Override
    public String defaultMessage() {
        return "Company is active in the business register";
    }
}
