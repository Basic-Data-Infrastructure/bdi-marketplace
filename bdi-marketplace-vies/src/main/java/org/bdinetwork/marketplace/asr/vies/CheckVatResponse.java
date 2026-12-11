package org.bdinetwork.marketplace.asr.vies;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/// A `check-vat-number` response from VIES: the validity verdict, the member-state-returned name, and the consultation
/// number. A response either carries a verdict or reports a service fault, which [#isFault] distinguishes.
///
/// @apiNote VIES answers HTTP 200 for service faults too and carries the failure in the body, so a caller reads
///          [#isFault] rather than the status code.
/// @param valid             the validity verdict, null on a fault body
/// @param name              the member-state-returned name, best-effort (may be null or `---`)
/// @param requestIdentifier the VIES consultation number, null when none was issued
/// @param actionSucceed     whether VIES completed the check; false marks a service fault carried in the body
/// @param errorWrappers     the fault details when `actionSucceed` is false (e.g. `MS_UNAVAILABLE`)
@JsonIgnoreProperties(ignoreUnknown = true)
public record CheckVatResponse(
        @Nullable Boolean valid,
        @Nullable String name,
        @Nullable String requestIdentifier,
        @Nullable Boolean actionSucceed,
        @Nullable List<ErrorWrapper> errorWrappers) {

    /// Returns whether this is a fault response. VIES signals a fault in the 200 body, either as `actionSucceed =
    /// false` or as a non-empty `errorWrappers`.
    public boolean isFault() {
        return Boolean.FALSE.equals(actionSucceed) || (errorWrappers != null && !errorWrappers.isEmpty());
    }

    /// Returns the first VIES fault code (e.g. `MS_UNAVAILABLE`, `GLOBAL_MAX_CONCURRENT_REQ`), or `UNKNOWN` when the
    /// body flagged a fault without a code.
    public String faultCode() {
        if (errorWrappers == null || errorWrappers.isEmpty() || errorWrappers.getFirst().error() == null) {
            return "UNKNOWN";
        }
        return errorWrappers.getFirst().error();
    }

    /// Returns whether VIES confirmed the VAT number valid. A missing verdict counts as not valid; a fault is a
    /// separate question, answered by [#isFault].
    public boolean isValid() {
        return Boolean.TRUE.equals(valid);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ErrorWrapper(@Nullable String error, @Nullable String message) {
    }
}
