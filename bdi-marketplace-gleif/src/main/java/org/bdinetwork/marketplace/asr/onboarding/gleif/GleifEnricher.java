package org.bdinetwork.marketplace.asr.onboarding.gleif;

import java.util.List;
import java.util.Set;

import jakarta.inject.Singleton;
import jakarta.ws.rs.WebApplicationException;

import org.bdinetwork.asr.common.IdentifierUri;
import org.bdinetwork.asr.common.SchemeMint;
import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.asr.onboarding.DerivedIdentifier;
import org.bdinetwork.asr.onboarding.EnrichmentResult;
import org.bdinetwork.asr.onboarding.EnrichmentStep;
import org.bdinetwork.asr.onboarding.EnrichmentView;
import org.bdinetwork.asr.onboarding.OnboardingRequestWriter;
import org.bdinetwork.asr.onboarding.ReportedSubject;
import org.bdinetwork.asr.onboarding.entity.OnboardingRequest;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import io.quarkus.arc.lookup.LookupIfProperty;

/// An [EnrichmentStep] that resolves a company's LEI at `api.gleif.org` from its national register number. A found LEI
/// lands as a derived identifier under `urn:iso6523:0199`, carrying its GLEIF registration status
/// (ISSUED/LAPSED/RETIRED/…) as the derivation note.
///
/// @apiNote One shared step serves both NL and BE: each country's assembled review enricher composes it. A company
///          without an LEI gives an empty result, which the run reports as nothing-to-run. How the run drives each step
///          is described in BDI Core's `onboarding-enrichment-seam.md`.
/// @implNote The bean is registered only while `gleif.enabled=true`, the default outside `%test`; a deployment that sets
///           it to `false` gets a Review run that resolves nothing-to-run. A found LEI is not filtered on its
///           registration status, LAPSED and RETIRED included: the status rides the Evidence `reason` an admin reads.
///           The default guard still blocks it when GLEIF places the company in another country or reports no name that
///           matches the request's legal name.
@Singleton
@LookupIfProperty(name = "gleif.enabled", stringValue = "true", lookupIfMissing = false)
public class GleifEnricher implements EnrichmentStep<DerivedIdentifier> {

    /// The evidence type this step writes for a found LEI.
    public static final String EVIDENCE_TYPE = "LeiCheck";

    private static final SchemeUri KVK_SCHEME = new SchemeUri("urn:iso6523:0106");
    private static final SchemeUri KBO_SCHEME = new SchemeUri("urn:iso6523:0208");
    private static final SchemeUri LEI_SCHEME = new SchemeUri("urn:iso6523:0199");
    private static final SchemeMint SCHEME_MINT = SchemeMint.defaults();

    /// GLEIF Registration Authority for the NL KVK Handelsregister.
    private static final String KVK_REGISTRATION_AUTHORITY = "RA000463";

    /// GLEIF Registration Authority for the BE Kruispuntbank van Ondernemingen. The adjacent code RA000027 is Benin.
    private static final String KBO_REGISTRATION_AUTHORITY = "RA000025";

    private final GleifLeiClient gleif;
    private final OnboardingRequestWriter requestWriter;

    public GleifEnricher(@RestClient GleifLeiClient gleif, OnboardingRequestWriter requestWriter) {
        this.gleif = gleif;
        this.requestWriter = requestWriter;
    }

    @Override
    public String getName() {
        return "GleifEnricher";
    }

    @Override
    public Set<String> producedEvidenceTypes() {
        return Set.of(EVIDENCE_TYPE);
    }

