package org.bdinetwork.marketplace.asr.checks;

import java.util.List;
import java.util.Set;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.EvidenceTypeCatalogue;
import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.marketplace.asr.onboarding.BeEuidEnricher;
import org.bdinetwork.marketplace.asr.onboarding.NlEuidEnricher;

import io.quarkus.arc.All;

/// An [IdentifierSchemeVerifiedCheck] (`identifier.euid.verified`) over the EUID scheme `urn:bdi:legal-id:euid`.
@Singleton
public class IdentifierEuidVerifiedCheck extends IdentifierSchemeVerifiedCheck {

    /// Reads both EUID enrichers' derivation types.
    ///
    /// @apiNote An EUID is derived rather than looked up, so the derivation an enricher recorded is the evidence a
    ///          verdict on it rests on. Each enricher declares its own constant, and the two hold the same literal
    ///          today; naming both keeps this check right either way, and [Set#copyOf] folds the duplicate that
    ///          [Set#of] would reject.
    @Inject
    public IdentifierEuidVerifiedCheck(@All List<EvidenceTypeCatalogue> catalogues) {
        super(new SchemeUri("urn:bdi:legal-id:euid"),
                Set.copyOf(List.of(NlEuidEnricher.EVIDENCE_TYPE, BeEuidEnricher.EVIDENCE_TYPE)), catalogues);
    }

    @Override
    public String checkId() {
        return "identifier.euid.verified";
    }

    @Override
    public String defaultMessage() {
        return "EUID is verified";
    }
}
