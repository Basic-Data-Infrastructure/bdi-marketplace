package org.bdinetwork.marketplace.asr.onboarding.kbo;

import java.util.List;
import java.util.Set;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.EvidenceTypes;
import org.bdinetwork.asr.attribute.RegisterExtracts;
import org.bdinetwork.asr.attribute.RegisterFacts;
import org.bdinetwork.asr.common.IdentifierUri;
import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.asr.onboarding.EnrichmentResult;
import org.bdinetwork.asr.onboarding.EnrichmentStep;
import org.bdinetwork.asr.onboarding.EnrichmentView;
import org.bdinetwork.asr.onboarding.EvidenceWriter;
import org.bdinetwork.asr.onboarding.OnboardingRequestWriter;
import org.bdinetwork.asr.onboarding.entity.OnboardingRequest;
import org.bdinetwork.marketplace.asr.onboarding.RegisterExtractArchival;
import org.bdinetwork.marketplace.asr.onboarding.kbo.EnterpriseSnapshot.Denomination;
import org.jboss.logging.Logger;
import org.jspecify.annotations.Nullable;

import io.quarkus.arc.lookup.LookupUnlessProperty;

/// An [EnrichmentStep] that consults the Belgian CBE register for a Belgian request, at most once per Enrichment Run.
/// It returns the official denomination, the alternative names, the main-office address, the legal form, the
/// registration start date and a discontinued entity's cessation date. [#write] persists them as `Automatic`-source
/// Evidence.
///
/// @apiNote How the run drives steps and guards: BDI Core's `onboarding-enrichment-seam.md`.
/// @implNote The sole [CbePublicSearchClient] invocation lives inside [#enrich], so read paths such as
///           `getAttributeRequirements()`, checklist reads and the approve gate spend no paid request. The bean resolves
///           only while `cbe.kbodata.token` is non-empty ([LookupUnlessProperty] with `lookupIfMissing = false`).
///           Without that token the assembled Belgian review enricher composes no KBO step, and a review-start run
///           reports nothing-to-run for the register poll.
@Singleton
@LookupUnlessProperty(name = "cbe.kbodata.token", stringValue = "", lookupIfMissing = false)
public class BeKboEnricher implements EnrichmentStep<RegisterFacts> {

    private static final Logger LOGGER = Logger.getLogger(BeKboEnricher.class);

    private static final SchemeUri KBO_SCHEME = new SchemeUri("urn:iso6523:0208");

    /// CBE denomination type `001`, the enterprise's official name. Types `002` abbreviation, `003` trade name and
    /// `004` branch name are alternative names.
    private static final String OFFICIAL_NAME_CODE = "001";

    private final CbePublicSearchClient cbe;
    private final OnboardingRequestWriter requestWriter;
    private final EvidenceWriter evidenceWriter;
    private final RegisterExtracts registerExtracts;

    public BeKboEnricher(
            CbePublicSearchClient cbe,
            OnboardingRequestWriter requestWriter,
            EvidenceWriter evidenceWriter,
            RegisterExtracts registerExtracts) {
        this.cbe = cbe;
        this.requestWriter = requestWriter;
        this.evidenceWriter = evidenceWriter;
        this.registerExtracts = registerExtracts;
    }

    @Override
    public String getName() {
        return "BeKboEnricher";
    }

    @Override
    public Set<String> producedEvidenceTypes() {
        return Set.of(EvidenceTypes.REGISTER_EXTRACT);
    }

    @Override
    public EnrichmentResult<RegisterFacts> enrich(EnrichmentView request) {
        // Skip the paid CBE call once this KBO source's RegisterExtract has landed: the persisted facts are the
        // ledger, so the fixpoint converges without a second consultation.
        return request.identifiersUnder(KBO_SCHEME).stream()
                .filter(kbo -> !request.hasOutputFrom(EvidenceTypes.REGISTER_EXTRACT, kbo))
                .findFirst().map(this::consultRegister).orElseGet(EnrichmentResult::empty);
    }

    /// Reads the register once and maps the reply into register facts. The first `001` denomination is the official
    /// name; every other denomination becomes an alternative name, including the multilingual NL/FR/DE renderings.
    ///
    /// @implNote A client failure propagates, and the orchestrator records it as a FAILED Enrichment Run. A found
    ///           enterprise without any denomination is archived with a null official name and WARN-logged, not thrown:
    ///           CBE open data may drop a stopped entity's names while its cessation date is what `register.active` must
    ///           see, and a throw would archive nothing, so the `hasOutputFrom` skip in [#enrich] would never apply and
    ///           every later trigger would spend three paid calls to fail again. `register.name-match` then reports the
    ///           missing name as a visible discrepancy.
    private EnrichmentResult<RegisterFacts> consultRegister(IdentifierUri source) {
        var maybeSnapshot = cbe.readEnterprise(source.value());
        if (maybeSnapshot.isEmpty()) {
            return new EnrichmentResult<>(List.of(RegisterFacts.notFound(source)));
        }
        var snapshot = maybeSnapshot.get();
        var official = officialDenomination(snapshot);
        if (official == null) {
            LOGGER.warnf("Belgian register returned enterprise %s without any denomination (cessation date %s) — "
                    + "archiving the extract without an official name", source.value(), snapshot.cessationDate());
        }
        var alternativeNames = snapshot.denominations().stream().filter(denomination -> denomination != official)
                .map(Denomination::value).toList();
        var facts = new RegisterFacts(
                source,
                snapshot.enterpriseNumber() != null ? snapshot.enterpriseNumber() : source.value(),
                official != null ? official.value() : null,
                null,
                snapshot.legalForm(),
                null,
                snapshot.addressLine(),
                snapshot.startDate(),
                snapshot.cessationDate(),
                alternativeNames);
        return new EnrichmentResult<>(List.of(facts));
    }

    /// Returns the first `001` denomination, falling back to the first denomination of any type.
    ///
    /// @return the official name, or null when the reply carried no denomination at all
    private static @Nullable Denomination officialDenomination(EnterpriseSnapshot snapshot) {
        return snapshot.denominations().stream().filter(d -> OFFICIAL_NAME_CODE.equals(d.typeCode())).findFirst()
                .orElseGet(() -> snapshot.denominations().stream().findFirst().orElse(null));
    }

    /// Archives each surviving register-facts entry as a base `RegisterExtract` Evidence row with its specialised
    /// register-extract row hung off it via [RegisterExtracts], through the shared [RegisterExtractArchival] helper.
    @Override
    public void write(List<RegisterFacts> survivors, OnboardingRequest request) {
        for (var registerFacts : survivors) {
            RegisterExtractArchival.archiveRegisterExtract(requestWriter, evidenceWriter, registerExtracts, request,
                    registerFacts);
        }
    }
}