    @Override
    public EnrichmentResult<DerivedIdentifier> enrich(EnrichmentView request) {
        // A machine-derived LEI already on the request is the persisted ledger entry, and a company resolves to at most
        // one LEI, so the lookup is skipped. The check counts only live Evidence that attests the LEI derived: an
        // intake-supplied LEI, checked or not, leaves the lookup to run, and the guard blocks the collision.
        if (request.hasDerivedIdentifierUnder(LEI_SCHEME)) {
            return EnrichmentResult.empty();
        }
        // All KvK register numbers are resolved when present, else all KBO ones: KvK takes precedence. One source may
        // yield several LEI records; narrowing to one value per company is a downstream guard's job.
        var kvkSources = request.identifiersUnder(KVK_SCHEME);
        if (!kvkSources.isEmpty()) {
            List<DerivedIdentifier> facts = kvkSources.stream().flatMap(
                    kvk -> lookupSafely(kvk, KVK_REGISTRATION_AUTHORITY).stream())
                    .toList();
            return new EnrichmentResult<>(facts);
        }
        List<DerivedIdentifier> facts = request.identifiersUnder(KBO_SCHEME).stream()
                .flatMap(kbo -> lookupBelgianSafely(kbo).stream()).toList();
        return new EnrichmentResult<>(facts);
    }

    private List<DerivedIdentifier> lookupSafely(IdentifierUri source, String registrationAuthority) {
        try {
            return lookup(source, gleif.byRegisterNumber(registrationAuthority, source.value()));
        } catch (WebApplicationException e) {
            throw new IllegalStateException(translate(source.value(), e), e);
        }
    }

    /// Looks up `kbo` at GLEIF in its dotted form, falling back to the bare form. GLEIF stores Belgian `registeredAs`
    /// values in both renderings, so one exact-match filter alone misses.
    private List<DerivedIdentifier> lookupBelgianSafely(IdentifierUri kbo) {
        var dottedForm = dotted(kbo.value());
        try {
            var dottedAttempt = gleif.byRegisterNumber(KBO_REGISTRATION_AUTHORITY, dottedForm);
            // When dotted() left the value unchanged, the bare attempt would repeat the same query.
            if (dottedForm.equals(kbo.value()) || dottedAttempt.firstLei().isPresent()) {
                return lookup(kbo, dottedAttempt);
            }
            return lookup(kbo, gleif.byRegisterNumber(KBO_REGISTRATION_AUTHORITY, kbo.value()));
        } catch (WebApplicationException e) {
            throw new IllegalStateException(translate(kbo.value(), e), e);
        }
    }

    private static String translate(String identifier, WebApplicationException e) {
        return switch (e.getResponse().getStatus()) {
        case 404 -> "Identifier '%s' was not found in the GLEIF register".formatted(identifier);
        case 401, 403 -> "Could not access the GLEIF API (unauthorized or forbidden)";
        default -> "GLEIF API returned HTTP %d for %s".formatted(e.getResponse().getStatus(), identifier);
        };
    }

    /// Returns the conventional dotted rendering of a bare 10-digit KBO number (`0417497106` → `0417.497.106`), or the
    /// value unchanged when it has any other shape.
    private static String dotted(String kboNumber) {
        if (!kboNumber.matches("\\d{10}")) {
            return kboNumber;
        }
        return kboNumber.substring(0, 4) + "." + kboNumber.substring(4, 7) + "." + kboNumber.substring(7);
    }

    /// Mints one derived identifier per LEI in `records`, each carrying the entity GLEIF says holds it so the guards
    /// can refuse a foreign or misnamed match; a single GLEIF query may carry several records.
    private static List<DerivedIdentifier> lookup(IdentifierUri source, LeiRecords records) {
        return records.leis().stream()
                .map(found -> new DerivedIdentifier(SCHEME_MINT.mint(LEI_SCHEME, found.lei()), source,
                        EVIDENCE_TYPE, "GLEIF registration status: " + found.registrationStatus(),
                        new ReportedSubject(found.country(), found.names())))
                .toList();
    }

    /// Writes each surviving derived LEI identifier through the request writer, its GLEIF registration status riding
    /// the Evidence `reason`.
    @Override
    public void write(List<DerivedIdentifier> survivors, OnboardingRequest request) {
        for (var derived : survivors) {
            requestWriter.writeIdentifier(request, derived.identifier(), derived.source(), derived.evidenceType(),
                    derived.note());
        }
    }
}
