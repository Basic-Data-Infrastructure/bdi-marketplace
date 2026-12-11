package org.bdinetwork.marketplace.asr.checks;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.IdentifierView;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;
import org.bdinetwork.asr.participant.ParticipantService;

/// An [OnboardingCheck] (`identifier.available`) that requires the request's business register identifier to be free.
/// Returns `NOT_APPLICABLE` when the request carries no identifier, `FAILED` when any identifier is already held by a
/// participant other than the one this request was approved into, `SATISFIED` otherwise.
///
/// @apiNote A second onboarding request for the same identifier is allowed with a warning, and a participant holding it,
///          Active or Suspended, is what fails this check.
@Singleton
public class IdentifierAvailableCheck implements OnboardingCheck {

    private final ParticipantService participants;

    public IdentifierAvailableCheck(ParticipantService participants) {
        this.participants = participants;
    }

    @Override
    public String checkId() {
        return "identifier.available";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        return CheckFinding.of(outcome(request));
    }

    private CheckOutcome outcome(CheckView request) {
        if (request.identifiers().isEmpty()) {
            return CheckOutcome.NOT_APPLICABLE;
        }
        return request.identifiers().stream()
                .anyMatch(requested -> heldByAnotherParticipant(request, requested))
                        ? CheckOutcome.FAILED
                        : CheckOutcome.SATISFIED;
    }

    /// Returns whether a participant other than the one `request` was approved into holds `requested`.
    ///
    /// @implNote The owner test is what keeps an approved request's own identifier available to it: admission leaves the
    ///           identifier on the request that won it.
    private boolean heldByAnotherParticipant(CheckView request, IdentifierView requested) {
        return participants.isIdentifierHeldByOtherThan(requested.identifierUri(), request.participantId());
    }

    @Override
    public String defaultMessage() {
        return "This company is not yet a participant";
    }
}
