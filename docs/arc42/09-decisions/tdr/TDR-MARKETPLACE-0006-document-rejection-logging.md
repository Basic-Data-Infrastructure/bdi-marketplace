---
owner: MARKETPLACE
status: Accepted
lastUpdate: 2026-12-07
---

# TDR-MARKETPLACE-0006: Document Rejection Logging

## Status
Accepted

## Context
When users upload documents (e.g., as evidence for an onboarding request), the system may reject them due to disallowed MIME types, size limits, or expiry policy violations. Previously, these rejections were logged at the INFO level with generic messages, making it difficult for developers and users to troubleshoot 415 (Unsupported Media Type) or other rejection errors.

## Decision
We will upgrade document-related rejection logging to follow the project's structured logging guidelines:
1. **Log Level**: Use `WARN` for managed rejections (non-happy flows handled by the application).
2. **Structure**: Log messages must state what was happening, what went wrong, and the mitigation (e.g., "When storing document, the MIME type was rejected: [details]. Will return 415 Unsupported Media Type.").
3. **Transparency**: Include the list of allowed MIME types in the exception message so it appears in both server logs and the error response body sent to the client.

## Consequences
- Troubleshooting document upload issues is easier for both developers (via logs) and client-side integrators (via descriptive error messages).
- The `DisallowedMimeTypeException` now carries more information.
- All document-related rejections follow a consistent logging pattern.

## Status History

| Date | Status | Notes |
|---|---|---|
| 2026-12-07 | Accepted | Corrected the heading ID to match the migrated record identity. |
