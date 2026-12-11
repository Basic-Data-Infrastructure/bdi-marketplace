package org.bdinetwork.marketplace.asr.onboarding.kbo;

import java.time.LocalDate;
import java.util.List;

import org.jspecify.annotations.Nullable;

/// What the Belgian CBE register said about one enterprise at the time of the call, cut down to the register facts the
/// Belgian enricher consumes.
///
/// @param enterpriseNumber the enterprise number as the register returned it, bare digits without dots
/// @param denominations    every name the register carries, in reply order; CBE returns at least one for a found
///                         enterprise, and [BeKboEnricher] fails the run when there is none
/// @param addressLine      the main-office address as one display line, or null when the reply carried none
/// @param cessationDate    the date the enterprise was discontinued, or null while the registration is open-ended
/// @param legalForm        the legal form's Dutch description, or null when the reply carried none
/// @param startDate        the date the enterprise was registered, or null when the reply carried none
public record EnterpriseSnapshot(
        String enterpriseNumber,
        List<Denomination> denominations,
        @Nullable String addressLine,
        @Nullable LocalDate cessationDate,
        @Nullable String legalForm,
        @Nullable LocalDate startDate) {

    public EnterpriseSnapshot {
        denominations = List.copyOf(denominations);
    }

    /// One name as the register carries it, in one language and under one CBE denomination type.
    ///
    /// @param typeCode the CBE denomination code: `001` name, `002` abbreviation, `003` trade name, `004` branch name
    /// @param language the language of this rendering, `nl`, `fr` or `de`
    /// @param value    the name as registered
    public record Denomination(String typeCode, String language, String value) {
    }
}
