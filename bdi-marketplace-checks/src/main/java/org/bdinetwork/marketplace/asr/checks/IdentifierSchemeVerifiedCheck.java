package org.bdinetwork.marketplace.asr.checks;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.bdinetwork.asr.attribute.AttributeWithEvidence.Status;
import org.bdinetwork.asr.attribute.EvidenceTypeCatalogue;
import org.bdinetwork.asr.attribute.IdentifierView;
import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.ConsumedAttestation;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// Base of the per-scheme identifier verification checks (TDR-MARKETPLACE-0056): a subclass names one scheme and the
/// evidence types that verify it, and inherits the verdict, so every scheme rolls up by the same rule. The outcome reads
/// only the identifiers under that scheme — `NOT_APPLICABLE` when the request carries none, `FAILED` when any is
/// `Rejected`, `PENDING` when any is `Pending`, and `SATISFIED` when all are `Verified`.
///
/// @apiNote A decided rejection outranks an in-flight verification, which is why `Rejected` is read before `Pending`.
public abstract class IdentifierSchemeVerifiedCheck implements OnboardingCheck {

    private final SchemeUri scheme;
    private final Set<String> verificationEvidenceTypes;
    private final Set<ConsumedAttestation> consumedAttestations;

    /// @param verificationEvidenceTypes the evidence types that verify an identifier under `scheme`, and so the only
    ///                                  ones whose attestations this check reads
    /// @param catalogues                every country's catalogue, from which this check derives what it consumes
    protected IdentifierSchemeVerifiedCheck(
            SchemeUri scheme,
            Set<String> verificationEvidenceTypes,
            List<EvidenceTypeCatalogue> catalogues) {
        this.scheme = scheme;
        this.verificationEvidenceTypes = Set.copyOf(verificationEvidenceTypes);
        this.consumedAttestations = consumedOn(scheme, this.verificationEvidenceTypes, catalogues);
    }

    /// Returns the pairs on `scheme` itself that any catalogue declares for one of the verification evidence types.
    private static Set<ConsumedAttestation> consumedOn(
            SchemeUri scheme,
            Set<String> evidenceTypes,
            List<EvidenceTypeCatalogue> catalogues) {
        return catalogues.stream()
                .flatMap(catalogue -> evidenceTypes.stream().flatMap(type -> catalogue.declarationsFor(type).stream()))
                .flatMap(declaration -> ConsumedAttestation.from(declaration).stream())
                .filter(pair -> pair.scheme().equals(scheme)).collect(Collectors.toUnmodifiableSet());
    }

    /// @implNote The attestations read are those of this scheme's own identifiers whose evidence is of one of the
    ///           verification types. Other evidence recorded against the same identifier — an applicant's uploaded
    ///           document, judged on its own path — does not bear on its verification, and declaring it would claim a
    ///           basis this check never read.
    @Override
    public final CheckFinding evaluate(CheckView request) {
        var identifiers = ownSchemeIdentifiers(request).toList();
        var verifications = AttestationReads.liveOf(AttestationReads.on(identifiers),
                attestation -> verificationEvidenceTypes.contains(attestation.evidence().type()));
        return CheckFinding.of(outcomeOf(identifiers), verifications);
    }

    private static CheckOutcome outcomeOf(List<IdentifierView> identifiers) {
        var statuses = identifiers.stream().map(identifier -> identifier.validationStatus()).toList();
        if (statuses.isEmpty()) {
            return CheckOutcome.NOT_APPLICABLE;
        }
        if (statuses.contains(Status.Rejected)) {
            return CheckOutcome.FAILED;
        }
        if (statuses.contains(Status.Pending)) {
            return CheckOutcome.PENDING;
        }
        return CheckOutcome.SATISFIED;
    }

    /// The verification evidence this check reads is approved or rejected by an administrator, and the identifier's
    /// status — and so this outcome — follows that verdict.
    @Override
    public final boolean restatableByAdmin() {
        return true;
    }

    /// Returns the pairs every catalogue declares for this check's verification evidence types on its own scheme, for
    /// any country.
    @Override
    public final Set<ConsumedAttestation> consumedAttestations() {
        return consumedAttestations;
    }

    private Stream<IdentifierView> ownSchemeIdentifiers(CheckView request) {
        return request.identifiers().stream()
                .filter(identifier -> scheme.equals(identifier.identifierUri().scheme()));
    }
}
