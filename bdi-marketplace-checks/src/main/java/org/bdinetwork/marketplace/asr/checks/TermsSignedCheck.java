package org.bdinetwork.marketplace.asr.checks;

import java.util.List;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.AttestationSupport;
import org.bdinetwork.asr.onboarding.AttestationRead;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`terms.signed`) that requires the applicant to have signed the consortium terms. Returns
/// `SATISFIED` when a live signature attests the request's signed-terms attribute as accepted and is not
/// [AttestationSupport#Unsupported] — so a signature still awaiting the administrator's verdict counts — and `MISSING`
/// otherwise.
///
/// @apiNote This is the submit gate: an applicant who has signed can submit before anyone judges the signature. Whether
///          the administrator accepted it is [TermsSignatureAcceptedCheck]'s question, over the same attestations.
@Singleton
public class TermsSignedCheck implements OnboardingCheck {

    @Override
    public String checkId() {
        return "terms.signed";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        var signatures = SignatureAttestations.of(request);
        return CheckFinding.of(isSigned(signatures) ? CheckOutcome.SATISFIED : CheckOutcome.MISSING, signatures);
    }

    private static boolean isSigned(List<AttestationRead> signatures) {
        return signatures.stream().anyMatch(signature -> signature.support() != AttestationSupport.Unsupported);
    }

    @Override
    public String defaultMessage() {
        return "Terms and conditions are signed";
    }

    /// The signature this check reads is an evidence row an administrator approves or rejects, and a rejection turns
    /// the outcome to `MISSING`.
    @Override
    public boolean restatableByAdmin() {
        return true;
    }
}
