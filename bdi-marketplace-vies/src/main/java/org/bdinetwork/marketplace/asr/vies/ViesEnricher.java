package org.bdinetwork.marketplace.asr.vies;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

import javax.net.ssl.SSLException;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;

import org.bdinetwork.asr.attribute.EvidenceTypes;
import org.bdinetwork.asr.attribute.NewEvidence;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.asr.common.IdentifierUri;
import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.asr.onboarding.EnrichmentResult;
import org.bdinetwork.asr.onboarding.EnrichmentStep;
import org.bdinetwork.asr.onboarding.EnrichmentView;
import org.bdinetwork.asr.onboarding.EvidenceWriter;
import org.bdinetwork.asr.onboarding.OnboardingRequestWriter;
import org.bdinetwork.asr.onboarding.VatValidity;
import org.bdinetwork.asr.onboarding.entity.OnboardingRequest;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;
import org.jspecify.annotations.Nullable;

/// An [EnrichmentStep] that validates a request's `urn:bdi:legal-id:vat` numbers against the keyless EU VIES service,
/// one call per number. Each verdict returns as a [VatValidity] fact carrying the validity, the best-effort name and the
/// consultation number. [#write] appends each surviving verdict as `VatValidation` Evidence on its VAT identifier.
///
/// @apiNote One shared step serves both NL and BE: each country's assembled review enricher composes it. A request
///          without a VAT number gives an empty result, which the run reports as nothing-to-run.
/// @implNote A transient VIES answer (busy, unavailable, timed out, unreachable) is retried on the calling thread, at
///           most `vies.retry.max-attempts` calls per VAT number. The pause before the next call is the wait time VIES
///           named in a `Retry-After`, up to `vies.retry.max-wait`; else `vies.retry.busy-backoff` after a
///           concurrency-cap fault; else `vies.retry.backoff`; the last two multiplied by the attempt number. VIES has
///           been observed throttling only with an HTTP-200 fault body naming the cap and no wait time; the
///           `Retry-After` path covers an HTTP 429 or 503 from the service or the gateway in front of it. Under the
///           run's step timeout no call starts that would not fit in what is left of it, judged by how long the last
///           call took. Each failed attempt is logged with what VIES actually answered. Any other failure fails at once.
///           Either way the step throws an [IllegalStateException] whose message is a stable `vies-*` reason code the
///           admin portal translates, never the client's technical text. The enclosing enricher's outcome is FAILED and
///           the manual "Enrich now" trigger can retry it. The run still calls this step again on a later pass when a
///           sibling step made progress; each pass spends its own budget.
@Singleton
public class ViesEnricher implements EnrichmentStep<VatValidity> {

    private static final Logger LOG = Logger.getLogger(ViesEnricher.class);
    private static final SchemeUri VAT_SCHEME = new SchemeUri("urn:bdi:legal-id:vat");

    private final ViesClient vies;
    private final Optional<String> requesterMemberStateCode;
    private final Optional<String> requesterNumber;
    private final RetryPolicy retry;
    private final OnboardingRequestWriter requestWriter;
    private final EvidenceWriter evidenceWriter;
    private final Time time;

    @Inject
    public ViesEnricher(
            @RestClient ViesClient vies,
            @ConfigProperty(name = "vies.requester.member-state-code") Optional<String> requesterMemberStateCode,
            @ConfigProperty(name = "vies.requester.number") Optional<String> requesterNumber,
            @ConfigProperty(name = "vies.retry.max-attempts") int maxAttempts,
            @ConfigProperty(name = "vies.retry.backoff") Duration backoff,
            @ConfigProperty(name = "vies.retry.busy-backoff") Duration busyBackoff,
            @ConfigProperty(name = "vies.retry.max-wait") Duration maxWait,
            OnboardingRequestWriter requestWriter,
            EvidenceWriter evidenceWriter) {
        this(vies, requesterMemberStateCode, requesterNumber,
                new RetryPolicy(maxAttempts, backoff, busyBackoff, maxWait),
                requestWriter, evidenceWriter, Time.SYSTEM);
    }

