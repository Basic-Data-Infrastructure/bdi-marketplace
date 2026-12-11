---
owner: MARKETPLACE
lastUpdate: 2026-12-07
status: Proposed
---

# TDR-MARKETPLACE-0065: KvK API Bad Request (400) Mapped to Negative Register Extract Evidence

*Date: 2026-09-21*  
*Status: Proposed*  
*Deciders: Hartmut Benz, Arjan Lamers*

## Context and Problem Statement

In COMP-1076, register consult error handling was improved to distinguish a missing company registration from an external service outage. In `NlKvkEnricher`, HTTP `404 Not Found` responses from the KvK Basisprofiel API (`/basisprofielen/{kvkNummer}`) were caught and mapped to `RegisterFacts.notFound(source)`. This records a negative `REGISTER_EXTRACT` evidence row (`entry_found = false`), allowing the `EnrichmentRun` to finish with status `SUCCESS` while downstream checks (`RegisterEntryPresentCheck` with `acceptObs = Severity.BLOCKS`) cleanly fail and prevent unauthorized onboarding approval.

However, when querying KvK for invalid KvK numbers—specifically post-2008 numbers that fail KvK's modulo-11 *elfproef* check digit formula (such as `55505202`)—the KvK API gateway returns **HTTP 400 Bad Request** with error code `IPD0004` ("Het KVK-nummer {0} is niet valide").

Under COMP-1075, the client-side check digit validator for KvK numbers was intentionally removed from intake (`CheckDigitValidator.java`) because legitimate pre-2008 regional Chamber of Commerce numbers do not follow the 11-proef formula, making the external trade register the sole authoritative judge of registration validity.

Because `NlKvkEnricher` only caught HTTP 404, any HTTP 400 response caused `translate()` to throw an `IllegalStateException`, failing the entire `EnrichmentRun` (`The latest enrichment run failed: …: KvK rejected KvK number '...': IPD0004: Het KVK-nummer ... is niet valide.`). An invalid KvK number entered by an applicant should not crash the enrichment pipeline; rather, it indicates that no valid register entry exists for the requested identifier.

## Considered Options

### Option 1: Treat HTTP 400 as Negative Evidence (`RegisterFacts.notFound`) (Chosen)
- **Description**: In `NlKvkEnricher`, treat HTTP `400 Bad Request` identically to HTTP `404 Not Found`, returning `RegisterFacts.notFound(source)`.
- **Pros**:
  - The enrichment run succeeds cleanly with status `SUCCESS` and records negative register extract evidence (`entry_found = false`).
  - Downstream evaluators (`RegisterEntryPresentCheck`) evaluate to `FAILED` with `Severity.BLOCKS`, properly blocking approval.
  - Sibling checks (`RegisterActiveCheck`, `RegisterNameMatchCheck`) evaluate to `NOT_APPLICABLE`.
  - Consistent domain semantics: an invalid number in the national registry space cannot exist in the register.
- **Cons**: Maps any HTTP 400 on the single-parameter `/basisprofielen/{kvkNummer}` path to "not found".

### Option 2: Inspect Error Code and Map Only `IPD0004` to Negative Evidence
- **Description**: Parse the `KvkError` response body on HTTP 400 and only return `RegisterFacts.notFound(source)` if code is `IPD0004`; throw `IllegalStateException` on any other 400 error.
- **Pros**: Strict discrimination between input invalidity (`IPD0004`) and unexpected client/header protocol errors.
- **Cons**: Additional JSON parsing and brittle coupling to KvK's internal error code catalogue on the client path; any other client bad request on the single-parameter endpoint also indicates that the identifier cannot produce a register profile.

### Option 3: Re-introduce 11-proef Intake Validation with Cutoff Heuristics
- **Description**: Attempt to validate post-2008 KvK numbers at intake based on range or prefix heuristics.
- **Pros**: Catches some invalid numbers before calling the paid API.
- **Cons**: High risk of false rejections for boundary numbers (e.g., 35–54 range); rejected per COMP-1075 and deferred to COMP-1228.

## Decision Outcome

**Chosen option**: **Option 1: Treat HTTP 400 as Negative Evidence (`RegisterFacts.notFound`)**.

### Rationale
- An HTTP 400 response from `/basisprofielen/{kvkNummer}` signifies that the KvK gateway rejected the number as invalid (such as failing the modulo-11 *elfproef*).
- An invalid number can never correspond to an active or historical entity in the Handelsregister. Treating it as `RegisterFacts.notFound(source)` accurately reflects that no register entry exists for the submitted number.
- Existing downstream evaluators (`RegisterEntryPresentCheck`) already handle negative register extract evidence seamlessly, failing the check and preventing onboarding.
- Syntax validation at intake remains relaxed (`\d{8}`), deferring any future pre-enrichment check digit refinements to COMP-1228.

### Consequences
- **Positive**:
  - Enrichment runs no longer fail with an unhandled exception when an applicant provides an invalid KvK number.
  - Negative register evidence is persisted, allowing reviewers to see that the company was not found / rejected by the register.
- **Negative**:
  - None identified.
- **Neutral**:
  - Other client errors (401, 403, 5xx) continue to throw exceptions and fail the enrichment run as expected.

## Implementation Plan

1. **Update `NlKvkEnricher`**:
   - Update `consultRegister` to catch `WebApplicationException` with status `400` in addition to `404` and return `List.of(RegisterFacts.notFound(source))`.
2. **Update Unit Tests**:
   - Update `NlKvkEnricherTest` to verify that HTTP 400 responses (with or without error bodies) return negative `RegisterFacts` rather than throwing exceptions.
3. **Update Documentation**:
   - Record decision in TDR-MARKETPLACE-0065 and update the decision index.

## Related Documents

- TDR-CORE-0113 (BDI Core) — KVK Register Enrichment: One-Call Acquisition with Pure-Check Judgement
- [TDR-MARKETPLACE-0056](TDR-MARKETPLACE-0056-per-scheme-identifier-verification-checks.md) — Per-Scheme Legal Entity Identifier Verification Checks

## Status History

| Date | Status | Notes |
|------|--------|-------|
| 2026-09-21 | Proposed | Initial proposal mapping KvK HTTP 400 to negative register evidence |
