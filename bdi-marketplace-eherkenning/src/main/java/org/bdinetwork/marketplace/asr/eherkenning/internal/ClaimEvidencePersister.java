package org.bdinetwork.marketplace.asr.eherkenning.internal;

import java.util.UUID;

import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.asr.attribute.entity.LegalEntityIdentifier;
import org.jspecify.annotations.Nullable;

/// A writer of the [Evidence] that records the outcome of one claim-verification round. An implementation persists the
/// proven claims against the [LegalEntityIdentifier] the round was about.
public interface ClaimEvidencePersister {

    /// Returns the validation source whose rounds this persister writes, such as `eherkenning`.
    String validationSource();

    /// Persists the proven claims as evidence anchored to the identifier and returns that evidence.
    ///
    /// @param claims          the claim carrier of the validation source named by [#validationSource()]
    /// @param status          the round's outcome, `Approved` for a match and `Rejected` for a mismatch
    /// @param applicantUserId the applicant the evidence is attributed to, supplied by the caller since the identifier
    ///                        itself carries no association back to the request or applicant it belongs to
    /// @param intakeCountry   the Intake Country of that request, or null while none is stamped
    Evidence persist(
            LegalEntityIdentifier identifier,
            Object claims,
            Evidence.Status status,
            @Nullable UUID applicantUserId,
            @Nullable String intakeCountry);
}
