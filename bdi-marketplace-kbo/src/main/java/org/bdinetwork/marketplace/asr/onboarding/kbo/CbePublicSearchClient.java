package org.bdinetwork.marketplace.asr.onboarding.kbo;

import java.util.Optional;

/// A one-operation seam over the Belgian enterprise register: look one enterprise up by its enterprise number. Every
/// invocation is paid — one read of the deployment's kbodata.app subscription, which the adapter serves with several
/// HTTP calls. [BeKboEnricher] is the only production caller and invokes it at most once per Enrichment Run.
///
/// @apiNote The trigger policy is the spend control, so no response cache sits behind this seam.
/// @implNote [KbodataCbeClient] is the only implementation. This stays a plain interface rather than a MicroProfile REST
///           client so every default-verify test can stub it in-process, which keeps CI free of network and credentials.
public interface CbePublicSearchClient {

    /// Fetches the register snapshot for one enterprise number, dotted or bare; the wire form is normalised.
    ///
    /// @param enterpriseNumber the Belgian enterprise number, e.g. `0314595348` or `0314.595.348`
    /// @return what the register said about the enterprise, or empty when not found in the register
    /// @throws IllegalStateException when the register cannot answer: a transport failure or a non-404 non-2xx response
    Optional<EnterpriseSnapshot> readEnterprise(String enterpriseNumber);
}
