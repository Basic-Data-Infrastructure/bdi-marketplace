package org.bdinetwork.marketplace.asr.onboarding.kbo;

import java.util.List;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import org.bdinetwork.marketplace.asr.onboarding.kbo.KbodataEnterprise.AddressEnvelope;
import org.bdinetwork.marketplace.asr.onboarding.kbo.KbodataEnterprise.DenominationEnvelope;
import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;
import org.jspecify.annotations.Nullable;

/// A MicroProfile REST client for the kbodata.app v2 commercial wrapper. The enterprise resource carries the active
/// flag, dates and legal form but neither names nor address, so one register snapshot costs three calls: the enterprise,
/// its denominations and its address. Each reply is `null` when the body is a JSON `null`.
///
/// @implNote Configuration under config key `kbodata-api`, in `application.properties`:
/// - `cbe.kbodata.base-url` / `quarkus.rest-client.kbodata-api.url` — `https://api.kbodata.app/v2/` in every profile.
///   The sandbox `https://api.kbodata.io/v2/` answers in an unwrapped shape [KbodataCbeClient] refuses, so it is not
///   supported.
/// - `cbe.kbodata.token` — the Bearer token from `https://en.login.kbodata.app`, secret-injected. The header value comes
///   from the derived `cbe.kbodata.authorization` property (`Bearer ${cbe.kbodata.token:}`), which keeps the annotation
///   a single `${...}` expression that resolves lazily per request rather than at bean creation.
@Path("/enterprise")
@RegisterRestClient(configKey = "kbodata-api")
@ClientHeaderParam(name = "Authorization", value = "${cbe.kbodata.authorization}")
public interface KbodataApi {

    /// Fetches the enterprise resource: active flag, start and end date, legal form.
    @GET
    @Path("/{enterpriseNumber}")
    @Nullable
    KbodataEnterprise enterprise(@PathParam("enterpriseNumber") String enterpriseNumber);

    /// Fetches every name the register carries for the enterprise.
    @GET
    @Path("/{enterpriseNumber}/denominations")
    @Nullable
    List<DenominationEnvelope> denominations(@PathParam("enterpriseNumber") String enterpriseNumber);

    /// Fetches the main-office address.
    @GET
    @Path("/{enterpriseNumber}/address")
    @Nullable
    AddressEnvelope address(@PathParam("enterpriseNumber") String enterpriseNumber);
}