    /// The step with `backoff` after every retriable failure, a concurrency cap included. No wait time from VIES is
    /// honoured: a failure that names one (a `Retry-After` above zero) fails the check at once instead of retrying.
    public ViesEnricher(
            ViesClient vies,
            Optional<String> requesterMemberStateCode,
            Optional<String> requesterNumber,
            int maxAttempts,
            Duration backoff,
            OnboardingRequestWriter requestWriter,
            EvidenceWriter evidenceWriter) {
        this(vies, requesterMemberStateCode, requesterNumber, new RetryPolicy(maxAttempts, backoff, backoff,
                Duration.ZERO), requestWriter, evidenceWriter, Time.SYSTEM);
    }

    ViesEnricher(
            ViesClient vies,
            Optional<String> requesterMemberStateCode,
            Optional<String> requesterNumber,
            RetryPolicy retry,
            OnboardingRequestWriter requestWriter,
            EvidenceWriter evidenceWriter,
            Time time) {
        this.vies = vies;
        this.requesterMemberStateCode = requesterMemberStateCode;
        this.requesterNumber = requesterNumber;
        this.retry = retry;
        this.requestWriter = requestWriter;
        this.evidenceWriter = evidenceWriter;
        this.time = time;
    }

    @Override
    public String getName() {
        return "ViesEnricher";
    }

    @Override
    public Set<String> producedEvidenceTypes() {
        return Set.of(EvidenceTypes.VAT_VALIDATION);
    }

    /// Validates every not-yet-validated VAT number with no time budget: only the attempt count bounds the retries.
    @Override
    public EnrichmentResult<VatValidity> enrich(EnrichmentView request) {
        return validateAll(request, Budget.unbounded(time));
    }

    /// Validates every not-yet-validated VAT number within `timeout`, shared by all of them.
    ///
    /// @implNote A VAT number reached after the budget is spent is left for the next pass: the verdicts already in hand
    ///           are returned, and writing them is the progress that makes the run take that next pass.
    @Override
    public EnrichmentResult<VatValidity> enrich(EnrichmentView request, Duration timeout) {
        return validateAll(request, Budget.of(time, timeout));
    }

    private EnrichmentResult<VatValidity> validateAll(EnrichmentView request, Budget budget) {
        // One verdict per VAT identifier, in request order. A VAT number whose VatValidation verdict already landed is
        // skipped: the persisted facts are the ledger, so only newly-appeared numbers spend a call.
        var pending = request.identifiersUnder(VAT_SCHEME).stream()
                .filter(vat -> !request.hasOutputFrom(EvidenceTypes.VAT_VALIDATION, vat))
                .toList();
        var verdicts = new ArrayList<VatValidity>();
        for (int next = 0; next < pending.size(); next++) {
            if (!verdicts.isEmpty() && budget.isSpent()) {
                LOG.infof("VIES step budget spent; %d VAT number(s) left for the next pass", pending.size() - next);
                break;
            }
            var verdict = validate(pending.get(next), budget);
            if (verdict != null) {
                verdicts.add(verdict);
            }
        }
        return new EnrichmentResult<>(List.copyOf(verdicts));
    }

    /// Returns the VIES verdict for one VAT number, or `null` when the value is at most two characters long. A VAT
    /// number splits into its two-character country code and the rest.
    ///
    /// @throws IllegalStateException with a `vies-*` reason code when VIES reports a fault or cannot be reached, rather
    ///                               than reading it as an invalid VAT number
    private @Nullable VatValidity validate(IdentifierUri vat, Budget budget) {
        var euVatNumber = vat.value();
        if (euVatNumber.length() <= 2) {
            return null;
        }
        var request = new CheckVatRequest(euVatNumber.substring(0, 2), euVatNumber.substring(2),
                requesterMemberStateCode.orElse(null), requesterNumber.orElse(null));
        for (int attempt = 1;; attempt++) {
            long started = time.nanoTime();
            var outcome = call(request);
            long callNanos = time.nanoTime() - started;
            switch (outcome) {
            case Answered answered -> {
                var response = answered.response();
                return new VatValidity(vat, response.isValid(), best(response.name()), response.requestIdentifier());
            }
            case Failed failed -> {
                var pause = nextPause(failed, attempt, callNanos, budget);
                // The run logs the failure itself; these lines add what VIES actually said on each attempt, which the
                // reason code folds together. The number is masked because an older Dutch sole-trader VAT number
                // embeds the owner's BSN.
                var waitGiven = failed.waitGiven() == null ? "none" : failed.waitGiven().toString();
                if (pause.isEmpty()) {
                    LOG.infof("VIES check for %s failed after %d attempt(s): %s (VIES answered %s, wait given %s);"
                            + " no further attempt", masked(euVatNumber), attempt, failed.reason(), failed.answer(),
                            waitGiven);
                    throw new IllegalStateException(failed.reason(), failed.cause());
                }
                LOG.infof(
                        "VIES check for %s, attempt %d of %d, failed: %s (VIES answered %s, wait given %s); pausing %s"
                                + " before the next attempt",
                        masked(euVatNumber), attempt, retry.maxAttempts(), failed.reason(),
                        failed.answer(), waitGiven, pause.get());
                pause(pause.get());
            }
            }
        }
    }

