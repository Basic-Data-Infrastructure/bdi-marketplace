package org.bdinetwork.marketplace.asr.checks;

import java.util.stream.Stream;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`terms.signatory-authorized`) that requires the person who signed the terms to be authorised
/// to bind the legal entity, by at least one of two paths: [TermsSignatoryAuthorizedEherkenningCheck] and
/// [TermsSignatoryAuthorizedMandateCheck].
///
/// An administrator's recorded judgement on this check id wins: approved is `SATISFIED`, rejected is `FAILED`. Otherwise
/// `SATISFIED` when either path is, else `AWAITING_JUDGEMENT` when either path awaits one, else `FAILED` when either
/// path failed, else `MISSING` (both paths `NOT_APPLICABLE`).
///
/// @apiNote Declares the attestations both paths read, plus the judgement in force on its own id. Restatable, because
///          the administrator can state the outcome directly.
@Singleton
public class TermsSignatoryAuthorizedCompositionCheck implements OnboardingCheck {

    private final TermsSignatoryAuthorizedEherkenningCheck eherkenning;
    private final TermsSignatoryAuthorizedMandateCheck mandate;

    @Inject
    public TermsSignatoryAuthorizedCompositionCheck(
            TermsSignatoryAuthorizedEherkenningCheck eherkenning,
            TermsSignatoryAuthorizedMandateCheck mandate) {
        this.eherkenning = eherkenning;
        this.mandate = mandate;
    }

    @Override
    public String checkId() {
        return TermsSignatoryAuthorizedCheck.CHECK_ID;
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        var judgement = JudgementFinding.of(request, checkId());
        var eherkenningFinding = eherkenning.evaluate(request);
        var mandateFinding = mandate.evaluate(request);
        var reads = Stream.of(eherkenningFinding, mandateFinding, judgement)
                .flatMap(finding -> AttestationReads.declaredBy(finding).stream()).toList();
        return CheckFinding.of(outcomeOf(judgement.outcome(), eherkenningFinding.outcome(), mandateFinding.outcome()),
                reads);
    }

    private static CheckOutcome outcomeOf(CheckOutcome judged, CheckOutcome eherkenning, CheckOutcome mandate) {
        if (judged == CheckOutcome.SATISFIED || judged == CheckOutcome.FAILED) {
            return judged;
        }
        if (eherkenning == CheckOutcome.SATISFIED || mandate == CheckOutcome.SATISFIED) {
            return CheckOutcome.SATISFIED;
        }
        if (eherkenning == CheckOutcome.AWAITING_JUDGEMENT || mandate == CheckOutcome.AWAITING_JUDGEMENT) {
            return CheckOutcome.AWAITING_JUDGEMENT;
        }
        if (eherkenning == CheckOutcome.FAILED || mandate == CheckOutcome.FAILED) {
            return CheckOutcome.FAILED;
        }
        return CheckOutcome.MISSING;
    }

    /// The administrator can state the outcome directly through a judgement on this check id.
    @Override
    public boolean restatableByAdmin() {
        return true;
    }

    @Override
    public String defaultMessage() {
        return "Signatory is authorised to represent the company";
    }
}
