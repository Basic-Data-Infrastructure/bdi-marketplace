package org.bdinetwork.marketplace.asr.eherkenning.rest;

import java.util.UUID;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import org.bdinetwork.asr.common.RequestorActor;
import org.bdinetwork.asr.config.Roles;
import org.bdinetwork.asr.onboarding.OnboardingTransitions;
import org.bdinetwork.asr.onboarding.dto.StepUpResultResp;
import org.bdinetwork.asr.onboarding.dto.StepUpStartResp;
import org.bdinetwork.marketplace.asr.eherkenning.internal.EHerkenningStepUpOutcomes;
import org.bdinetwork.marketplace.asr.eherkenning.internal.EHerkenningTokenVerifier;
import org.bdinetwork.marketplace.asr.eherkenning.rest.dto.EHerkenningTokenReq;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import static org.bdinetwork.marketplace.asr.eherkenning.internal.EHerkenningClaimVerificationProvider.VALIDATION_SOURCE;

import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.common.annotation.RunOnVirtualThread;

/// The eHerkenning step-up endpoints for one onboarding request: start a broker round, then complete it from the signed
/// token the round yields.
///
/// @apiNote Every endpoint requires the requestor role and rejects a request the caller does not own. A completion whose
///          token carries no KvK number is refused with 400 (`urn:asr:problem:missing-kvk-number`), and one below
///          substantial assurance (LoA3) with 400 (`urn:asr:problem:insufficient-assurance`); neither records evidence.
@Path("/v1/onboarding-requests/{requestId}/eherkenning")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RunOnVirtualThread
@ApplicationScoped
public class EHerkenningResource {

    private final OnboardingTransitions transitions;
    private final EHerkenningTokenVerifier tokenVerifier;
    private final EHerkenningStepUpOutcomes outcomes;
    private final SecurityIdentity identity;

    @Inject
    public EHerkenningResource(
            OnboardingTransitions transitions,
            EHerkenningTokenVerifier tokenVerifier,
            EHerkenningStepUpOutcomes outcomes,
            SecurityIdentity identity) {
        this.transitions = transitions;
        this.tokenVerifier = tokenVerifier;
        this.outcomes = outcomes;
        this.identity = identity;
    }

    @POST
    @Path("/start")
    @RolesAllowed(Roles.REQUESTOR)
    @Consumes(MediaType.WILDCARD)
    public StepUpStartResp startStepUp(@PathParam("requestId") UUID requestId) {
        return new StepUpStartResp(transitions.startStepUp(requestId, RequestorActor.of(identity), VALIDATION_SOURCE));
    }

    @POST
    @Path("/token")
    @RolesAllowed(Roles.REQUESTOR)
    @APIResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = StepUpResultResp.class)))
    @APIResponse(responseCode = "400", description = "Among others: the token carries no KvK number (problem type `urn:asr:problem:missing-kvk-number`), its assurance is below substantial (problem type `urn:asr:problem:insufficient-assurance`), or it fails verification (problem type `urn:asr:problem:eherkenning-token`); none records evidence.")
    public StepUpResultResp completeStepUpWithToken(
            @PathParam("requestId") UUID requestId,
            @Valid EHerkenningTokenReq body) {
        // Verified outside any transaction: with a JWKS key source verification may fetch over the network, and
        // complete() opens its own transaction (TDR-MARKETPLACE-0096).
        var claims = tokenVerifier.verify(body.token());
        return outcomes.complete(requestId, claims, RequestorActor.of(identity));
    }
}