    /// Returns the pause before the call that follows `failed` on attempt number `attempt`, or empty when no further
    /// call may start: the failure is not transient, the attempts are spent, VIES asked for a wait above
    /// `vies.retry.max-wait`, or the pause plus a call as long as the last one would overrun the budget.
    ///
    /// @implNote A wait time VIES gives is the pause. Otherwise a concurrency cap pauses the busy backoff and any other
    ///           transient failure the linear backoff, both multiplied by the attempt number.
    private Optional<Duration> nextPause(Failed failed, int attempt, long callNanos, Budget budget) {
        if (!failed.retriable() || attempt >= retry.maxAttempts()) {
            return Optional.empty();
        }
        var waitGiven = failed.waitGiven();
        if (waitGiven != null && waitGiven.compareTo(retry.maxWait()) > 0) {
            return Optional.empty();
        }
        var step = isConcurrencyCap(failed.answer()) ? retry.busyBackoff() : retry.backoff();
        var pause = waitGiven != null ? waitGiven : step.multipliedBy(attempt);
        return budget.fits(pause.toNanos() + callNanos) ? Optional.of(pause) : Optional.empty();
    }

    /// Makes one VIES call and classifies how it ended. Never throws: every failure becomes a [Failed] reason code.
    private Attempt call(CheckVatRequest request) {
        CheckVatResponse response;
        try {
            response = vies.checkVatNumber(request);
        } catch (ProcessingException e) {
            return processingFailure(e);
        } catch (WebApplicationException e) {
            return httpFailure(e);
        } catch (RuntimeException e) {
            // A bug or a misconfigured client, not a VIES outage: retrying cannot help, and the reason must not claim
            // VIES is down. The stack trace reaches the operator log through the run's failure logging.
            return new Failed("vies-unexpected-error", false, noAnswer(e), null, e);
        }
        if (!response.isFault()) {
            return new Answered(response);
        }
        var fault = response.faultCode();
        return new Failed(faultReason(fault), isRetriableFault(fault), fault, null, null);
    }

