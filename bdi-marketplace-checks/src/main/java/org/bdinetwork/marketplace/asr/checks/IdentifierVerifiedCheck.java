package org.bdinetwork.marketplace.asr.checks;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.AttributeWithEvidence.Status;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`identifier.verified`) that aggregates the verification state of the request's identifiers,
/// read from each identifier's `validationStatus`. A decided rejection outranks an in-flight verification, so the
/// outcome is `FAILED` when any identifier is `Rejected`, `PENDING` while any is `Pending`, `SATISFIED` when all are
/// verified. A request carrying no identifiers is `NOT_APPLICABLE`.
///
/// @deprecated Superseded by static per-scheme checks
///             ([IdentifierKvkVerifiedCheck], [IdentifierKboVerifiedCheck], [IdentifierEuidVerifiedCheck], [IdentifierLeiVerifiedCheck]) per TDR-MARKETPLACE-0056.
@Deprecated(forRemoval = true)
@Singleton
public class IdentifierVerifiedCheck implements OnboardingCheck {

    @Override
    public String checkId() {
        return "identifier.verified";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        return CheckFinding.of(outcome(request));
    }

    private CheckOutcome outcome(CheckView request) {
        if (request.identifiers().isEmpty()) {
            return CheckOutcome.NOT_APPLICABLE;
        }
        var statuses = request.identifiers().stream().map(identifier -> identifier.validationStatus())
                .toList();
        if (statuses.contains(Status.Rejected)) {
            return CheckOutcome.FAILED;
        }
        if (statuses.contains(Status.Pending)) {
            return CheckOutcome.PENDING;
        }
        return CheckOutcome.SATISFIED;
    }

    @Override
    public String defaultMessage() {
        return "Registration number is verified";
    }
}
