package org.bdinetwork.marketplace.asr.checks;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

import org.bdinetwork.asr.attribute.AttestationSupport;
import org.bdinetwork.asr.attribute.AttestationType;
import org.bdinetwork.asr.attribute.AttestationView;
import org.bdinetwork.asr.attribute.EvidenceTypes;
import org.bdinetwork.asr.attribute.RegisterExtracts;
import org.bdinetwork.asr.attribute.RegisterExtracts.RegisterView;
import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.asr.onboarding.AttestationRead;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.marketplace.asr.document.DocumentEvidenceTypes;

/// The attestation read the register and VAT checks make: the newest live attestation an enrichment step recorded on
/// the request's own identifier under the scheme it judges.
///
/// @apiNote Shared so that every check reading an enriched evidence type picks "the newest answer" the same way, and so
///          that a guard can find those checks by their use of this class.
final class EnrichedAttestations {

    static final SchemeUri VAT_SCHEME = new SchemeUri("urn:bdi:legal-id:vat");

    private EnrichedAttestations() {
        // Stateless helper: no instances.
    }

    /// Returns the newest live [EvidenceTypes#REGISTER_EXTRACT] attestation of `attestationType` on the request's
    /// register-scheme identifiers, empty while no register has been consulted.
    static Optional<AttestationView> registerExtract(CheckView request, String attestationType) {
        return newest(request, RegisterSchemes::contains,
                AttestationReads.of(EvidenceTypes.REGISTER_EXTRACT, attestationType));
    }

    /// Returns the newest live [AttestationType#PRESENT] attestation on the request's register-scheme identifiers from
    /// either an automatic [EvidenceTypes#REGISTER_EXTRACT] or a register extract the applicant uploaded, empty while
    /// neither exists.
    ///
    /// @apiNote Only the entry's presence reads the upload: a PDF carries no register answer for the checks that compare
    ///          one with the request, so those read [#registerExtract] alone.
    static Optional<AttestationView> registerEntryPresence(CheckView request) {
        return newest(request, RegisterSchemes::contains, AttestationReads
                .of(EvidenceTypes.REGISTER_EXTRACT, AttestationType.PRESENT)
                .or(AttestationReads.of(DocumentEvidenceTypes.REGISTER_EXTRACT_DOCUMENT, AttestationType.PRESENT)));
    }

    /// Returns the newest live [EvidenceTypes#VAT_VALIDATION] attestation, [AttestationType#ACTIVE], on the request's
    /// VAT identifiers, empty while VIES has not been consulted.
    static Optional<AttestationView> vatValidation(CheckView request) {
        return newest(request, VAT_SCHEME::equals,
                AttestationReads.of(EvidenceTypes.VAT_VALIDATION, AttestationType.ACTIVE));
    }

    /// Returns the outcome of a check whose verdict is the support itself: `SATISFIED` when supported, `FAILED` when
    /// rejected or expired, and `PENDING` while awaiting a verdict.
    static CheckOutcome outcomeOf(AttestationSupport support) {
        return switch (support) {
        case Supported -> CheckOutcome.SATISFIED;
        case AwaitingJudgement -> CheckOutcome.PENDING;
        case Unsupported -> CheckOutcome.FAILED;
        };
    }

    /// Returns the outcome of `judge` over the register answer behind `extract`, for a check that compares that answer
    /// with the request. The answer is judged only when the extract is approved and found the entry; a rejected or
    /// expired extract, or one that found none, is `NOT_APPLICABLE`, and one awaiting a verdict is `PENDING`.
    ///
    /// @apiNote An approved extract whose answer `extracts` cannot return is `PENDING` rather than judged, so a missing
    ///          register answer never reads as a match.
    static CheckOutcome judgeRegisterAnswer(
            AttestationView extract,
            RegisterExtracts extracts,
            Function<RegisterView, CheckOutcome> judge) {
        return switch (extract.support()) {
        case AwaitingJudgement -> CheckOutcome.PENDING;
        case Unsupported -> CheckOutcome.NOT_APPLICABLE;
        case Supported -> extracts.extractOf(extract.evidence().id())
                .map(answer -> answer.entryFound() ? judge.apply(answer) : CheckOutcome.NOT_APPLICABLE)
                .orElse(CheckOutcome.PENDING);
        };
    }

    /// Returns `read` as the list a [org.bdinetwork.asr.onboarding.CheckFinding] carries: empty when nothing was found.
    static List<AttestationRead> asReads(Optional<AttestationView> read) {
        return read.map(found -> List.of(AttestationRead.of(found))).orElse(List.of());
    }

    private static Optional<AttestationView> newest(
            CheckView request,
            Predicate<SchemeUri> schemes,
            Predicate<AttestationView> selected) {
        var identifiers = request.identifiers().stream()
                .filter(identifier -> schemes.test(identifier.identifierUri().scheme())).toList();
        var reads = AttestationReads.live(AttestationReads.on(identifiers), selected);
        return reads.isEmpty() ? Optional.empty() : Optional.of(reads.getLast());
    }
}
