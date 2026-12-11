package org.bdinetwork.marketplace.asr.checks;

import java.util.List;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.AttestationSupport;
import org.bdinetwork.asr.attribute.AttestationType;
import org.bdinetwork.asr.attribute.AttestationView;
import org.bdinetwork.asr.attribute.EvidenceAudience;
import org.bdinetwork.asr.attribute.EvidenceService;
import org.bdinetwork.asr.onboarding.AttestationRead;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;
import org.bdinetwork.marketplace.asr.eherkenning.EHerkenningEvidenceTypes;

/// An [OnboardingCheck] (`terms.signatory-authorized.eherkenning`) for the eHerkenning path to signing authority: the
/// signer authenticated through eHerkenning, whose Machtigingenregister answer says whether they may act for the
/// company. `NOT_APPLICABLE` when the request carries no eHerkenning attestation, `SATISFIED` when an approved one
/// reports `represents`, and `FAILED` otherwise.
///
/// @apiNote Machine-determined, so not restatable by the administrator; a red is cleared by the approval override of the
///          composing `terms.signatory-authorized`. A path the applicant did not take is `NOT_APPLICABLE`, never an
///          unmet requirement. An attestation the broker round rejected, or an administrator later rejected, never
///          carries authority, whatever its `represents` flag says.
@Singleton
public class TermsSignatoryAuthorizedEherkenningCheck implements OnboardingCheck {

    /// The key under which the eHerkenning evidence details report the Machtigingenregister flag, a `Boolean`.
    private static final String REPRESENTS_DETAIL = "represents";

    private final EvidenceService evidenceService;

    @Inject
    public TermsSignatoryAuthorizedEherkenningCheck(EvidenceService evidenceService) {
        this.evidenceService = evidenceService;
    }

    @Override
    public String checkId() {
        return "terms.signatory-authorized.eherkenning";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        var reads = AttestationReads.live(AttestationReads.on(request.identifiers()),
                AttestationReads.of(EHerkenningEvidenceTypes.EVIDENCE_TYPE, AttestationType.SIGNATORY));
        if (reads.isEmpty()) {
            return CheckFinding.of(CheckOutcome.NOT_APPLICABLE, List.of());
        }
        var outcome = reads.stream().anyMatch(this::authorises) ? CheckOutcome.SATISFIED : CheckOutcome.FAILED;
        return CheckFinding.of(outcome, reads.stream().map(AttestationRead::of).toList());
    }

    private boolean authorises(AttestationView read) {
        return read.support() == AttestationSupport.Supported && Boolean.TRUE.equals(evidenceService
                .detailsOf(read.evidence().id(), EvidenceAudience.Admin).get(REPRESENTS_DETAIL));
    }

    /// A dotted key would nest under the composing check's own string message and never resolve, so the path is joined
    /// with a hyphen.
    @Override
    public String messageKey() {
        return "onboarding.evaluation.terms.signatory-authorized-eherkenning";
    }

    @Override
    public String defaultMessage() {
        return "Signatory is authorised to represent the company through eHerkenning";
    }
}
