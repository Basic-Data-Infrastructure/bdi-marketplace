package org.bdinetwork.marketplace.asr.onboarding.gleif;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/// A Jackson view of the GLEIF JSON:API `lei-records` search response, reduced to what the enricher consumes: per
/// record the 20-character LEI (`attributes.lei`), its registration status (`attributes.registration.status`, one of
/// ISSUED/LAPSED/RETIRED/…), and the legal entity it identifies (`attributes.entity`: legal and other names, legal
/// address country, jurisdiction). Unknown properties are ignored on deserialisation.
///
/// @implNote Field shapes follow the captured live sample `docs/ai/research/gleif/sample-lei-record.json`; GLEIF
///           publishes no OpenAPI.
@JsonIgnoreProperties(ignoreUnknown = true)
public record LeiRecords(@Nullable List<LeiRecord> data) {

    /// Returns the first record carrying a non-blank LEI with its registration status, empty when GLEIF found no LEI
    /// for the filter (`data: []`).
    ///
    /// @apiNote This answers whether a query hit at all; [#leis] returns every match.
    public Optional<FoundLei> firstLei() {
        return leis().stream().findFirst();
    }

    /// Returns every record's non-blank LEI with its registration status, in GLEIF response order. A single query may
    /// return several LEI records.
    ///
    /// @return the found LEIs, empty when GLEIF found no LEI for the filter
    public List<FoundLei> leis() {
        return data == null ? List.of()
                : data.stream().map(LeiRecord::attributes).flatMap(attributes -> foundLei(attributes).stream())
                        .toList();
    }

    /// Returns the record's LEI with its registration status, empty when the record carries no attributes or a
    /// blank LEI.
    private static Optional<FoundLei> foundLei(@Nullable Attributes attributes) {
        if (attributes == null) {
            return Optional.empty();
        }
        var lei = attributes.lei();
        if (lei == null || lei.isBlank()) {
            return Optional.empty();
        }
        var entity = attributes.entity();
        return Optional.of(new FoundLei(lei, attributes.registrationStatus(), entity == null ? null : entity.country(),
                entity == null ? List.of() : entity.names()));
    }

    /// A found LEI with the registration status GLEIF reported for it, `UNKNOWN` when the record omitted the
    /// registration block, and the legal entity GLEIF says holds it.
    ///
    /// @param country the entity's ISO 3166-1 alpha-2 country of incorporation, or null when GLEIF reported none
    /// @param names   the entity's legal name followed by its other names; empty when GLEIF reported none
    public record FoundLei(String lei, String registrationStatus, @Nullable String country, List<String> names) {

        public FoundLei {
            names = List.copyOf(names);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LeiRecord(@Nullable Attributes attributes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Attributes(@Nullable String lei, @Nullable Registration registration, @Nullable Entity entity) {

        String registrationStatus() {
            return registration == null || registration.status() == null || registration.status().isBlank() ? "UNKNOWN"
                    : registration.status();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Registration(@Nullable String status) {
    }

    /// The legal entity a GLEIF record identifies.
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entity(
            @Nullable Name legalName,
            @Nullable List<Name> otherNames,
            @Nullable Address legalAddress,
            @Nullable String jurisdiction) {

        private static final Pattern ISO_3166_CODE = Pattern.compile("[A-Z]{2}(-[A-Z0-9]{1,3})?");

        /// Returns the country of incorporation, the country part of the jurisdiction (`US-DE` → `US`), falling back to
        /// the legal address country; null when GLEIF reported neither as an ISO 3166 code.
        ///
        /// @implNote The jurisdiction comes first because a company belongs to the country it is incorporated in: a
        ///           Dutch BV may keep its registered office address abroad.
        @Nullable
        String country() {
            var incorporation = countryPart(jurisdiction);
            if (incorporation != null) {
                return incorporation;
            }
            return countryPart(legalAddress == null ? null : legalAddress.country());
        }

        /// Returns the upper-cased two-letter country of an ISO 3166-1 or 3166-2 code (` nl ` → `NL`, `US-DE` → `US`),
        /// or null when `code` is not one.
        private static @Nullable String countryPart(@Nullable String code) {
            if (code == null) {
                return null;
            }
            var normalised = code.strip().toUpperCase(Locale.ROOT);
            return ISO_3166_CODE.matcher(normalised).matches() ? normalised.substring(0, 2) : null;
        }

        /// Returns the non-blank legal name followed by the non-blank other names.
        List<String> names() {
            var names = new ArrayList<String>();
            addIfPresent(names, legalName);
            if (otherNames != null) {
                otherNames.forEach(other -> addIfPresent(names, other));
            }
            return names;
        }

        private static void addIfPresent(List<String> names, @Nullable Name candidate) {
            var name = candidate == null ? null : candidate.name();
            if (name != null && !name.isBlank()) {
                names.add(name);
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Name(@Nullable String name) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Address(@Nullable String country) {
    }
}
