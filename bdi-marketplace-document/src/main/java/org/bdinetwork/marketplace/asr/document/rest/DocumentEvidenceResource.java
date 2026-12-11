package org.bdinetwork.marketplace.asr.document.rest;

import java.util.UUID;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import org.bdinetwork.asr.attribute.LegalEntityIdentifiers;
import org.bdinetwork.asr.attribute.dto.EvidenceResp;
import org.bdinetwork.asr.common.RequestorActor;
import org.bdinetwork.asr.config.Roles;
import org.bdinetwork.asr.document.CallerContext;
import org.bdinetwork.asr.onboarding.OnboardingTransitions;
import org.bdinetwork.marketplace.asr.document.internal.DocumentEvidenceService;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import org.jspecify.annotations.Nullable;

import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.common.annotation.RunOnVirtualThread;

/// A resource for uploading documents as evidence of an onboarding request's identifiers, and downloading them again.
@Path("/v1/onboarding-requests/{requestId}/identifiers/{identifierId}/evidence")
@Produces(MediaType.APPLICATION_JSON)
@RunOnVirtualThread
@Tag(name = "Document Evidence", description = "Management of document-based evidence.")
public class DocumentEvidenceResource {

    private static final Logger log = Logger.getLogger(DocumentEvidenceResource.class);

    private final DocumentEvidenceService documentEvidenceService;
    private final OnboardingTransitions transitions;
    private final LegalEntityIdentifiers identifiers;
    private final SecurityIdentity identity;

    @Inject
    public DocumentEvidenceResource(
            DocumentEvidenceService documentEvidenceService,
            OnboardingTransitions transitions,
            LegalEntityIdentifiers identifiers,
            SecurityIdentity identity) {
        this.documentEvidenceService = documentEvidenceService;
        this.transitions = transitions;
        this.identifiers = identifiers;
        this.identity = identity;
    }

    /// Uploads a document as evidence for one identifier of an editable onboarding request.
    @POST
    @RolesAllowed(Roles.REQUESTOR)
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Transactional
    @Operation(summary = "Upload evidence document", description = """
            Uploads a document (typically a PDF) as evidence for a specific identifier.
            The request must be in an editable state (Created, InProgress or SentBack).
            The optional kind names what the document is: a mandate when absent, or a register
            extract, which is admitted only where the request's country declares it for the
            identifier's scheme (the KBO number of a Belgian request).
            """)
    @APIResponse(responseCode = "200", description = "Evidence uploaded successfully.", content = @Content(schema = @Schema(implementation = EvidenceResp.class)))
    @APIResponse(responseCode = "400", description = """
            Invalid file or request, an unknown kind, or a kind the request's country does not \
            admit on this identifier.""")
    @APIResponse(responseCode = "403", description = "Caller lacks the requestor role, or does not own the request.")
    @APIResponse(responseCode = "404", description = "No onboarding request or identifier with that id.")
    public EvidenceResp addEvidence(
            @PathParam("requestId") UUID requestId,
            @PathParam("identifierId") UUID identifierId,
            @RestForm("file") FileUpload file,
            @RestForm("kind") @Schema(implementation = DocumentUploadKind.class, description = "What the document is; a mandate when absent.") @Nullable String kind) {
        var actor = RequestorActor.of(identity);
        log.infof("Adding document evidence for identifier %s in onboarding request %s (file: %s, actor: %s)",
                identifierId, requestId, file.fileName(), actor.sub());

        // loadEditableOwned rejects a caller who does not own the request, and a request that is not editable.
        var request = transitions.loadEditableOwned(requestId, actor);
        var identifier = request.legalEntityIdentifiersViaJoin().stream().filter(i -> i.id.equals(identifierId))
                .findFirst().orElseThrow(
                        () -> new NotFoundException(
                                "Identifier " + identifierId + " not found in request " + request.id));

        var resp = documentEvidenceService.addEvidence(identifier, request.intakeCountry,
                DocumentUploadKind.of(kind).evidenceType(), file,
                actor);

        identifiers.writeAndFlush(identifier);

        return resp;
    }

    /// Downloads the document behind one evidence of an onboarding request.
    @GET
    @Path("{evidenceId}/document")
    @RolesAllowed({ Roles.REQUESTOR, Roles.ASSOCIATION_ADMIN })
    @Transactional
    @Operation(summary = "Download evidence document", description = """
            Downloads the PDF document associated with a specific evidence.
            Allowed for the request owner or an association admin.
            """)
    @APIResponse(responseCode = "200", description = "Document downloaded successfully.", content = @Content(mediaType = MediaType.APPLICATION_OCTET_STREAM))
    @APIResponse(responseCode = "403", description = "Caller does not own the request and is not an admin.")
    @APIResponse(responseCode = "404", description = "No onboarding request, identifier or evidence with that id.")
    public Response downloadEvidenceDocument(
            @PathParam("requestId") UUID requestId,
            @PathParam("identifierId") UUID identifierId,
            @PathParam("evidenceId") UUID evidenceId) {
        var actor = RequestorActor.of(identity);
        log.infof("Downloading document evidence %s for identifier %s in onboarding request %s (actor: %s)", evidenceId,
                identifierId, requestId, actor.sub());

        // The service decides access itself; this boundary only translates SecurityIdentity into the caller's
        // subject and realm roles.
        return documentEvidenceService.download(requestId, evidenceId,
                new CallerContext(actor.sub(), identity.getRoles()));
    }

}
