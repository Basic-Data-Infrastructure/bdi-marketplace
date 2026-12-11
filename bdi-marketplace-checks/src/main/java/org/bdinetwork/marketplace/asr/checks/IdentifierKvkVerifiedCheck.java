package org.bdinetwork.marketplace.asr.checks;

import java.util.List;
import java.util.Set;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.EvidenceTypeCatalogue;
import org.bdinetwork.asr.attribute.EvidenceTypes;
import org.bdinetwork.asr.common.SchemeUri;

import io.quarkus.arc.All;

/// An [IdentifierSchemeVerifiedCheck] (`identifier.kvk.verified`) over the KvK scheme `urn:iso6523:0106`.
@Singleton
public class IdentifierKvkVerifiedCheck extends IdentifierSchemeVerifiedCheck {

    /// Reads the register extract type.
    ///
    /// @apiNote The extract a KvK enrichment run archived is what a verification verdict on a KvK number rests on.
    @Inject
    public IdentifierKvkVerifiedCheck(@All List<EvidenceTypeCatalogue> catalogues) {
        super(new SchemeUri("urn:iso6523:0106"), Set.of(EvidenceTypes.REGISTER_EXTRACT), catalogues);
    }

    @Override
    public String checkId() {
        return "identifier.kvk.verified";
    }

    @Override
    public String defaultMessage() {
        return "KvK number is verified";
    }
}
