package org.bdinetwork.marketplace.asr.onboarding.kbo;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;

import org.bdinetwork.marketplace.asr.onboarding.kbo.EnterpriseSnapshot.Denomination;
import org.bdinetwork.marketplace.asr.onboarding.kbo.KbodataEnterprise.Address;
import org.bdinetwork.marketplace.asr.onboarding.kbo.KbodataEnterprise.AddressEnvelope;
import org.bdinetwork.marketplace.asr.onboarding.kbo.KbodataEnterprise.DenominationEnvelope;
import org.bdinetwork.marketplace.asr.onboarding.kbo.KbodataEnterprise.JuridicalForm;
import org.bdinetwork.marketplace.asr.onboarding.kbo.KbodataEnterprise.Translated;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;
import org.jspecify.annotations.Nullable;

/// The kbodata.app adapter for [CbePublicSearchClient], the Belgian register channel every deployment runs. The wrapper
/// resells CBE open data as REST v2 JSON under Bearer auth. One register snapshot costs three calls: the enterprise, its
/// denominations and its address.
///
/// @implNote The wrapper's denomination `type` is a semantic string (`social`, `abbreviation`, `commercial`) where CBE
///           itself uses the numeric codes `001`..`004`, so [#CBE_TYPE_CODE_BY_WRAPPER_TYPE] translates it and
///           [EnterpriseSnapshot] keeps speaking CBE codes. An unrecognised type is logged and passed through raw, which
///           leaves a wrapper schema change visible as a denomination no `001` lookup matches rather than a silently
///           dropped name. See `docs/ai/research/kbo-kbodata-wrapper-research.md`.
///
///           The wrapper's `dateEnd` and `dateStart` carry CBE's registration end and start date. A present-but-unparseable
///           date is WARN-logged and mapped to null, so wire drift costs this one register fact rather than the whole
///           Enrichment Run. A 404 on the enterprise is "not found"; a 404 on a sub-resource of a found enterprise is
///           "no such data" (no names, no address).
///
///           The three calls share one deadline (`cbe.kbodata.read-deadline`, default 8 s: the connect plus read timeout
///           budget a single call had). The Enrichment Run holds a pooled DB connection for its whole transaction, so
///           three per-call timeouts back to back would pin it up to three times as long. Each call runs on a virtual
///           thread and is waited on for whatever is left of the deadline; a call still running past it is abandoned
///           and ends on its own client timeout.
@Singleton
public class KbodataCbeClient implements CbePublicSearchClient {

    private static final Logger LOGGER = Logger.getLogger(KbodataCbeClient.class);

    /// The wrapper's semantic denomination type keyed onto the CBE numeric type code, so a `001`-official-name lookup
    /// such as [BeKboEnricher]'s reads the register's own vocabulary. The wrapper has no counterpart for CBE's `004`
    /// branch name; branch names sit on establishments, not on the enterprise resource.
    static final Map<String, String> CBE_TYPE_CODE_BY_WRAPPER_TYPE = Map.of("social", "001", "abbreviation", "002",
            "commercial", "003");

    /// The whole-read deadline tests and the live smoke use when they build the client by hand.
    static final Duration DEFAULT_READ_DEADLINE = Duration.ofSeconds(8);

    private static final ExecutorService CALLS = Executors.newVirtualThreadPerTaskExecutor();

    private final KbodataApi api;
    private final Duration readDeadline;

    @Inject
    public KbodataCbeClient(
            @RestClient KbodataApi api,
            @ConfigProperty(name = "cbe.kbodata.read-deadline", defaultValue = "8s") Duration readDeadline) {
        this.api = api;
        this.readDeadline = readDeadline;
    }

    KbodataCbeClient(KbodataApi api) {
        this(api, DEFAULT_READ_DEADLINE);
    }

