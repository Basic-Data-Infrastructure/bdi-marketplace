package org.bdinetwork.marketplace.asr.onboarding.kvk;

import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/// A Jackson view of the KVK error body a 4xx Basisprofiel response carries (`{"fout":[{"code":"...",
/// "omschrijving":"..."}]}`), reduced to the register's own rejection reason [NlKvkEnricher] surfaces in its failure
/// message.
///
/// @implNote Wire-contract knowledge, so it sits beside [Basisprofiel] rather than in `core` or the onboarding SPI.
@JsonIgnoreProperties(ignoreUnknown = true)
public record KvkError(@Nullable List<Fout> fout) {

    /// Returns the register's own rejection reason — `omschrijving`, prefixed with `code` when the register sent one —
    /// for the first `fout` entry, empty when the body carried none.
    public Optional<String> reason() {
        return Optional.ofNullable(fout).flatMap(entries -> entries.stream().findFirst())
                .map(Fout::describe).filter(value -> !value.isBlank());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fout(@Nullable String code, @Nullable String omschrijving) {

        private String describe() {
            var text = omschrijving == null ? "" : omschrijving;
            return code == null || code.isBlank() ? text : "%s: %s".formatted(code, text);
        }
    }
}
