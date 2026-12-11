---
owner: MARKETPLACE
status: Proposed
lastUpdate: 2026-12-07
---

```yaml
---
status: Proposed
lastUpdate: 2026-10-08
---
```

# TDR-MARKETPLACE-0074: Structured Business Register Extract Inspection and Extended Field Persistence

*Date: 2026-10-08*  
*Status: Proposed*  
*Deciders: ASR Team*

## Context and Problem Statement

When an onboarding request undergoes automated business register enrichment (`NlKvkEnricher` for NL KvK, `BeKboEnricher` for Belgian CBE/KBO), the response from the external authority is stored as a `RegisterExtract` evidence snapshot.

Previously:
1. In the admin portal (`RequestDetailsView.vue`), the Documents card restricted the "eye" (view) action strictly to evidence items with an uploaded binary document file (`details.documentId`). Structured electronic evidence records (such as register extracts) rendered no view action.
2. The check evidence modal (`CheckEvidenceModal.vue`) only showed a subset of fields filtered for specific individual checks (e.g. `register.name-match` or `register.active`), preventing administrators from reviewing the complete official registry extract in its entirety.
3. The backend `register_extract` table and `RegisterFacts` record persisted only a minimal set of fields (`officialName`, `address`, `registrationEndDate`, `alternativeNames`), omitting additional details returned by registries such as statutory name, legal form, establishment number, registration start date, and explicit registration numbers.

## Considered Options

### Option 1: Dedicated Custom Modals per Register
- **Description**: Build separate, custom modals for Dutch KvK (`KvkExtractModal`), Belgian KBO (`KboExtractModal`), etc.
- **Pros**: Bespoke visual layout tailored to national forms.
- **Cons**: High UI code duplication, difficult to maintain as new national registers or electronic evidence types are introduced.

### Option 2: Generic Electronic Evidence Inspection Modal with Extended Backend Persistence (Chosen)
- **Description**: Introduce a generic, shared `EvidenceDetailsModal` component in `portal-shared` that renders dynamic, localized key/value pairs from `evidence.details`, while expanding the backend persistence schema to capture comprehensive register attributes across all enrichers.
- **Pros**:
  - Reusable across any electronic evidence type without code changes (KvK, KBO, EUID, VAT, etc.).
  - Consistent read-only inspection experience for administrators across all national workflows.
  - Retains all relevant authority facts in the audit and evidence ledger.
- **Cons**: Requires a Liquibase schema migration for the `register_extract` table.

## Decision Outcome

**Chosen option**: Option 2 — Generic `EvidenceDetailsModal` with extended `register_extract` persistence.

### Technical Specification & Architecture

1. **Database Schema & Entity Migration**:
   - Liquibase migration changeset `016-register-extract-extended-fields.yaml` adds nullable columns to `register_extract`: `registration_number` (text), `statutory_name` (text), `legal_form` (text), `rsin` (text), `establishment_number` (text), and `registration_start_date` (date).
   - `RegisterExtract` JPA entity and `RegisterFacts` domain record are updated with these fields, maintaining backward-compatible constructors.

2. **Enrichment & Details Serialization**:
   - `Basisprofiel.java` and `NlKvkEnricher.java` map the KvK Basisprofiel payload fields: `statutaireNaam`, `_embedded.eigenaar.rechtsvorm`, `_embedded.eigenaar.rsin`, `_embedded.hoofdvestiging.vestigingsnummer`, `materieleRegistratie.datumAanvang`, and `materieleRegistratie.datumEinde`.
   - `BeKboEnricher.java` maps the CBE enterprise number and snapshot facts.
   - `RegisterExtractDetailsProvider.java` exposes all populated fields via the `details` map in `EvidenceDetailsSPI`.

3. **Frontend Component & UI Integration**:
   - `EvidenceDetailsModal.vue` (BDI Core's shared portal package) is introduced as a PrimeVue Dialog component rendering formatted, localized key-value rows, handling newlines for lists (`alternativeNames`), formatting ISO dates, and managing keyboard focus.
   - `RequestDetailsView.vue` updates row action gates: `hasDocument(evidence)` triggers `DocumentPreviewModal`, while `hasInspectableEvidence(evidence)` triggers `EvidenceDetailsModal`. The download action remains guarded strictly by `hasDocument(evidence)`.
   - Internationalization keys (`evidenceDetails`) are added to English (`en-GB.json`), Dutch (`nl-NL.json`), and German (`de-DE.json`).

### Consequences
- **Positive**:
  - Administrators can inspect complete official registry excerpts directly from the Documents card with one click.
  - All electronic evidence types gain structured inspection capabilities automatically.
  - Future registry integrations seamlessly populate the generic inspection view.
- **Negative / Neutral**:
  - Requires database migration on deployment.

## Related Documents
- ADR-00023: Test Strategy (BDI Core)
- TDR-CORE-0113: KVK Register Enrichment (BDI Core)
- TDR-CORE-0053: Attribute Module Owns Evidence-Carrying Facts (BDI Core)
- TDR-CORE-0070: A Check Declares the Attestations It Read (BDI Core)

## Status History

| Date | Status | Notes |
|------|--------|-------|
| 2026-10-08 | Proposed | Initial proposal drafted from grilling session |
