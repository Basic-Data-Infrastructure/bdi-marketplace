package org.bdinetwork.marketplace.asr.checks;

import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`register.manual-judgement`) for register-specific matters an administrator decides.
///
/// @apiNote Reads the request's recorded admin judgement for this check id, through the shared mechanism every
///          judgement-backed check uses.
public final class RegisterManualJudgementCheck implements OnboardingCheck {

    @Override
    public String checkId() {
        return "register.manual-judgement";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        return JudgementFinding.of(request, checkId());
    }

    /// The whole outcome is the administrator's recorded judgement for this check id.
    @Override
    public boolean restatableByAdmin() {
        return true;
    }

    @Override
    public String defaultMessage() {
        return "Manual review of register data";
    }
}
