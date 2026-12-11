package org.bdinetwork.marketplace.asr.onboarding.kvk;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/// A Jackson view of the KVK Basisprofiel response (`GET /api/v1/basisprofielen/{kvkNummer}`), reduced to the register
/// facts [NlKvkEnricher] consumes. Those are the official name (`naam`), statutory name (`statutaireNaam`), legal form
/// (`_embedded.eigenaar.rechtsvorm`), establishment number (`_embedded.hoofdvestiging.vestigingsnummer`),
/// main-establishment address (`_embedded.hoofdvestiging.adressen[]`), registration start date
/// (`materieleRegistratie.datumAanvang`), and registration end date (`materieleRegistratie.datumEinde`).
///
/// @implNote Field names follow the KVK OAS (`docs/ai/research/kvk/api_basisprofiel.yaml`) verbatim; the Dutch names are
///           the wire contract. Everything else the API returns is ignored on deserialisation.
@JsonIgnoreProperties(ignoreUnknown = true)
public record Basisprofiel(
        @Nullable String kvkNummer,
        @Nullable String naam,
        @Nullable String statutaireNaam,
        @Nullable MaterieleRegistratie materieleRegistratie,
        @JsonProperty("_embedded") @Nullable Embedded embedded) {

    /// KVK serialises dates as compact `yyyyMMdd` strings (e.g. `20140210`).
    private static final DateTimeFormatter KVK_COMPACT_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    /// Returns the legal form description or code, empty when none.
    public Optional<String> rechtsvorm() {
        return Optional.ofNullable(embedded).map(Embedded::eigenaar).map(Eigenaar::rechtsvorm)
                .filter(value -> !value.isBlank());
    }

    /// Returns the establishment number (vestigingsnummer) of the main establishment, empty when none.
    public Optional<String> vestigingsnummer() {
        return Optional.ofNullable(embedded).map(Embedded::hoofdvestiging).map(Vestiging::vestigingsnummer)
                .filter(value -> !value.isBlank());
    }

    /// Returns the main-establishment address as the register's own display line, the `volledigAdres` of the first
    /// hoofdvestiging address, empty when the register returned none.
    public Optional<String> hoofdvestigingAddress() {
        return Optional.ofNullable(embedded).map(Embedded::hoofdvestiging).map(Vestiging::adressen)
                .flatMap(adressen -> adressen.stream().map(Adres::volledigAdres).filter(Optional::isPresent)
                        .map(Optional::get).findFirst());
    }

    /// Returns the registration start date, empty when not provided.
    public Optional<LocalDate> registrationStartDate() {
        return Optional.ofNullable(materieleRegistratie).map(MaterieleRegistratie::datumAanvang)
                .filter(value -> !value.isBlank()).map(Basisprofiel::parseKvkDate);
    }

    /// Returns the registration end date, empty while the registration is open-ended. A past date means the company is
    /// deregistered.
    ///
    /// @implNote Parsed from KVK's compact `yyyyMMdd` form, tolerating a dashed ISO date should the API return one.
    public Optional<LocalDate> registrationEndDate() {
        return Optional.ofNullable(materieleRegistratie).map(MaterieleRegistratie::datumEinde)
                .filter(value -> !value.isBlank()).map(Basisprofiel::parseKvkDate);
    }

    private static LocalDate parseKvkDate(String value) {
        return value.contains("-") ? LocalDate.parse(value) : LocalDate.parse(value, KVK_COMPACT_DATE);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MaterieleRegistratie(@Nullable String datumAanvang, @Nullable String datumEinde) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Embedded(@Nullable Vestiging hoofdvestiging, @Nullable Eigenaar eigenaar) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Vestiging(@Nullable String vestigingsnummer, @Nullable List<Adres> adressen) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Eigenaar(@Nullable String rechtsvorm) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Adres(@Nullable String type, @JsonProperty("volledigAdres") @Nullable String volledigAdresValue) {

        Optional<String> volledigAdres() {
            return Optional.ofNullable(volledigAdresValue).filter(value -> !value.isBlank());
        }
    }
}