    private void pause(Duration pause) {
        try {
            time.sleep(pause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("vies-interrupted", e);
        }
    }

    /// Classifies a client-side failure. Only a timeout or a network failure reaching VIES is a VIES outage worth
    /// retrying; anything else the client wraps (a payload it cannot serialize, a provider misconfiguration, a TLS
    /// certificate our truststore rejects) is a bug on our side.
    private static Failed processingFailure(ProcessingException failure) {
        if (anyInChain(failure, ViesEnricher::isTimeout)) {
            return new Failed("vies-timeout", true, noAnswer(failure), null, failure);
        }
        // An SSLException is an IOException, but a handshake or certificate failure repeats on every call.
        if (anyInChain(failure, SSLException.class::isInstance)) {
            return new Failed("vies-unexpected-error", false, noAnswer(failure), null, failure);
        }
        if (anyInChain(failure, ViesEnricher::isNetworkFailure)) {
            return new Failed("vies-service-unavailable", true, noAnswer(failure), null, failure);
        }
        return new Failed("vies-unexpected-error", false, noAnswer(failure), null, failure);
    }

    /// Names a call that got no answer from VIES by the innermost exception in `failure`'s cause chain.
    private static String noAnswer(Throwable failure) {
        var innermost = failure;
        while (innermost.getCause() != null) {
            innermost = innermost.getCause();
        }
        return "no answer (" + innermost.getClass().getSimpleName() + ")";
    }

    private static boolean anyInChain(Throwable failure, Predicate<Throwable> test) {
        for (Throwable link = failure; link != null; link = link.getCause()) {
            if (test.test(link)) {
                return true;
            }
        }
        return false;
    }

    /// Netty's connect timeout is a `ConnectException` saying "connection timed out", neither a
    /// [SocketTimeoutException] nor a message containing "timeout", hence the name and both phrasings.
    private static boolean isTimeout(Throwable link) {
        if (link instanceof SocketTimeoutException || link instanceof TimeoutException
                || link.getClass().getSimpleName().contains("Timeout")) {
            return true;
        }
        var message = link.getMessage() == null ? "" : link.getMessage().toLowerCase(Locale.ROOT);
        return message.contains("timeout") || message.contains("timed out");
    }

    /// An [IOException] covers a refused connection, an unknown host and a reset or closed channel, Netty's included.
    /// Vert.x reports a connection closed mid-request as its own `HttpClosedException`, outside [IOException]; any other
    /// Vert.x or Netty exception (a body it cannot decode) is not an outage.
    private static boolean isNetworkFailure(Throwable link) {
        return link instanceof IOException || link.getClass().getSimpleName().equals("HttpClosedException");
    }

    /// Returns the VAT number with all but its country code and last three characters hidden.
    static String masked(String euVatNumber) {
        int hidden = euVatNumber.length() - 5;
        return hidden <= 0 ? euVatNumber.substring(0, 2) + "***"
                : euVatNumber.substring(0, 2) + "*".repeat(hidden) + euVatNumber.substring(euVatNumber.length() - 3);
    }

    private static boolean isRetriableFault(String faultCode) {
        return switch (faultCode) {
        case "MS_UNAVAILABLE", "SERVICE_UNAVAILABLE", "SERVER_BUSY", "TIMEOUT" -> true;
        default -> isConcurrencyCap(faultCode);
        };
    }

    /// Returns whether `faultCode` is VIES refusing the call because too many requests are in flight, globally or at
    /// the member state's own service. The `_TIME` variants are undocumented beyond their names and are treated as the
    /// same cap.
    private static boolean isConcurrencyCap(String faultCode) {
        return switch (faultCode) {
        case "GLOBAL_MAX_CONCURRENT_REQ", "GLOBAL_MAX_CONCURRENT_REQ_TIME", "MS_MAX_CONCURRENT_REQ",
                "MS_MAX_CONCURRENT_REQ_TIME" ->
            true;
        default -> false;
        };
    }

    /// Classifies an HTTP error status: the transient ones are retried under the code their fault-body twin gets.
    private Failed httpFailure(WebApplicationException failure) {
        int status = failure.getResponse().getStatus();
        var answer = "HTTP " + status;
        var waitGiven = retryAfter(failure.getResponse().getHeaderString(HttpHeaders.RETRY_AFTER));
        return switch (status) {
        case 429 -> new Failed("vies-service-busy", true, answer, waitGiven, failure);
        case 503 -> new Failed("vies-service-unavailable", true, answer, waitGiven, failure);
        case 504 -> new Failed("vies-timeout", true, answer, waitGiven, failure);
        default -> new Failed("vies-http-" + status, false, answer, waitGiven, failure);
        };
    }

    /// Reads a `Retry-After` header (RFC 9110 §10.2.3): a number of seconds, or an HTTP date read against the clock.
    /// Returns `null` when there is none, it does not parse, or the date has already passed.
    private @Nullable Duration retryAfter(@Nullable String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        var value = header.trim();
        if (value.chars().allMatch(Character::isDigit)) {
            try {
                return Duration.ofSeconds(Long.parseLong(value));
            } catch (NumberFormatException tooLarge) {
                return null;
            }
        }
        try {
            var wait = Duration.between(time.now(), ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME));
            return wait.isNegative() ? null : wait;
        } catch (DateTimeParseException unparseable) {
            return null;
        }
    }

    private static String faultReason(String fault) {
        return switch (fault) {
        case "MS_UNAVAILABLE" -> "vies-ms-unavailable";
        case "SERVICE_UNAVAILABLE" -> "vies-service-unavailable";
        case "SERVER_BUSY" -> "vies-service-busy";
        case "TIMEOUT" -> "vies-timeout";
        case "INVALID_INPUT" -> "vies-invalid-input";
        default -> isConcurrencyCap(fault) ? "vies-service-busy"
                : "vies-fault-" + fault.toLowerCase(Locale.ROOT).replace('_', '-');
        };
    }

