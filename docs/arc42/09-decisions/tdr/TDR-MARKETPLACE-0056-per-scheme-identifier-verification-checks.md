---
owner: MARKETPLACE
lastUpdate: 2026-12-07
status: Proposed
---

# TDR-MARKETPLACE-0056: Per-Scheme Legal Entity Identifier Verification Checks

*Date: 2026-09-17*  
*Status: Proposed*  
*Deciders: Hartmut Benz, Arjan Lamers*

## Context and Problem Statement

Onboarding request verification previously evaluated legal entity identifiers using a monolithic aggregate check: `identifier.verified` (`IdentifierVerifiedCheck`). This check inspected all identifiers present on an `OnboardingRequest` and returned a single rolled-up verdict: `PENDING` if any identifier was `Pending`, `FAILED` if any was `Rejected`, and `SATISFIED` only when every identifier was `Verified`.

In the administrator review portal (`DecisionPanel.vue`), this monolithic check sat directly beneath the acceptance decision card **"Company registration is valid"** (`valid-registered-company`). Answering "Yes" on that row dispatched bulk verify calls to all pending identifiers simultaneously and permanently locked the row.

This architecture presented several critical problems:
1. **Lack of Transparency**: Administrators could not see the individual verification status of each identifier scheme (e.g., whether a KvK number, derived EUID, or VAT number was verified, pending, or rejected).
2. **Derived Identifier Approval Blockers**: Background register enrichment often discovers secondary or derived identifiers (e.g. EUID, VAT, LEI). When an auxiliary derived identifier remained unverified, it inadvertently blocked approval in jurisdictions like the Netherlands and Germany because `identifier.verified` required all identifiers to be verified.
3. **Coarse Severity Model**: Country evaluators could not differentiate severities across identifier types (e.g., in the Netherlands, confirming the primary KvK registration should block approval, while confirming auxiliary VAT or LEI should be purely advisory).
4. **Permanent Row Locking**: Coupling acceptance decision answers (which represent revisable administrator judgements under TDR-CORE-0018) to irreversible legal fact state transitions (`Pending -> Verified`) permanently locked the acceptance decision row upon answering.

## Considered Options

