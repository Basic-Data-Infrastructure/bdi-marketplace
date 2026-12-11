package org.bdinetwork.marketplace.asr.checks;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`identifier.present`) that requires at least one business register identifier. Returns
/// `SATISFIED` when any identifier is present, `MISSING` otherwise.
@Singleton
public class IdentifierPresentCheck implements OnboardingCheck {

    @Override
    public String checkId() {
        return "identifier.present";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        return CheckFinding
                .of(request.identifiers().isEmpty() ? CheckOutcome.MISSING : CheckOutcome.SATISFIED);
    }

    @Override
    public String defaultMessage() {
        return "Business registration number is present";
    }
}
