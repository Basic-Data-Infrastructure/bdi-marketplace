package org.bdinetwork.marketplace.asr.eherkenning.internal;

import org.jspecify.annotations.Nullable;

/// The broker-neutral eHerkenning facts one brokered login asserts. On the token path the claims come from a token
/// [EHerkenningTokenVerifier] has verified; on the stubbed path they come from the step-up request body.
///
/// @param kvkNumber              the LegalSubjectID, a bare KvK number (NL origin)
/// @param loa                    the assurance class (`loa3` = EH3 / eIDAS Substantial, `loa4` = EH4 / eIDAS High)
/// @param actingSubjectPseudonym the acting person's per-service-provider pseudonym, not a name
/// @param represents             the Machtigingenregister flag: the acting person may act for this company
public record EHerkenningClaims(
        @Nullable String kvkNumber,
        @Nullable String loa,
        @Nullable String actingSubjectPseudonym,
        boolean represents) {
}
