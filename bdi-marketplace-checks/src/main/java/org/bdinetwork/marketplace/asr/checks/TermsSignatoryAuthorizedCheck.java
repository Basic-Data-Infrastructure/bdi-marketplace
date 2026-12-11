package org.bdinetwork.marketplace.asr.checks;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`terms.signatory-authorized`) that requires the person who signed the terms to be authorised
/// to bind the legal entity. Reads the request's recorded admin judgement for this check id, through the shared
/// mechanism every judgement-backed check uses (see [RegisterManualJudgementCheck]).
@Singleton
public class TermsSignatoryAuthorizedCheck implements OnboardingCheck {

    /// The check id of the signing-authority requirement, shared by this judgement-only check and the composition that
    /// the Dutch evaluator uses in its place.
    public static final String CHECK_ID = "terms.signatory-authorized";

    @Override
    public String checkId() {
        return CHECK_ID;
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        return JudgementFinding.of(request, checkId());
    }

    /// Signing authority is the administrator's to state: nothing the register carries settles it.
    @Override
    public boolean restatableByAdmin() {
        return true;
    }

    @Override
    public String defaultMessage() {
        return "Signatory is authorised to represent the company";
    }
}
