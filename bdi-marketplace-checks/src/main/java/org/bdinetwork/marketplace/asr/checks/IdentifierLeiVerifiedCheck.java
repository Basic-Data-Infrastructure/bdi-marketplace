package org.bdinetwork.marketplace.asr.checks;

import java.util.List;
import java.util.Set;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.EvidenceTypeCatalogue;
import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.marketplace.asr.onboarding.gleif.GleifEnricher;

import io.quarkus.arc.All;

/// An [IdentifierSchemeVerifiedCheck] (`identifier.lei.verified`) over the LEI scheme `urn:iso6523:0199`.
@Singleton
public class IdentifierLeiVerifiedCheck extends IdentifierSchemeVerifiedCheck {

    /// Reads the GLEIF enricher's check type.
    ///
    /// @apiNote A LEI is verified against GLEIF, so the registration status that enricher recorded is what a verdict on
    ///          it rests on.
    @Inject
    public IdentifierLeiVerifiedCheck(@All List<EvidenceTypeCatalogue> catalogues) {
        super(new SchemeUri("urn:iso6523:0199"), Set.of(GleifEnricher.EVIDENCE_TYPE), catalogues);
    }

    @Override
    public String checkId() {
        return "identifier.lei.verified";
    }

    @Override
    public String defaultMessage() {
        return "LEI is verified";
    }
}
