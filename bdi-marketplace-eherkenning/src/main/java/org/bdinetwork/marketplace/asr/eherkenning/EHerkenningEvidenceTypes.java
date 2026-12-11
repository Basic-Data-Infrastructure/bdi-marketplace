package org.bdinetwork.marketplace.asr.eherkenning;

/// The evidence type the eHerkenning module writes, published on the module's seam (ADR-00022) so a check outside
/// `org.bdinetwork.marketplace.asr.eherkenning` can reference it without reaching into `.internal`.
public final class EHerkenningEvidenceTypes {

    private EHerkenningEvidenceTypes() {
    }

    /// The evidence type recorded for an eHerkenning step-up round.
    public static final String EVIDENCE_TYPE = "EHerkenning";
}
