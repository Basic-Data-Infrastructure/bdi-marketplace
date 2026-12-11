package org.bdinetwork.marketplace.asr.document.internal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

import org.bdinetwork.asr.attribute.AttestationTypeResolver;
import org.bdinetwork.asr.attribute.DocumentEvidenceRepository;
import org.bdinetwork.asr.attribute.EvidenceService;
import org.bdinetwork.asr.attribute.NewEvidence;
import org.bdinetwork.asr.attribute.dto.EvidenceResp;
import org.bdinetwork.asr.attribute.entity.DocumentEvidence;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.asr.attribute.entity.LegalEntityIdentifier;
import org.bdinetwork.asr.common.Actor;
import org.bdinetwork.asr.common.ContentDispositions;
import org.bdinetwork.asr.config.Roles;
import org.bdinetwork.asr.document.CallerContext;
import org.bdinetwork.asr.document.DocumentService;
import org.bdinetwork.asr.document.DocumentTypes;
import org.bdinetwork.asr.document.NewDocument;
import org.bdinetwork.asr.document.dto.DocumentResp;
import org.bdinetwork.asr.document.exceptions.DisallowedMimeTypeException;
import org.bdinetwork.asr.document.exceptions.DocumentTooLargeException;
import org.bdinetwork.asr.onboarding.OnboardingReads;
import org.bdinetwork.asr.onboarding.OnboardingTransitions;
import org.bdinetwork.marketplace.asr.document.DocumentEvidenceTypes;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import org.jspecify.annotations.Nullable;

/// A service that stores an uploaded document as [DocumentEvidence] and serves it back to authorised callers.
@ApplicationScoped
public class DocumentEvidenceService {

    private static final Logger log = Logger.getLogger(DocumentEvidenceService.class);

    private static final String PDF_EXTENSION = ".pdf";
    private static final String APPLICATION_PDF = "application/pdf";
    private static final String APPLICATION_OCTET_STREAM = "application/octet-stream";
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of("application/pdf", "application/x-pdf");
    private static final byte[] PDF_MAGIC_BYTES = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private final DocumentService documentService;
    private final DocumentEvidenceRepository documentEvidences;
    private final EvidenceService evidenceService;
    private final OnboardingTransitions transitions;
    private final OnboardingReads reads;
    private final DocumentEvidenceIngestConfig ingestConfig;
    private final AttestationTypeResolver attestationTypes;

    @Inject
    public DocumentEvidenceService(
            DocumentService documentService,
            DocumentEvidenceRepository documentEvidences,
            EvidenceService evidenceService,
            OnboardingTransitions transitions,
            OnboardingReads reads,
            DocumentEvidenceIngestConfig ingestConfig,
            AttestationTypeResolver attestationTypes) {
        this.documentService = documentService;
        this.documentEvidences = documentEvidences;
        this.evidenceService = evidenceService;
        this.transitions = transitions;
        this.reads = reads;
        this.ingestConfig = ingestConfig;
        this.attestationTypes = attestationTypes;
    }

    /// Stores the uploaded file as a document and records pending evidence of `evidenceType` on the identifier. A
    /// Rejected or Expired evidence of the same type there is marked superseded by it, and kept for the admin.
    ///
    /// @param intakeCountry the Intake Country of the request holding `identifier`, or null while none is stamped
    /// @param evidenceType  one of the [DocumentEvidenceTypes] constants
    /// @return the recorded evidence as its uploader reads it, naming no one, carrying the stored document's id and file
    ///         name among its details
    /// @throws BadRequestException when no evidence-type catalogue for `intakeCountry` declares `evidenceType` for the
    ///                             identifier's scheme
    public EvidenceResp addEvidence(
            LegalEntityIdentifier identifier,
            @Nullable String intakeCountry,
            String evidenceType,
            FileUpload file,
            Actor actor) {
        var attested = attestedBy(evidenceType, intakeCountry, identifier);
        var predecessor = evidenceService.replaceableDocumentEvidence(identifier, evidenceType);

        var document = storeEvidenceDocument(file, actor);

        // The attribute module owns creating and persisting the Evidence row; this satellite only attaches its
        // document-specific row to the returned entity.
        var evidence = evidenceService.record(identifier,
                new NewEvidence(evidenceType, Evidence.Source.ByParticipant, Evidence.Status.Pending, actor.sub()),
                attested);

        var docEv = new DocumentEvidence();
        docEv.evidence = evidence;
        docEv.documentId = document.id();
        docEv.createdBy = actor.sub();
        documentEvidences.persist(docEv);

        predecessor.ifPresent(previous -> {
            evidenceService.supersede(previous, evidence);
            log.infof("Evidence %s for identifier %s replaces superseded evidence %s", evidence.id, identifier.id,
                    previous.id);
        });

        evidenceService.auditUpload(evidence, document.id(), document.fileName(), predecessor.orElse(null), actor);

        log.infof("Evidence %s added for identifier %s (stored as document %s)", evidence.id, identifier.id,
                document.id());
        return EvidenceResp.from(evidence, Map.of("documentId", document.id(), "fileName", document.fileName()));
    }

