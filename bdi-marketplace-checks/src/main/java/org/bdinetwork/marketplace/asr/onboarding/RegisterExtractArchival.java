package org.bdinetwork.marketplace.asr.onboarding;

import org.bdinetwork.asr.attribute.EvidenceTypes;
import org.bdinetwork.asr.attribute.NewEvidence;
import org.bdinetwork.asr.attribute.RegisterExtracts;
import org.bdinetwork.asr.attribute.RegisterFacts;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.asr.onboarding.EvidenceWriter;
import org.bdinetwork.asr.onboarding.OnboardingRequestWriter;
import org.bdinetwork.asr.onboarding.entity.OnboardingRequest;

/// The register-snapshot archival the marketplace's two register enrichment steps share: both land a snapshot the same
/// way, differing only in which register they poll.
///
/// @apiNote A stateless static helper rather than a shared base class, so each step keeps its own `write` and passes the
///          core seams it holds. It is public because the two steps sit in the sibling `kvk` and `kbo` subpackages,
///          which Java package access does not span; it remains a marketplace-internal helper.
public final class RegisterExtractArchival {

    /// Why a register-extract evidence row was rejected: its [#name()] is the evidence's `reasonCode`, which the
    /// portals translate under `evidence.reasonCode.<code>`; [#reason] is the readable text stored beside it for every
    /// other reader.
    public enum ReasonCode {
        NotFoundInRegister("Not found in the register"),
        RejectedByRegister("Number rejected as invalid by the register");

        private final String reason;

        ReasonCode(String reason) {
            this.reason = reason;
        }

        /// The readable, untranslated reason recorded beside the code.
        public String reason() {
            return reason;
        }

        static ReasonCode of(RegisterFacts.Absence absence) {
            return switch (absence) {
            case NOT_FOUND -> NotFoundInRegister;
            case REJECTED_AS_INVALID -> RejectedByRegister;
            };
        }
    }

    private RegisterExtractArchival() {
        // Stateless helper: no instances.
    }

    /// Writes the register snapshot as an Evidence row on the identifier the register was consulted under, then records
    /// the register-extract row hanging off it. The recorded extract is the read model the `register.*` checks judge
    /// from.
    ///
    /// @apiNote Archival is append-only, so a discrepancy between the snapshot and the intake data surfaces through a
    ///          check such as `register.name-match`.
    /// @return the created [Evidence] row
    public static Evidence archiveRegisterExtract(
            OnboardingRequestWriter requestWriter,
            EvidenceWriter evidenceWriter,
            RegisterExtracts registerExtracts,
            OnboardingRequest request,
            RegisterFacts registerFacts) {
        var absence = registerFacts.absence();
        NewEvidence newEvidence;
        if (absence == null) {
            newEvidence = new NewEvidence(EvidenceTypes.REGISTER_EXTRACT, Evidence.Source.Automatic,
                    Evidence.Status.Approved, null);
        } else {
            var reasonCode = ReasonCode.of(absence);
            newEvidence = new NewEvidence(EvidenceTypes.REGISTER_EXTRACT, Evidence.Source.Automatic,
                    Evidence.Status.Rejected, null, reasonCode.reason(), null, reasonCode.name());
        }
        var evidence = evidenceWriter.appendEvidence(request, requestWriter.require(request, registerFacts.source()),
                newEvidence);
        registerExtracts.record(evidence, registerFacts);
        return evidence;
    }
}
