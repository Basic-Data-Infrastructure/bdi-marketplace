package org.bdinetwork.marketplace.asr.document;

/// The evidence types this module writes, published on the module's seam (ADR-00022) so a check or evaluator outside
/// `org.bdinetwork.marketplace.asr.document` can reference it without reaching into `.internal` (`EvidenceTypes`'
/// documented ownership rule: the module that writes a type owns its constant).
public final class DocumentEvidenceTypes {

    private DocumentEvidenceTypes() {
    }

    /// The uploaded authorisation document, recorded as [org.bdinetwork.asr.attribute.entity.Evidence#type] when a
    /// participant uploads it.
    public static final String EVIDENCE_TYPE = "Mandate";

    /// A register extract the applicant uploaded as a PDF, recorded when an upload names the `register-extract` kind.
    /// It attests only that the entry is present in the register.
    public static final String REGISTER_EXTRACT_DOCUMENT = "RegisterExtractDocument";

    /// Returns whether evidence of `evidenceType` is an uploaded document this module stores.
    public static boolean isDocument(String evidenceType) {
        return EVIDENCE_TYPE.equals(evidenceType) || REGISTER_EXTRACT_DOCUMENT.equals(evidenceType);
    }
}