    /// Returns the Attestation Types an upload of `evidenceType` attests to `identifier`, resolved before anything is
    /// stored so that a refused upload leaves no document behind.
    private Set<String> attestedBy(
            String evidenceType,
            @Nullable String intakeCountry,
            LegalEntityIdentifier identifier) {
        try {
            return attestationTypes.attestationTypes(evidenceType, intakeCountry, identifier);
        } catch (IllegalStateException undeclared) {
            throw new BadRequestException("Evidence type %s is not admitted on identifier scheme %s in country %s"
                    .formatted(evidenceType, identifier.identifierUri.scheme(), intakeCountry), undeclared);
        }
    }

    private DocumentResp storeEvidenceDocument(FileUpload file, Actor actor) {
        if (file.uploadedFile() == null) {
            log.error("FileUpload.uploadedFile() is null for " + file.fileName());
            throw new BadRequestException("Uploaded file not stored on disk");
        }

        var contentType = determineContentType(file);
        if (!ALLOWED_MIME_TYPES.contains(contentType)) {
            throw new DisallowedMimeTypeException(
                    "Content type '%s' (normalized: '%s') not allowed. Allowed types are: %s"
                            .formatted(file.contentType(), contentType, ALLOWED_MIME_TYPES));
        }

        long size;
        try {
            size = Files.size(file.uploadedFile());
        } catch (IOException e) {
            throw new BadRequestException("Could not read uploaded file size: " + file.fileName(), e);
        }

        var cap = ingestConfig.maxSizeBytesByType().get(contentType);
        if (cap != null && size > cap) {
            throw new DocumentTooLargeException(
                    "Document of %d bytes exceeds the %d-byte cap for %s".formatted(size, cap, contentType));
        }

        try {
            if (!startsWithPdfMagicBytes(file.uploadedFile())) {
                throw new DisallowedMimeTypeException(
                        "Uploaded file's content does not start with the PDF signature '%PDF-'");
            }
        } catch (IOException e) {
            throw new BadRequestException("Could not read uploaded file: " + file.fileName(), e);
        }

        try (InputStream inputStream = Files.newInputStream(file.uploadedFile())) {
            var newDoc = new NewDocument(DocumentTypes.REGISTRY_EXTRACT, contentType, file.fileName(), null);
            return documentService.store(new CallerContext(actor.sub(), Collections.emptySet()), newDoc, inputStream);
        } catch (IOException e) {
            throw new BadRequestException("Could not read uploaded file: " + file.fileName(), e);
        }
    }

    private String determineContentType(FileUpload file) {
        var rawContentType = file.contentType();
        var normalized = normalizeContentType(rawContentType);
        if ((APPLICATION_OCTET_STREAM.equals(normalized) || normalized.isEmpty())
                && file.fileName() != null
                && file.fileName().toLowerCase(Locale.ROOT).endsWith(PDF_EXTENSION)) {
            log.infof("Falling back to %s for file %s with MIME type %s", APPLICATION_PDF, file.fileName(),
                    rawContentType);
            return APPLICATION_PDF;
        }
        return normalized;
    }

    private static String normalizeContentType(String contentType) {
        if (contentType == null) {
            return "";
        }
        int semicolon = contentType.indexOf(';');
        return (semicolon == -1 ? contentType : contentType.substring(0, semicolon)).trim()
                .toLowerCase(Locale.ROOT);
    }

    private static boolean startsWithPdfMagicBytes(Path uploadedFile) throws IOException {
        try (InputStream is = Files.newInputStream(uploadedFile)) {
            var header = is.readNBytes(PDF_MAGIC_BYTES.length);
            return Arrays.equals(header, PDF_MAGIC_BYTES);
        }
    }

    /// Returns the document behind one evidence of an onboarding request as an attachment response.
    ///
    /// @apiNote This method decides access itself, so callers hand it identity and roles (a [CallerContext]) rather than
    ///          a decision. Unless the caller holds the association-admin role, it must own the request.
    /// @param caller the caller's own subject and realm roles
    /// @return an attachment response carrying the document bytes and its stored content type
    public Response download(UUID requestId, UUID evidenceId, CallerContext caller) {
        // Non-admins must own the request; findOwned throws 403/404 otherwise. Either way the request is loaded so
        // its held identifiers can scope the evidence lookup below.
        var request = caller.hasRole(Roles.ASSOCIATION_ADMIN) ? reads.findById(requestId)
                : transitions.findOwned(requestId, new Actor(caller.sub()));

        var evidence = evidenceService.findAmongIdentifiers(request.legalEntityIdentifiersViaJoin(), evidenceId)
                .orElseThrow(
                        () -> new NotFoundException("Evidence " + evidenceId + " not found in request " + requestId));

        if (!DocumentEvidenceTypes.isDocument(evidence.type)) {
            throw new BadRequestException("Evidence " + evidenceId + " is not a document");
        }

        var docEv = documentEvidences.find("evidence", evidence).firstResultOptional()
                .orElseThrow(() -> new NotFoundException("No document linked to evidence " + evidenceId));

        // readTrusted bypasses the document store's creator-ownership gate, which the request owner or an admin
        // rarely satisfies; the request-ownership check above is this read's authorization boundary.
        var retrieved = documentService.readTrusted(caller, docEv.documentId, evidenceId);

        return Response.ok(retrieved.content()).type(retrieved.document().contentType())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDispositions.attachment(retrieved.document().fileName()))
                .build();
    }

}
