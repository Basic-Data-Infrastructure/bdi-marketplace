package org.bdinetwork.marketplace.asr.eherkenning.rest.dto;

import jakarta.validation.constraints.NotBlank;

import static org.bdinetwork.asr.error.ViolationMessages.EHERKENNING_TOKEN_NOT_BLANK;

/// The token-accepting eHerkenning step-up `complete` payload, carrying the short-lived signed token as transient
/// transport for the brokered claims.
///
/// @apiNote Claims are read from the verified token payload alone, not from this request body and not from a Keycloak
///          user attribute. Verification runs before any claim is extracted, so a bad token persists nothing.
/// @param token the compact signed transient token from the broker round-trip; required and non-blank, so a missing
///              token is a 400
public record EHerkenningTokenReq(@NotBlank(message = EHERKENNING_TOKEN_NOT_BLANK) String token) {
}
