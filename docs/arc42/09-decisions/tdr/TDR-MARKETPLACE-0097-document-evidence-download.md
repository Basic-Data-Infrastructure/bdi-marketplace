---
owner: MARKETPLACE
status: Accepted
lastUpdate: 2026-12-07
---

# TDR-MARKETPLACE-0097: Document Evidence Download

## Status
Accepted

## Context
Participants and admins need to see evidence details in read-only mode, even after an onboarding request has been submitted. For document-based evidence, the stored PDF must be downloadable.

The existing `DocumentService` (ADR-00021) provides low-level document storage and retrieval with a strict uploader-only/admin-only read policy. We need to expose this via a REST endpoint while ensuring that the current owner of the `OnboardingRequest` associated with the evidence is also authorized to download it.

## Decision
We will add a specialized download endpoint for document evidence and expose additional details in the evidence response DTOs.

1.  **Expose Details**: Use the eHerkenning-specific term `actingSubjectPseudonym` in the `evidence` map (formerly `evidenceDetails`) to maintain domain-correct terminology within the eHerkenning module.
2.  **Download Endpoint**: Add `GET /v1/onboarding-requests/{requestId}/identifiers/{identifierId}/evidence/{evidenceId}/document` to `DocumentEvidenceResource`.
3.  **Authorization**:
    -   The endpoint is guarded by `OnboardingTransitions.findOwned(requestId, actor)` for participants, ensuring they can only access evidence belonging to their own requests (regardless of the request status).
    -   Admins with the `ASSOCIATION_ADMIN` role are granted access to any evidence document.
4.  **Implementation**: The `DocumentEvidenceService.download` method will bridge between the onboarding domain and the document store. It will use a `CallerContext` with administrative rights to call `DocumentService.read`, relying on the higher-level authorization performed by the resource.
5.  **Response**: The endpoint will return the document as a byte stream with `Content-Type` matching the document's MIME type and a `Content-Disposition: attachment` header containing the original filename.

## Consequences
-   Participants can verify their uploaded evidence throughout the onboarding process and after submission.
-   Admins can easily review evidence documents during the approval process.
-   Authorization is cleanly separated between the onboarding request ownership (high-level) and the document store access (low-level).
-   Consistent naming for specialized evidence details (`actingSubjectPseudonym` for eHerkenning).
