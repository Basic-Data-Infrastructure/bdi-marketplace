package org.bdinetwork.marketplace.asr.checks;

import org.bdinetwork.asr.attribute.AttestationType;
import org.bdinetwork.asr.attribute.EvidenceTypes;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.asr.onboarding.AttestationRead;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;

/// The finding every judgement-backed [org.bdinetwork.asr.onboarding.OnboardingCheck] reports: the judged attestation
/// in force on the request's judgement attribute for that check id, read by its support.
///
/// @apiNote In force means the same as
///          [org.bdinetwork.asr.attribute.entity.OnboardingDecisionAttribute#liveJudgementEvidence()]: neither
///          soft-deleted, superseded nor [Evidence.Status#Expired]. An expired verdict is no verdict, so the check waits
///          for a new one rather than failing.
final class JudgementFinding {

    private JudgementFinding() {
        // Stateless helper: no instances.
    }

    /// Returns `SATISFIED` for an approved judgement, `FAILED` for a rejected one and `AWAITING_JUDGEMENT` for a
    /// pending one or none, with the judged attestation read.
    static CheckFinding of(CheckView request, String checkId) {
        var judged = AttestationReads.of(EvidenceTypes.ADMIN_JUDGEMENT, AttestationType.JUDGED);
        var read = AttestationReads.liveOf(request.judgementFor(checkId).stream(),
                judged.and(attestation -> attestation.evidence().validationStatus() != Evidence.Status.Expired));
        var outcome = read.stream().findFirst().map(JudgementFinding::outcomeOf)
                .orElse(CheckOutcome.AWAITING_JUDGEMENT);
        return CheckFinding.of(outcome, read);
    }

    private static CheckOutcome outcomeOf(AttestationRead judgement) {
        return switch (judgement.support()) {
        case Supported -> CheckOutcome.SATISFIED;
        case Unsupported -> CheckOutcome.FAILED;
        case AwaitingJudgement -> CheckOutcome.AWAITING_JUDGEMENT;
        };
    }
}
