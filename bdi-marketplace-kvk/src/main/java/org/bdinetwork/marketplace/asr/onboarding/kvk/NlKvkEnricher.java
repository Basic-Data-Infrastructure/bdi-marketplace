package org.bdinetwork.marketplace.asr.onboarding.kvk;

import java.util.List;
import java.util.Set;

import jakarta.inject.Singleton;
import jakarta.ws.rs.WebApplicationException;

import org.bdinetwork.asr.attribute.EvidenceTypes;
import org.bdinetwork.asr.attribute.RegisterExtracts;
import org.bdinetwork.asr.attribute.RegisterFacts;
import org.bdinetwork.asr.common.EnrichmentFact;
import org.bdinetwork.asr.common.IdentifierUri;
import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.asr.onboarding.EnrichmentResult;
import org.bdinetwork.asr.onboarding.EnrichmentStep;
import org.bdinetwork.asr.onboarding.EnrichmentView;
import org.bdinetwork.asr.onboarding.EvidenceWriter;
import org.bdinetwork.asr.onboarding.OnboardingRequestWriter;
import org.bdinetwork.asr.onboarding.entity.OnboardingRequest;
import org.bdinetwork.marketplace.asr.onboarding.RegisterExtractArchival;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import io.quarkus.arc.lookup.LookupUnlessProperty;

/// An [EnrichmentStep] that polls the paid KVK Basisprofiel API once per KvK source on a Dutch request. It returns the
/// register facts — official name, hoofdvestiging address, registration end date. [#write] persists them.
///
/// @apiNote This step neither derives nor stores the RSIN. How the run drives steps and guards: BDI Core's
///          `onboarding-enrichment-seam.md`.
/// @implNote Every Basisprofiel invocation lives inside [#enrich], so read paths such as `getAttributeRequirements()`,
///           checklist reads, review pages and the approve gate spend no query. The bean resolves only while
///           `kvk.api.key` is non-empty ([LookupUnlessProperty] with `lookupIfMissing = false`); without a key the
///           assembled Dutch review enricher composes no KvK step, and a review-start run reports nothing-to-run for the
///           register poll.
@Singleton
@LookupUnlessProperty(name = "kvk.api.key", stringValue = "", lookupIfMissing = false)
public class NlKvkEnricher implements EnrichmentStep<EnrichmentFact> {

    private static final SchemeUri KVK_SCHEME = new SchemeUri("urn:iso6523:0106");

    private final KvkBasisprofielClient kvk;
    private final OnboardingRequestWriter requestWriter;
    private final EvidenceWriter evidenceWriter;
    private final RegisterExtracts registerExtracts;

    public NlKvkEnricher(
            @RestClient KvkBasisprofielClient kvk,
            OnboardingRequestWriter requestWriter,
            EvidenceWriter evidenceWriter,
            RegisterExtracts registerExtracts) {
        this.kvk = kvk;
        this.requestWriter = requestWriter;
        this.evidenceWriter = evidenceWriter;
        this.registerExtracts = registerExtracts;
    }

    @Override
    public String getName() {
        return "NlKvkEnricher";
    }

    @Override
    public Set<String> producedEvidenceTypes() {
        return Set.of(EvidenceTypes.REGISTER_EXTRACT);
    }

    @Override
    public EnrichmentResult<EnrichmentFact> enrich(EnrichmentView request) {
        // One register consultation per KvK source: every 0106 identifier is looked up, in request order. Skip a KvK
        // source whose RegisterExtract has landed: the persisted facts are the ledger, so only newly-appeared sources
        // spend a paid call and the fixpoint converges. A client failure on any call propagates as this step's single
        // FAILED outcome; narrowing it is a downstream guard's job.
        List<EnrichmentFact> facts = request.identifiersUnder(KVK_SCHEME).stream()
                .filter(kvk -> !request.hasOutputFrom(EvidenceTypes.REGISTER_EXTRACT, kvk))
                .flatMap(kvk -> consultRegister(kvk).stream()).toList();
        return new EnrichmentResult<>(facts);
    }

    /// Reads the register once for one KvK source and maps the response. Register facts always follow.
    ///
    /// @implNote HTTP 404 (not found, [RegisterFacts#notFound]) and HTTP 400 (rejected as invalid by KvK, e.g. post-2008
    ///           numbers failing the 11-proef check digit, [RegisterFacts#rejectedAsInvalid]) return negative register
    ///           facts per TDR-MARKETPLACE-0065, kept apart so the admin is told which one it was. Other client failures
    ///           propagate, and the orchestrator persists them as a FAILED Enrichment Run.
    private List<EnrichmentFact> consultRegister(IdentifierUri source) {
        Basisprofiel profile;
        try {
            profile = kvk.basisprofiel(source.value());
        } catch (WebApplicationException e) {
            int status = e.getResponse().getStatus();
            if (status == 404) {
                return List.of(RegisterFacts.notFound(source));
            }
            if (status == 400) {
                return List.of(RegisterFacts.rejectedAsInvalid(source));
            }
            throw new IllegalStateException(translate(source.value(), e), e);
        }
        var facts = new RegisterFacts(
                source,
                profile.kvkNummer() != null ? profile.kvkNummer() : source.value(),
                profile.naam() == null ? "" : profile.naam(),
                profile.statutaireNaam(),
                profile.rechtsvorm().orElse(null),
                profile.vestigingsnummer().orElse(null),
                profile.hoofdvestigingAddress().orElse(null),
                profile.registrationStartDate().orElse(null),
                profile.registrationEndDate().orElse(null),
                List.of());
        return List.of(facts);
    }

    private static String translate(String kvkNummer, WebApplicationException e) {
        return switch (e.getResponse().getStatus()) {
        case 401, 403 -> "Could not access the KvK API (unauthorized or forbidden)";
        default -> "KvK API returned HTTP %d for %s".formatted(e.getResponse().getStatus(), kvkNummer);
        };
    }

    /// Persists each survivor: register facts are archived as a base `RegisterExtract` Evidence row with its
    /// specialised register-extract row hung off it via [RegisterExtracts]. No derived identifier is linked, because
    /// this step derives none.
    @Override
    public void write(List<EnrichmentFact> survivors, OnboardingRequest request) {
        for (var fact : survivors) {
            switch (fact) {
            case RegisterFacts registerFacts -> RegisterExtractArchival.archiveRegisterExtract(requestWriter,
                    evidenceWriter, registerExtracts, request, registerFacts);
            // EnrichmentFact is an open hierarchy, so the compiler cannot prove the branch above is exhaustive.
            // Throwing here surfaces a newly emitted fact kind that has no write branch as a FAILED run record,
            // recoverable via "Enrich now", instead of dropping it while the loop counts it as progress.
            default -> throw new IllegalStateException(
                    getName() + " emitted a fact kind it does not write: " + fact.getClass().getName());
            }
        }
    }
}
