package org.bdinetwork.marketplace.asr.checks;

import java.util.List;
import java.util.stream.Stream;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.AttestationType;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;
import org.bdinetwork.marketplace.asr.document.DocumentEvidenceTypes;

/// An [OnboardingCheck] (`terms.signatory-authorized.mandate`) for the document path to signing authority: the
/// applicant uploaded a mandate, and the administrator decides whether it authorises the signer. `NOT_APPLICABLE` when
/// the request carries no mandate, otherwise the administrator's recorded judgement for this check id: `SATISFIED` when
/// approved, `FAILED` when rejected and `AWAITING_JUDGEMENT` while none is in force.
///
/// @apiNote Always the administrator's call, so restatable. A register extract the applicant uploaded is not a mandate
///          and leaves this path `NOT_APPLICABLE`. The finding declares the mandate attestations and the judgement.
@Singleton
public class TermsSignatoryAuthorizedMandateCheck implements OnboardingCheck {

    @Override
    public String checkId() {
        return "terms.signatory-authorized.mandate";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        var mandates = AttestationReads.liveOf(AttestationReads.on(request.identifiers()),
                AttestationReads.of(DocumentEvidenceTypes.EVIDENCE_TYPE, AttestationType.SIGNATORY));
        if (mandates.isEmpty()) {
            return CheckFinding.of(CheckOutcome.NOT_APPLICABLE, List.of());
        }
        var judgement = JudgementFinding.of(request, checkId());
        return CheckFinding.of(judgement.outcome(),
                Stream.concat(mandates.stream(), AttestationReads.declaredBy(judgement).stream()).toList());
    }

    @Override
    public boolean restatableByAdmin() {
        return true;
    }

    /// A dotted key would nest under the composing check's own string message and never resolve, so the path is joined
    /// with a hyphen.
    @Override
    public String messageKey() {
        return "onboarding.evaluation.terms.signatory-authorized-mandate";
    }

    @Override
    public String defaultMessage() {
        return "Signatory is authorised to represent the company through a mandate";
    }
}
