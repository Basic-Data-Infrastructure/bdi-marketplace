package org.bdinetwork.marketplace.asr.checks;

import java.util.List;
import java.util.Set;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.EvidenceTypeCatalogue;
import org.bdinetwork.asr.attribute.EvidenceTypes;
import org.bdinetwork.asr.common.SchemeUri;

import io.quarkus.arc.All;

/// An [IdentifierSchemeVerifiedCheck] (`identifier.kbo.verified`) over the KBO/BCE scheme `urn:iso6523:0208`.
@Singleton
public class IdentifierKboVerifiedCheck extends IdentifierSchemeVerifiedCheck {

    /// Reads the register extract type.
    ///
    /// @apiNote The extract a KBO enrichment run archived is what a verification verdict on a KBO number rests on.
    @Inject
    public IdentifierKboVerifiedCheck(@All List<EvidenceTypeCatalogue> catalogues) {
        super(new SchemeUri("urn:iso6523:0208"), Set.of(EvidenceTypes.REGISTER_EXTRACT), catalogues);
    }

    @Override
    public String checkId() {
        return "identifier.kbo.verified";
    }

    @Override
    public String defaultMessage() {
        return "KBO/BCE number is verified";
    }
}
