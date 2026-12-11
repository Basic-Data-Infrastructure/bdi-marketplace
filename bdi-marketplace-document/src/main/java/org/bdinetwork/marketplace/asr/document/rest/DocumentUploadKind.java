package org.bdinetwork.marketplace.asr.document.rest;

import java.util.Arrays;
import java.util.stream.Collectors;

import jakarta.ws.rs.BadRequestException;

import org.bdinetwork.marketplace.asr.document.DocumentEvidenceTypes;
import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonValue;

/// What an applicant's uploaded document is, as the upload's `kind` form field names it, and the evidence type each
/// kind records.
public enum DocumentUploadKind {

    MANDATE("mandate", DocumentEvidenceTypes.EVIDENCE_TYPE),
    REGISTER_EXTRACT("register-extract", DocumentEvidenceTypes.REGISTER_EXTRACT_DOCUMENT);

    private final String wireName;
    private final String evidenceType;

    DocumentUploadKind(String wireName, String evidenceType) {
        this.wireName = wireName;
        this.evidenceType = evidenceType;
    }

    /// Returns the kind `kind` names, a mandate when `kind` is absent or blank.
    ///
    /// @throws BadRequestException when `kind` names no known kind
    public static DocumentUploadKind of(@Nullable String kind) {
        if (kind == null || kind.isBlank()) {
            return MANDATE;
        }
        return Arrays.stream(values()).filter(known -> known.wireName.equals(kind)).findFirst()
                .orElseThrow(() -> new BadRequestException("Unknown evidence kind '%s'; expected one of %s"
                        .formatted(kind, Arrays.stream(values()).map(DocumentUploadKind::wireName)
                                .collect(Collectors.joining(", ")))));
    }

    /// Returns the name the `kind` form field carries for this kind.
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /// Returns the [DocumentEvidenceTypes] constant an upload of this kind records.
    public String evidenceType() {
        return evidenceType;
    }
}
