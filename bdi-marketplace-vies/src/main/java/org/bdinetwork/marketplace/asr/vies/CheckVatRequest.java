package org.bdinetwork.marketplace.asr.vies;

import org.jspecify.annotations.Nullable;

/// A `check-vat-number` request body for VIES: the VAT number split into its ISO country code and the rest, plus the
/// requester's own VAT number.
///
/// @apiNote VIES returns a consultation number proving the check was made only when both requester fields are sent.
/// @param countryCode              the two-letter ISO country of the VAT number being checked (e.g. `BE`)
/// @param vatNumber                the VAT number without its country prefix (e.g. `0439291125`)
/// @param requesterMemberStateCode the checking party's country code, null when unconfigured
/// @param requesterNumber          the checking party's VAT number, null when unconfigured
public record CheckVatRequest(
        String countryCode,
        String vatNumber,
        @Nullable String requesterMemberStateCode,
        @Nullable String requesterNumber) {
}
