package org.bdinetwork.marketplace.asr.onboarding.gleif;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;

import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/// A MicroProfile REST client for the public GLEIF LEI-records search, mapping a national register number to an LEI:
/// `GET /api/v1/lei-records?filter[entity.registeredAt]={RA}&filter[entity.registeredAs]={number}`.
///
/// @implNote The GLEIF API is public, keyless and production-only; no sandbox exists. Rate limits are undocumented but
///           real (roughly 60 requests per minute, 429s under load), and the trigger policy holds the volume down to one
///           lookup per Enrichment Run, so this client neither throttles nor caches. Responses use the JSON:API media
///           type (`application/vnd.api+json`), which plain Jackson parses; [LeiRecords] models the fields consumed. The
///           base URL comes from `quarkus.rest-client.gleif-api.url`, set from `gleif.api.base-url`
///           in `application.properties`.
@Path("/lei-records")
@RegisterRestClient(configKey = "gleif-api")
public interface GleifLeiClient {

    /// The production base URL, also configured as `gleif.api.base-url` in `application.properties`. Tests assert the
    /// configured value against this constant, and the live smoke test builds its client from it.
    String PRODUCTION_BASE_URL = "https://api.gleif.org/api/v1";

    /// Searches LEI records by registration authority and local register number. Zero rows (`data: []`) is the normal
    /// answer for a company without an LEI; GLEIF reports errors as JSON:API error documents on non-2xx statuses.
    ///
    /// @param registrationAuthority the GLEIF RA code: `RA000463` = NL KVK, `RA000025` = BE KBO (`RA000027` is Benin)
    /// @param registeredAs          the local register number as GLEIF stores it, unnormalised
    @GET
    @Produces("application/vnd.api+json")
    LeiRecords byRegisterNumber(
            @QueryParam("filter[entity.registeredAt]") String registrationAuthority,
            @QueryParam("filter[entity.registeredAs]") String registeredAs);
}
