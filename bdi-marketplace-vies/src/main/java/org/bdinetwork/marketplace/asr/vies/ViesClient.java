package org.bdinetwork.marketplace.asr.vies;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/// A MicroProfile REST client for the keyless EU VIES REST API: `POST check-vat-number`.
///
/// @apiNote VIES answers HTTP 200 for service faults too and carries the failure in the body, so a caller reads
///          [CheckVatResponse#isFault] rather than the status code.
/// @implNote VIES enforces fair use by blocking IP addresses and VAT numbers; the trigger policy holds the volume down
///           to one call per unvalidated VAT number per Enrichment Run pass, plus at most `vies.retry.max-attempts - 1`
///           paced retries when VIES answers busy, unavailable or timed out (see `ViesEnricher`). The target endpoint
///           comes from `quarkus.rest-client.vies-api.url`, set in `application.properties` from `vies.api.base-url`
///           (appending `/check-vat-number` in production). Under `%dev` that points at the VIES test service
///           (`.../check-vat-test-service`), whose magic numbers (100 = valid, 200 = invalid) exercise the wire contract
///           without reaching a member-state register.
@RegisterRestClient(configKey = "vies-api")
public interface ViesClient {

    /// The live VIES endpoint (production).
    String PRODUCTION_URL = "https://ec.europa.eu/taxation_customs/vies/rest-api/check-vat-number";

    /// The VIES test-service endpoint (%dev).
    String TEST_SERVICE_URL = "https://ec.europa.eu/taxation_customs/vies/rest-api/check-vat-test-service";

    /// Validates one VAT number against the member-state register that issued it.
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    CheckVatResponse checkVatNumber(CheckVatRequest request);
}
