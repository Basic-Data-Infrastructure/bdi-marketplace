package org.bdinetwork.marketplace.asr.onboarding.kvk;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/// A MicroProfile REST client for the paid KVK Basisprofiel API, `GET /api/v1/basisprofielen/{kvkNummer}` at EUR 0.02
/// per query. [NlKvkEnricher] is the only production caller, and it calls once per KvK identifier on the request.
///
/// @apiNote The trigger policy is the spend control, so no response cache sits in front of this client.
/// @implNote `${kvk.api.key}` sits in a `@ClientHeaderParam` on an interface, so it resolves lazily per outgoing
///           request. A `@ConfigProperty` constructor parameter of type `String` would instead resolve at bean
///           instantiation and abort startup whenever the property is absent.
///
///           Configuration under config key `kvk-api`, in `application.properties`:
///
/// - `kvk.api.base-url` / `quarkus.rest-client.kvk-api.url` — prod `https://api.kvk.nl/api/v1`; `%dev` points at the
///   public KVK test environment `https://api.kvk.nl/test/api/v1`.
/// - `kvk.api.key` — KVK's custom scheme is the lowercase `apikey` header, not `X-Api-Key`. The key is secret-injected;
///   `%dev` uses the key KVK publishes for its test environment. While it is unset, [NlKvkEnricher] does not resolve, so
///   nothing calls this client.
/// - `quarkus.rest-client.kvk-api.tls-configuration-name=kvk` — a named TLS registry entry whose PEM trust store bundles
///   the *Staat der Nederlanden Private Root CA – G1* chain KVK documents for its endpoints. That root is absent from
///   default OS and JDK trust stores.
@Path("/basisprofielen")
@RegisterRestClient(configKey = "kvk-api")
@ClientHeaderParam(name = "apikey", value = "${kvk.api.key}")
public interface KvkBasisprofielClient {

    /// Fetches the Basisprofiel for one KVK number. One call is one query charge.
    @GET
    @Path("/{kvkNummer}")
    Basisprofiel basisprofiel(@PathParam("kvkNummer") String kvkNummer);
}
