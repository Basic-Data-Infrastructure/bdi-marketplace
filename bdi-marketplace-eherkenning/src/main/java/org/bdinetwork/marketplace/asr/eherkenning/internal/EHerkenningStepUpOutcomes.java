package org.bdinetwork.marketplace.asr.eherkenning.internal;

import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import org.bdinetwork.asr.attribute.EvidenceOutcome;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.asr.audit.Action;
import org.bdinetwork.asr.audit.AuditRecorder;
import org.bdinetwork.asr.common.Actor;
import org.bdinetwork.asr.onboarding.OnboardingTransitions;
import org.bdinetwork.asr.onboarding.dto.StepUpResultResp;
import org.jspecify.annotations.Nullable;

/// Decides the outcome of an eHerkenning step-up from the claims a broker round proved, and records it as evidence on
/// the onboarding request.
///
/// Each completed round also writes one `Evidence`/`Added` audit record carrying a [StepUpAudit] payload, in the same
/// transaction as the evidence; the admin Activities feed shows it as an eHerkenning entry, not as an evidence verdict.
///
/// @apiNote The caller vouches for `claims`; in production they come only from a verified eHerkenning token. Rejects a
///          request the actor does not own or can no longer edit. A round without a KvK number is refused with
///          [MissingKvkNumberException], before assurance is judged, and records no evidence or audit record. A round
///          below substantial assurance (LoA3) is refused with [InsufficientAssuranceException] and records no evidence.
@ApplicationScoped
public class EHerkenningStepUpOutcomes {

    private final OnboardingTransitions transitions;
    private final EHerkenningClaimVerificationProvider provider;
    private final ClaimEvidencePersister persister;
    private final EHerkenningAssurance assurance;
    private final AuditRecorder auditRecorder;

    /// The audit payload of a completed step-up: where the evidence came from and how the round ended.
    ///
    /// @param source  the validation source, `eherkenning`
    /// @param outcome `verified` when the KvK number matched, `mismatch` when it did not
    public record StepUpAudit(String source, String outcome) {
        public static final String VERIFIED = "verified";
        public static final String MISMATCH = "mismatch";
    }

    @Inject
    public EHerkenningStepUpOutcomes(
            OnboardingTransitions transitions,
            EHerkenningClaimVerificationProvider provider,
            ClaimEvidencePersister persister,
            EHerkenningAssurance assurance,
            AuditRecorder auditRecorder) {
        this.transitions = transitions;
        this.provider = provider;
        this.persister = persister;
        this.assurance = assurance;
        this.auditRecorder = auditRecorder;
    }

    @Transactional
    public StepUpResultResp complete(UUID requestId, EHerkenningClaims claims, Actor actor) {
        var request = transitions.loadEditableOwned(requestId, actor);

        // A round without a KvK claim proved nothing to match against, so it is refused before assurance is judged.
        if (claims.kvkNumber() == null || claims.kvkNumber().isBlank()) {
            throw new MissingKvkNumberException("The eHerkenning round returned no KvK number");
        }

        // A round below substantial assurance proves nothing either way, so it is refused before any evidence is written.
        assurance.requireSubstantial(claims.loa());

        // A match against any one identifier approves the step-up.
        for (var identifier : request.legalEntityIdentifiersViaJoin()) {
            var outcome = provider.complete(identifier, claims);
            if (outcome instanceof EvidenceOutcome.Matched) {
                var evidence = persister.persist(identifier, claims, Evidence.Status.Approved,
                        request.applicantUserId, request.intakeCountry);
                audit(evidence, request.applicantUserId, StepUpAudit.VERIFIED);
                return StepUpResultResp.ofMatch();
            }
        }

        // A mismatch: record the rejection against the KvK identifier, falling back to the first identifier.
        var requestIdentifiers = request.legalEntityIdentifiersViaJoin();
        var fallbackIdentifier = requestIdentifiers.stream()
                .filter(i -> i.identifierUri.scheme().equals(EHerkenningClaimVerificationProvider.KVK_SCHEME))
                .findFirst().orElseGet(() -> requestIdentifiers.iterator().next());
        var evidence = persister.persist(fallbackIdentifier, claims, Evidence.Status.Rejected,
                request.applicantUserId, request.intakeCountry);
        audit(evidence, request.applicantUserId, StepUpAudit.MISMATCH);
        return StepUpResultResp.ofMismatch();
    }

    private void audit(Evidence evidence, @Nullable UUID applicantUserId, String outcome) {
        auditRecorder.record("Evidence", evidence.id.toString(), Action.Added,
                applicantUserId != null ? applicantUserId.toString() : null, null,
                new StepUpAudit(EHerkenningClaimVerificationProvider.VALIDATION_SOURCE, outcome));
    }
}
