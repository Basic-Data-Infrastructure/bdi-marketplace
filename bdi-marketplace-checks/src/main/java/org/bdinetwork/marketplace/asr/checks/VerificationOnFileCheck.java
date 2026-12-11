package org.bdinetwork.marketplace.asr.checks;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.AttestationSupport;
import org.bdinetwork.asr.attribute.AttestationView;
import org.bdinetwork.asr.attribute.IdentifierView;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.asr.onboarding.AttestationRead;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;
import org.bdinetwork.marketplace.asr.document.DocumentEvidenceTypes;
import org.bdinetwork.marketplace.asr.eherkenning.EHerkenningEvidenceTypes;

/// An [OnboardingCheck] (`verification.on-file`) that requires proof of control on file before submit: the newest live
/// eHerkenning evidence is matched (`Approved`), or an unflagged Mandate document is on file (live and not `Rejected` or
/// `Expired`). `SATISFIED` when either holds and `MISSING` otherwise, and `NOT_APPLICABLE` for a request with no
/// identifier, which `identifier.present` already reports and which has nothing to attach evidence to.
///
/// @apiNote Only the newest eHerkenning evidence across the request's identifiers is read, as the wizard's Step 3 gate
///          does: an earlier matched round does not count once a later one is flagged. A Mandate that was rejected or
///          expired no longer counts unless a replacement superseded it, because a superseded evidence is not live and
///          the replacement is read in its place. Whether the mandate actually authorises the signer is
///          [TermsSignatoryAuthorizedMandateCheck]'s question; this check only asks that something is on file.
@Singleton
public class VerificationOnFileCheck implements OnboardingCheck {

    @Override
    public String checkId() {
        return "verification.on-file";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        var identifiers = request.identifiers();
        if (identifiers.isEmpty()) {
            return CheckFinding.of(CheckOutcome.NOT_APPLICABLE, List.of());
        }
        var eherkenning = latestEherkenning(identifiers);
        var mandates = AttestationReads.live(AttestationReads.on(identifiers),
                AttestationReads.ofEvidenceType(DocumentEvidenceTypes.EVIDENCE_TYPE));
        var onFile = Stream.concat(
                eherkenning.stream().filter(read -> read.evidence().validationStatus() == Evidence.Status.Approved),
                mandates.stream().filter(read -> read.support() != AttestationSupport.Unsupported)).toList();
        return CheckFinding.of(onFile.isEmpty() ? CheckOutcome.MISSING : CheckOutcome.SATISFIED,
                onFile.stream().map(AttestationRead::of).toList());
    }

    /// Returns the attestations of the newest live eHerkenning evidence, which [AttestationReads#live] orders last.
    private static List<AttestationView> latestEherkenning(Collection<IdentifierView> identifiers) {
        var all = AttestationReads.live(AttestationReads.on(identifiers),
                AttestationReads.ofEvidenceType(EHerkenningEvidenceTypes.EVIDENCE_TYPE));
        if (all.isEmpty()) {
            return all;
        }
        var newest = all.getLast().evidence().id();
        return all.stream().filter(read -> newest.equals(read.evidence().id())).toList();
    }

    @Override
    public String messageKey() {
        return "onboarding.evaluation.verification-on-file";
    }

    @Override
    public String defaultMessage() {
        return "A matched eHerkenning verification or a mandate document is on file";
    }
}