    @Override
    public Optional<EnterpriseSnapshot> readEnterprise(String enterpriseNumber) {
        var wireNumber = bareNumber(enterpriseNumber);
        var deadline = System.nanoTime() + readDeadline.toNanos();
        try {
            var enterprise = withinDeadline(wireNumber, deadline, () -> api.enterprise(wireNumber));
            if (enterprise == null) {
                throw new IllegalStateException("kbodata.app answered an empty body for " + wireNumber);
            }
            var denominations = denominationsOf(wireNumber, deadline);
            var address = addressOf(wireNumber, deadline);
            return Optional.of(map(wireNumber, enterprise, denominations, address));
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == 404) {
                return Optional.empty();
            }
            throw new IllegalStateException(translate(wireNumber, e), e);
        } catch (ProcessingException e) {
            throw new IllegalStateException("kbodata.app call failed for " + wireNumber, e);
        }
    }

    /// Reads the denominations of a found enterprise. A 404 or an empty body there means the register holds no names
    /// for it.
    private List<DenominationEnvelope> denominationsOf(String wireNumber, long deadline) {
        try {
            var denominations = withinDeadline(wireNumber, deadline, () -> api.denominations(wireNumber));
            return denominations == null ? List.of() : denominations;
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == 404) {
                return List.of();
            }
            throw e;
        }
    }

    /// Reads the address of a found enterprise. A 404 or an empty body there means the register holds no address
    /// for it.
    private @Nullable AddressEnvelope addressOf(String wireNumber, long deadline) {
        try {
            return withinDeadline(wireNumber, deadline, () -> api.address(wireNumber));
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == 404) {
                return null;
            }
            throw e;
        }
    }

    /// Runs one wrapper call, waiting only for what is left of `deadline` (a [System#nanoTime] instant). A call's own
    /// unchecked exception is rethrown as is, so the callers' 404 and HTTP-status handling still sees it.
    ///
    /// @throws IllegalStateException when the deadline passes first, or the wait is interrupted
    private <T extends @Nullable Object> T withinDeadline(String wireNumber, long deadline, Callable<T> call) {
        var future = CALLS.submit(call);
        try {
            return future.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new IllegalStateException("kbodata.app read for %s exceeded its %d ms deadline"
                    .formatted(wireNumber, readDeadline.toMillis()), e);
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while reading kbodata.app for " + wireNumber, e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException("kbodata.app call failed for " + wireNumber, e.getCause());
        }
    }

    private static String translate(String enterpriseNumber, WebApplicationException e) {
        return switch (e.getResponse().getStatus()) {
        case 401, 403 -> "Could not access the Belgian register API (unauthorized or forbidden)";
        default -> "kbodata.app returned HTTP %d for %s".formatted(e.getResponse().getStatus(), enterpriseNumber);
        };
    }

    /// Maps the three wrapper replies onto the domain [EnterpriseSnapshot] shape, falling back to `requestedNumber`
    /// when the reply carries no enterprise number.
    ///
    /// @implNote Pure and `static`, so tests exercise the mapping without HTTP.
    /// @throws IllegalStateException when the enterprise reply has no `Enterprise` envelope, which means the wire shape
    ///                               drifted and an empty snapshot would be archived as if it were the register's answer
    static EnterpriseSnapshot map(
            String requestedNumber,
            KbodataEnterprise reply,
            List<DenominationEnvelope> denominations,
            @Nullable AddressEnvelope address) {
        var enterprise = reply.enterprise();
        if (enterprise == null) {
            throw new IllegalStateException(
                    "kbodata.app reply for %s has no Enterprise envelope".formatted(requestedNumber));
        }
        var number = enterprise.enterpriseNumber() != null ? bareNumber(enterprise.enterpriseNumber())
                : requestedNumber;
        return new EnterpriseSnapshot(number, denominations(denominations),
                addressLine(address == null ? null : address.address()), date("dateEnd", enterprise.dateEnd()),
                legalForm(enterprise.juridicalForm()), date("dateStart", enterprise.dateStart()));
    }

    private static List<Denomination> denominations(List<DenominationEnvelope> envelopes) {
        var denominations = new ArrayList<Denomination>();
        for (var envelope : envelopes) {
            var denomination = envelope.denomination();
            if (denomination == null || denomination.value() == null || denomination.value().isBlank()) {
                continue;
            }
            denominations.add(new Denomination(cbeTypeCode(denomination.type()),
                    denomination.language() == null ? "" : denomination.language(), denomination.value()));
        }
        return denominations;
    }

    /// The legal form's description, in Dutch like the rest of the register facts, falling back to the wrapper's
    /// other languages.
    private static @Nullable String legalForm(@Nullable JuridicalForm form) {
        if (form == null || form.description() == null) {
            return null;
        }
        var description = form.description();
        return Stream.of(description.nl(), description.en(), description.fr(), description.de())
                .filter(text -> text != null && !text.isBlank()).findFirst().orElse(null);
    }

    private static String cbeTypeCode(@Nullable String wrapperType) {
        if (wrapperType == null) {
            return "";
        }
        var mapped = CBE_TYPE_CODE_BY_WRAPPER_TYPE.get(wrapperType);
        if (mapped == null) {
            LOGGER.warnf("kbodata.app returned unrecognised denomination type '%s' — passing it through unmapped "
                    + "(known types: %s)", wrapperType, CBE_TYPE_CODE_BY_WRAPPER_TYPE.keySet());
            return wrapperType;
        }
        return mapped;
    }

    /// Renders the main-office address as one display line, preferring the Dutch text and falling back to French.
    ///
    /// @implNote Dutch comes first because the register facts are read in Dutch; a Walloon-only entity carries no Dutch
    ///           text.
    /// @return the address line, or null when the wrapper returned no address
    private static @Nullable String addressLine(@Nullable Address address) {
        if (address == null) {
            return null;
        }
        var street = preferNl(address.street());
        var city = preferNl(address.city());
        if (street == null && city == null && address.addressNumber() == null && address.zipcode() == null) {
            return null;
        }
        return "%s %s, %s %s".formatted(nullToEmpty(street), nullToEmpty(address.addressNumber()),
                nullToEmpty(address.zipcode()), nullToEmpty(city));
    }

    private static @Nullable String preferNl(@Nullable Translated translated) {
        if (translated == null) {
            return null;
        }
        if (translated.nl() != null && !translated.nl().isBlank()) {
            return translated.nl();
        }
        return translated.fr();
    }

    private static String nullToEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }

    private static @Nullable LocalDate date(String field, @Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.length() >= 10 ? value.substring(0, 10) : value);
        } catch (DateTimeParseException e) {
            LOGGER.warnf(e, "kbodata.app returned an unparseable %s '%s' — degrading it to null "
                    + "rather than failing the Enrichment Run", field, value);
            return null;
        }
    }

    /// Strips dots and whitespace from an enterprise number and validates the result to exactly `[0-9]{10}`, the wire
    /// form the wrapper accepts.
    ///
    /// @throws IllegalArgumentException when the value does not reduce to exactly 10 digits
    static String bareNumber(String enterpriseNumber) {
        var stripped = enterpriseNumber.replaceAll("[.\\s]", "");
        if (!stripped.matches("[0-9]{10}")) {
            throw new IllegalArgumentException(
                    "Belgian enterprise number '%s' is invalid (expected 10 digits)".formatted(enterpriseNumber));
        }
        return stripped;
    }
}
