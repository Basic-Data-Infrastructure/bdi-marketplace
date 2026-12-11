package org.bdinetwork.marketplace.asr.onboarding.kbo;

import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/// A Jackson view of the kbodata.app v2 `GET /enterprise/{enterpriseNumber}` reply, reduced to the register facts
/// [KbodataCbeClient] maps onto [EnterpriseSnapshot]. Production wraps every resource in an envelope named after the
/// resource (`{"Enterprise": {…}}`), and the enterprise resource carries neither names nor address: those are the
/// sub-resources `/denominations` ([DenominationEnvelope]) and `/address` ([AddressEnvelope]).
///
/// @implNote Field names follow the wrapper's production schema verbatim
///           (`docs/ai/research/kbo-kbodata-wrapper-research.md`); the wire names are the contract, including the
///           capitalised envelope and `JuridicalForm` keys.
///
///           Every field is nullable and unknown properties are ignored, so a shape the records do not know
///           deserialises to nulls without an error. [KbodataCbeClient] therefore fails loudly on a missing envelope
///           rather than mapping an empty reply.
@JsonIgnoreProperties(ignoreUnknown = true)
public record KbodataEnterprise(@JsonProperty("Enterprise") @Nullable Body enterprise) {

    /// The enterprise resource itself.
    ///
    /// @param dateStart     the registration start date, `yyyy-MM-dd`
    /// @param dateEnd       the registration end date; null while the registration is open-ended
    /// @param juridicalForm the legal form
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Body(
            @Nullable String enterpriseNumber,
            boolean active,
            @Nullable String dateStart,
            @Nullable String dateEnd,
            @JsonProperty("JuridicalForm") @Nullable JuridicalForm juridicalForm) {
    }

    /// The enterprise's legal form (`610` Besloten Vennootschap), rendered in the wrapper's languages.
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record JuridicalForm(
            @Nullable String juridicalFormCode,
            @Nullable Translated description,
            @Nullable Translated abbreviation) {
    }

    /// One item of the `GET /enterprise/{enterpriseNumber}/denominations` list: the denomination in its envelope.
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DenominationEnvelope(@JsonProperty("Denomination") @Nullable Denomination denomination) {
    }

    /// One name as the wrapper carries it, in one language and under one wrapper denomination type.
    ///
    /// @param language one of `unknown`, `nl`, `en`, `fr`, `de`
    /// @param value    the name as registered
    /// @param type     the wrapper's semantic type, translated to a CBE numeric code by
    ///                 [KbodataCbeClient#CBE_TYPE_CODE_BY_WRAPPER_TYPE]
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Denomination(@Nullable String language, @Nullable String value, @Nullable String type) {
    }

    /// The `GET /enterprise/{enterpriseNumber}/address` reply: the main-office address in its envelope.
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AddressEnvelope(@JsonProperty("Address") @Nullable Address address) {
    }

    /// The main-office address. The wrapper renders `street` and `city` in Dutch and French.
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Address(
            @Nullable Translated street,
            @Nullable String addressNumber,
            @Nullable String zipcode,
            @Nullable Translated city,
            @Nullable String countryCode) {
    }

    /// The renderings of one multilingual wrapper field. The wrapper shares this shape across `street`, `city`,
    /// `country`, legal-form `description` and denomination `typeDescription`; each reader takes the languages it needs.
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Translated(@Nullable String nl, @Nullable String fr, @Nullable String de, @Nullable String en) {
    }
}