    /// How one VIES call ended: an answer, or a failure with its reason code.
    private sealed interface Attempt permits Answered, Failed {
    }

    private record Answered(CheckVatResponse response) implements Attempt {
    }

    /// @param answer what VIES actually said: its fault code, `HTTP <status>`, or `no answer (<exception>)`
    /// @param waitGiven the wait time VIES asked for, or `null` when it named none
    private record Failed(
            String reason,
            boolean retriable,
            String answer,
            @Nullable Duration waitGiven,
            @Nullable Throwable cause)
            implements
                Attempt {
    }

    /// How often and how long the step retries a transient VIES failure.
    ///
    /// @param maxAttempts the most calls per VAT number, at least one
    /// @param backoff     the pause after a transient failure, multiplied by the attempt number
    /// @param busyBackoff the pause after a concurrency-cap fault that names no wait time, multiplied by the attempt
    ///                    number: the member state's own service is full for every caller, so a quick retry only adds to
    ///                    it
    /// @param maxWait     the longest wait time VIES may ask for that is still honoured
    record RetryPolicy(int maxAttempts, Duration backoff, Duration busyBackoff, Duration maxWait) {

        RetryPolicy {
            maxAttempts = Math.max(1, maxAttempts);
        }
    }

    /// The clocks and the pause the retry loop runs on, so a test can drive it without waiting.
    interface Time {

        Time SYSTEM = new Time() {

            @Override
            public long nanoTime() {
                return System.nanoTime();
            }

            @Override
            public Instant now() {
                return Instant.now();
            }

            @Override
            public void sleep(Duration pause) throws InterruptedException {
                Thread.sleep(pause);
            }
        };

        /// Returns a monotonic reading in nanoseconds, for the step's time budget.
        long nanoTime();

        /// Returns the wall-clock time, against which an HTTP-date wait time is read.
        Instant now();

        /// Waits for `pause`, for the pause between two attempts.
        void sleep(Duration pause) throws InterruptedException;
    }

    /// The time one [#enrich] call may spend, or none at all.
    private record Budget(Time time, long deadline, boolean bounded) {

        static Budget of(Time time, Duration timeout) {
            return new Budget(time, time.nanoTime() + timeout.toNanos(), true);
        }

        static Budget unbounded(Time time) {
            return new Budget(time, 0, false);
        }

        boolean isSpent() {
            return !fits(0);
        }

        /// Returns whether `nanos` more still ends before the deadline.
        boolean fits(long nanos) {
            return !bounded || deadline - time.nanoTime() > nanos;
        }
    }

    /// Returns `name` unchanged, or `null` when it is blank. A member state suppressing the name may return `---`,
    /// which is kept as it arrived.
    private static @Nullable String best(@Nullable String name) {
        return name == null || name.isBlank() ? null : name;
    }

    /// Appends each surviving verdict as `Automatic` `VatValidation` Evidence on its own VAT identifier. The validity
    /// is the Evidence status: `Approved` for valid, `Rejected` for invalid.
    @Override
    public void write(List<VatValidity> survivors, OnboardingRequest request) {
        for (var verdict : survivors) {
            evidenceWriter.appendEvidence(request, requestWriter.require(request, verdict.source()),
                    vatValidationEvidence(verdict));
        }
    }

    /// Returns the verdict as append-only Automatic Evidence of type `VatValidation`, its best-effort name and
    /// consultation number riding the Evidence `reason`.
    private static NewEvidence vatValidationEvidence(VatValidity verdict) {
        return new NewEvidence(EvidenceTypes.VAT_VALIDATION, Evidence.Source.Automatic,
                verdict.valid() ? Evidence.Status.Approved : Evidence.Status.Rejected, null, verdictReason(verdict));
    }

    /// Returns an admin-readable one-line summary of a verdict for the Evidence `reason`, with the member-state name
    /// and the consultation number when VIES supplied them.
    private static String verdictReason(VatValidity verdict) {
        var reason = new StringBuilder("VIES: ").append(verdict.valid() ? "valid" : "invalid");
        if (verdict.name() != null) {
            reason.append("; name=").append(verdict.name());
        }
        if (verdict.consultationNumber() != null) {
            reason.append("; consultation=").append(verdict.consultationNumber());
        }
        return reason.toString();
    }
}
