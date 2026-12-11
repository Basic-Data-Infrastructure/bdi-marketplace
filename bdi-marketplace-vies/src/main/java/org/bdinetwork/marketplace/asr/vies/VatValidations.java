package org.bdinetwork.marketplace.asr.vies;

import org.bdinetwork.asr.attribute.EvidenceView;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.jspecify.annotations.Nullable;

/// The read model over persisted VIES VAT validation evidence: what a `VatValidation` evidence row says VIES answered.
/// A check reads it offline, from the evidence behind the attestation it judges.
public interface VatValidations {

    /// Returns the verdict `evidence` records.
    ///
    /// @param evidence a `VatValidation` evidence row, as the VIES step writes it
    default VatVerdict verdictOf(Evidence evidence) {
        return verdictOf(EvidenceView.of(evidence));
    }

    /// Returns the verdict `evidence` records, as a check reads it from its view.
    ///
    /// @param evidence a `VatValidation` evidence row, as the VIES step writes it
    VatVerdict verdictOf(EvidenceView evidence);

    /// The outcome of one EU VIES validation of an entity's VAT identifier.
    ///
    /// @param valid              whether VIES confirmed the VAT number
    /// @param traderName         the registered business name returned by VIES, or null if unprovided/masked
    /// @param consultationNumber the consultation proof number issued by VIES, or null
    record VatVerdict(
            boolean valid,
            @Nullable String traderName,
            @Nullable String consultationNumber) {
        public VatVerdict(boolean valid) {
            this(valid, null, null);
        }
    }
}
