package org.bdinetwork.marketplace.asr.checks;

import java.util.List;

import org.bdinetwork.asr.attribute.AttestationType;
import org.bdinetwork.asr.attribute.EvidenceTypes;
import org.bdinetwork.asr.onboarding.AttestationRead;
import org.bdinetwork.asr.onboarding.CheckView;

/// The attestation read both Terms and Conditions signature checks make: every live
/// [EvidenceTypes#TERMS_AND_CONDITIONS_SIGNATURE] attesting the request's signed-terms attribute as
/// [AttestationType#ACCEPTED].
///
/// @apiNote Shared so that `terms.signed` and `terms.signature-accepted` judge one and the same set of signatures.
final class SignatureAttestations {

    private SignatureAttestations() {
        // Stateless helper: no instances.
    }

    /// Returns the request's live accepted-signature attestations, empty when it carries no signed-terms attribute.
    static List<AttestationRead> of(CheckView request) {
        return AttestationReads.liveOf(request.signedTerms().stream(),
                AttestationReads.of(EvidenceTypes.TERMS_AND_CONDITIONS_SIGNATURE, AttestationType.ACCEPTED));
    }
}