### Option 1: Static Per-Scheme Verification Checks (Chosen)
- **Description**: Define static, scheme-specific `@Singleton` checks implementing `OnboardingCheck` for known schemes: `identifier.kvk.verified` (`IdentifierKvkVerifiedCheck`), `identifier.kbo.verified` (`IdentifierKboVerifiedCheck`), `identifier.euid.verified` (`IdentifierEuidVerifiedCheck`), `identifier.vat.verified` (`IdentifierVatVerifiedCheck`), and `identifier.lei.verified` (`IdentifierLeiVerifiedCheck`). Each check evaluates identifiers matching its scheme (returning `NOT_APPLICABLE` when absent) and country evaluators compose only their relevant scheme checks with explicit severities.
- **Pros**:
  - Maintains static SPI stability and predictable `checkId`s.
  - Allows country evaluators (the association's NL, BE and DE onboarding evaluators) to assign explicit, distinct severities per scheme (e.g. `BLOCKS` for primary registration, `ADVISORY` for derived/auxiliary).
  - Compatible with standard build-time i18n translation keys (`onboarding.evaluation.identifier.<scheme>.verified`).
  - Seamlessly integrates with `EvaluationDelta.between()` without dynamic instance tracking.
- **Cons**: Requires adding a check class when a new legal entity identifier scheme is adopted by an intake country.

### Option 2: Dynamic Instance Checks
- **Description**: Dynamically synthesize a check at runtime for each identifier instance on the request (e.g. `identifier.<uuid>.verified`).
- **Pros**: Automatically scales to arbitrary identifier schemes without code additions.
- **Cons**: Dynamic check IDs break static SPI evaluator contracts, complicate i18n key resolution, and disrupt `EvaluationDelta` diffing.

### Option 3: Primary vs. Secondary/Derived Aggregate Split
- **Description**: Replace the monolithic check with two aggregate checks: `identifier.primary.verified` and `identifier.derived.verified`.
- **Pros**: Fewer check beans than per-scheme decomposition.
- **Cons**: Lacks granularity when multiple derived identifiers exist (e.g., admin still cannot see whether EUID or VAT is unverified).

## Decision Outcome

**Chosen option**: **Option 1: Static Per-Scheme Verification Checks**, combined with decoupling administrator acceptance answers from identifier mutations.

### Rationale
- **Targeted Country Severities**: Netherlands (the association's NL onboarding evaluator) requires `identifier.kvk.verified` at `acceptObs = BLOCKS` (waivable under NL override ceiling), while derived `identifier.euid.verified`, `identifier.lei.verified`, and `identifier.vat.verified` sit at `acceptObs = ADVISORY`. Germany (the association's DE onboarding evaluator) requires `identifier.euid.verified` at `acceptObs = BLOCKS` (non-overridable under DE default ceiling). Belgium (the association's BE onboarding evaluator) configures `identifier.kbo.verified`, `identifier.euid.verified`, and `identifier.vat.verified` at `acceptObs = ADVISORY`.
- **Decoupled Administrator Actions**: Legal identifier verification transitions (`Pending -> Verified/Rejected`) are executed independently per identifier via explicit action buttons in `RequestDetailsView.vue`. Answering "Yes" / "No" on "Company registration is valid" records the administrator's acceptance judgement via `POST /decisions/{id}/verify` or `reject` without triggering bulk identifier writes or locking the row, preserving revisability per TDR-CORE-0018.
- **Deprecation**: Monolithic `IdentifierVerifiedCheck` (`identifier.verified`) is marked `@Deprecated(forRemoval = true)`.

### Consequences
- **Positive**:
  - Full transparency in `DecisionPanel.vue` showing individual check outcome icons and labels for each scheme.
  - Derived identifiers no longer inadvertently block approval in NL and DE.
  - Acceptance decision rows remain revisable without permanent button locking.
- **Negative**:
  - Country evaluators must explicitly inject and compose scheme checks.
- **Neutral**:
  - Legacy `identifier.verified` remains supported as a deprecated fallback in frontend review detection.

## Implementation Plan

1. **Backend Checks**: Implement `IdentifierKvkVerifiedCheck`, `IdentifierKboVerifiedCheck`, `IdentifierEuidVerifiedCheck`, `IdentifierVatVerifiedCheck`, and `IdentifierLeiVerifiedCheck` in `org.bdinetwork.marketplace.asr.checks`.
2. **Evaluator Composition**: Update the association's NL, BE and DE onboarding evaluators to compose scheme checks with tailored severities under `valid-registered-company`.
3. **Frontend Review & UI**: Update `reviewDecision.ts`, decouple `DecisionPanel.vue` answer handling, add individual identifier actions in `RequestDetailsView.vue`, and add translations in `en-GB.json`, `nl-NL.json`, and `de-DE.json`.
4. **Architecture Documentation**: Document TDR-MARKETPLACE-0056 and update cross-references in ADR-00024, TDR-CORE-0016, and TDR-CORE-0018.

## Related Documents

- ADR-00024 — Onboarding evaluator SPI seam
- TDR-CORE-0016 — Per-country admin acceptance grouping
- TDR-CORE-0018 — Revisable acceptance decision answers
- TDR-CORE-0046 — Build-enforced internal document-link check

## Addendum: Evidence Declaration (COMP-1163)

> **Mechanism superseded by TDR-CORE-0070 (BDI Core).** The check no longer
> has an `evaluatedEvidence` method: `evaluate` returns the attestations it read, each with its support, and
> `DeclaredEvidence` became the shared `AttestationReads`. What is declared is unchanged: the live attestations of
> this scheme's own identifiers whose evidence is one of its verification types, with `Expired` rows still counted.
> The reasoning below still holds for that selection.

`IdentifierSchemeVerifiedCheck` implements TDR-CORE-0059's `evaluatedEvidence(OnboardingRequest)` seam once, in the base
class rather than per scheme: every subclass names its own scheme **and the evidence types that verify it**, and the
base reads exactly the live `Evidence` of those types recorded against that scheme's own identifiers. No subclass
overrides the method, and no subclass needed to: the schemes differ only in their type set, which is constructor
state rather than behaviour.

The type filter is what makes the check honest. Other evidence is recorded against the very same
`LegalEntityIdentifier` without bearing on its verification — an applicant's uploaded document
(`DocumentEvidenceService`) most concretely — so declaring the whole association would claim a basis the check never
read. The types per scheme are the ones the verification paths write: `RegisterExtract` for KvK and KBO, the EUID
derivation for EUID, `VatValidation` plus the BE VAT derivation for VAT, and the GLEIF registration status for LEI.
An eHerkenning step-up attestation is deliberately **not** in any set: it attests the acting subject's authority to
represent and is judged on the `authorized-to-sign` path, not on identifier verification. Under-declaring is the safe
direction here — the acceptance criterion forbids declaring evidence a check does not read, not the reverse.

The method returns an **empty list**, never `null`, including when the request carries no identifier under the scheme
at all. `OnboardingCheck` documents `null` as a static property of a check — "this check does not expect evidence at
all" — and `CheckResult#evidence` and `EvaluationResp` repeat that wording on the wire. Returning it per request would
make the same field mean "no expectation" on one request and "expected, none found" on the next, which is exactly the
distinction TDR-CORE-0059's tri-state exists to carry. `evaluate` already reports the no-identifier case as
`NOT_APPLICABLE`, so nothing is lost, and the sibling `TermsSignedCheck` already answers its structurally identical
case (no signature attribute) with an empty list.

Liveness is now stated once, in `DeclaredEvidence`, which both `IdentifierSchemeVerifiedCheck` and `TermsSignedCheck`
read through: not soft-deleted and not superseded.

It deliberately does **not** match `OnboardingDecisionAttribute#liveJudgementEvidence`, which also excludes
`Evidence.Status.Expired`. The two answer different questions. A judgement reader asks whether a verdict is *currently
in force*, so an expired one must not count. `evaluatedEvidence` names the evidence an outcome *rested on*, and an
admin expiring that row afterwards does not unmake the reading — dropping it would silently empty a criterion's
evidence block while the outcome it explains stays put.

This was first written the other way, excluding `Expired` in both checks to make all three definitions agree, on the
stated grounds that nothing can set `Expired` on identifier or signature evidence today. That reasoning was wrong:
`POST {requestId}/evidence/{evidenceId}/expire` (`OnboardingRequestResource`, `ASSOCIATION_ADMIN`) transitions any
evidence row on a request, and `EvidenceLifecycle` maps `Approved + expire -> Expired`, so an admin can reach it on a
terms signature in two steps. The clause was dropped rather than kept-and-tested, so `TermsSignedCheck` keeps the
filtering behaviour COMP-1146 shipped — the shared reader additionally sorts a null `createdAt` last, where the inline
comparator it replaced would have thrown — and this ticket changes no neighbouring decision.

The deprecated aggregate `IdentifierVerifiedCheck` is left as-is — it inherits `OnboardingCheck`'s no-evidence
default rather than gaining the same declaration, because it is scheduled for removal (`@Deprecated(forRemoval =
true)`) and implementing a seam on code already leaving is waste the removal will delete anyway.

`Evidence` owns a single `legalEntityIdentifier` FK, so a persisted, reloaded `Evidence` row is reachable from at
most one identifier — never from two checks' identifiers at once. `IdentifierSchemeVerifiedCheckTest`'s
"one evidence row reachable from two checks" case therefore exercises the `evaluatedEvidence` mechanism's contract
(no evaluator-level deduplication or ownership check; each check reads whatever its own identifiers' in-memory
evidence lists hold), not a state a persisted request can actually reach. The AC's real, persistence-reachable
fan-out — one **check's** evidence appearing under two decision groups — is the one `EvaluationResp` projects and
`EvaluationRespTest#from_checkSharedByTwoDecisions_carriesItsEvidenceUnderEach` (COMP-1146) already pins — that
acceptance criterion is therefore answered by COMP-1146's work, not by this one. The in-memory case
`IdentifierSchemeVerifiedCheckTest` keeps uses KvK and KBO, the two schemes that genuinely share `RegisterExtract` as
a verification type, so the shared row survives each check's own type filter.

Each scheme names its own verification types, and where two enrichers write the same evidence for one scheme the
check names both constants. `NlEuidEnricher` and `BeEuidEnricher` each declare their own `EVIDENCE_TYPE`, holding the
same literal `"EuidDerivation"` but linked by nothing; naming only the NL one would have let a BE-side rename stop BE
EUID evidence being declared with no test going red. `IdentifierEuidVerifiedCheck` therefore passes both through
`Set.copyOf(List.of(...))`, which folds the duplicate the two constants currently are — `Set.of` rejects duplicates
and would fail at bean construction today. This is handled rather than asserted: an equality test would only report a
divergence, while naming both keeps the check correct across one.

## Status History

| Date | Status | Notes |
|------|--------|-------|
| 2026-09-17 | Proposed | Initial specification decomposing monolithic identifier.verified into per-scheme checks |
| 2026-09-18 | Proposed | COMP-1163: evidence declaration implemented once on the base class; the deprecated aggregate left undeclared |
| 2026-09-18 | Proposed | COMP-1163 review: clarified that `IdentifierSchemeVerifiedCheckTest`'s two-checks-share-evidence case pins the mechanism's contract, not a persisted state, since `Evidence` is single-owner |
| 2026-09-18 | Proposed | COMP-1163 rework: declaration narrowed to each scheme's verification evidence types; empty list replaces `null`; liveness stated once in `DeclaredEvidence` |
| 2026-09-18 | Proposed | COMP-1163 self-review: `Expired` excluded from declared evidence and then dropped again — a declared reading is not a standing verdict, and the "unreachable today" justification was false |
| 2026-09-19 | Proposed | COMP-1163 review round 2: EUID check declares both enrichers' derivation constants; doc comments brought back inside the doc-voice budgets |
| 2026-09-21 | Proposed | COMP-1222: identifier.kvk.verified removed from Dutch evaluator; superseded by valid-registered-company admin judgement |
| 2026-10-16 | Proposed | COMP-1671 (the reference association removed its admin review checks and the RSIN): the `identifier.vat.verified` check (`IdentifierVatVerifiedCheck`) named above is removed; `identifier.vat-valid` carries VAT in the association's review |
| 2026-11-23 | Proposed | COMP-2397: identifier.kbo.verified removed from the Belgian evaluator; superseded by the valid-registered-company admin judgement |
