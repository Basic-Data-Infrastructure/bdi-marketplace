package org.bdinetwork.marketplace.asr.checks;

import java.util.List;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.AttestationSupport;
import org.bdinetwork.asr.onboarding.AttestationRead;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`terms.signature-accepted`) that requires an administrator to have accepted the applicant's
/// Terms and Conditions signature. Reads the same signatures as [TermsSignedCheck], by their support: `SATISFIED` when
/// one is [AttestationSupport#Supported], `AWAITING_JUDGEMENT` when one still awaits a verdict, `MISSING` otherwise.
///
/// @apiNote The approve-time counterpart of `terms.signed`: a signed request submits while its signature is pending, and
///          this check keeps it from being approved until the signature is accepted.
@Singleton
public class TermsSignatureAcceptedCheck implements OnboardingCheck {

    @Override
    public String checkId() {
        return "terms.signature-accepted";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        var signatures = SignatureAttestations.of(request);
        return CheckFinding.of(outcomeOf(signatures), signatures);
    }

    private static CheckOutcome outcomeOf(List<AttestationRead> signatures) {
        if (hasSupport(signatures, AttestationSupport.Supported)) {
            return CheckOutcome.SATISFIED;
        }
        if (hasSupport(signatures, AttestationSupport.AwaitingJudgement)) {
            return CheckOutcome.AWAITING_JUDGEMENT;
        }
        return CheckOutcome.MISSING;
    }

    private static boolean hasSupport(List<AttestationRead> signatures, AttestationSupport support) {
        return signatures.stream().anyMatch(signature -> signature.support() == support);
    }

    @Override
    public String defaultMessage() {
        return "Terms and conditions signature is accepted";
    }

    /// The whole outcome follows the administrator's verdict on the signature evidence.
    @Override
    public boolean restatableByAdmin() {
        return true;
    }
}
