---
status: Draft
lastUpdate: 2026-12-08
derived-from:
  - bdi-marketplace/bdi-marketplace-checks/src/main/java/org/bdinetwork/marketplace/asr/checks/
  - bdi-marketplace/bdi-marketplace-checks/src/main/java/org/bdinetwork/marketplace/asr/onboarding/
  - bdi-marketplace/bdi-marketplace-vies/src/main/java/org/bdinetwork/marketplace/asr/vies/
  - bdi-marketplace/bdi-marketplace-eherkenning/src/main/java/org/bdinetwork/marketplace/asr/eherkenning/EHerkenningEvidenceTypes.java
  - bdi-marketplace/bdi-marketplace-document/src/main/java/org/bdinetwork/marketplace/asr/document/DocumentEvidenceTypes.java
  - bdi-core/bdi-core-runtime/src/main/java/org/bdinetwork/asr/onboarding/OnboardingCheck.java
  - bdi-core/bdi-core-runtime/src/main/java/org/bdinetwork/asr/onboarding/EnrichmentStep.java
  - asr-service/src/main/resources/application.properties
  - bdi-marketplace/bdi-marketplace-checks/src/test/java/org/bdinetwork/asr/docs/MarketplaceCatalogueCoverageTest.java
  - bdi-core/docs/arc42/09-decisions/00024-onboarding-evaluator-seam.md
  - bdi-marketplace/docs/arc42/09-decisions/tdr/TDR-MARKETPLACE-0056-per-scheme-identifier-verification-checks.md
---

# Marketplace Catalogue (as-built)

The menu of onboarding **checks** and **enrichment steps** that the ASR marketplace module
(`org.bdinetwork.marketplace.asr`) offers to any association. An association composes its own country evaluator from
the checks and its own enrichers from the steps listed here; the reference association's composition is shown for reference in the
last columns. Core holds only the SPIs (Core's `OnboardingCheck`,
`EnrichmentStep`); everything in
this catalogue is an implementation of them.

## How to keep this document alive

[`MarketplaceCatalogueCoverageTest`](../../../bdi-marketplace-checks/src/test/java/org/bdinetwork/asr/docs/MarketplaceCatalogueCoverageTest.java) reads the marketplace source tree and fails when a concrete check or enrichment step
is not named in this file (its class name) or, for a check, its `checkId()`. Add the row in the same change that adds the
class. Severities below are read from the reference association's NL, BE and DE
onboarding evaluators (in the association application); they are the association's choice, not the check's (a check is
severity-blind, see ADR-00024 (BDI Core)).

## 1. Checks

Columns: **Reads** is what the check inspects; **Admin restate** is `restatableByAdmin()`. Severity cells are
`submit / accept` (`B` blocks, `BT` blocks technical, `A` advisory); `-` means the reference association does not compose the check in that
country. Germany is abbreviated DE.

### 1.1 Identifier and address

| checkId | Class | Reads | Admin restate | NL | BE | DE |
|---|---|---|---|---|---|---|
| `identifier.present` | `IdentifierPresentCheck` | the request has a business registration number | no | B / BT | B / BT | B / BT |
| `identifier.available` | `IdentifierAvailableCheck` | no participant other than the request's own holds the identifier, Active or Suspended | no | A / BT | A / BT | A / BT |
| `identifier.alias-scheme` | `AliasSchemeIdentifierCheck` | exactly one identifier of the intake country's configured primary scheme (blocks submit; hidden from the admin panel unless the approve-blocked banner names it, since the reference association removed its admin review checks) | no | B / BT | B / BT | B / BT |
| `address.line1-present` | `AddressLine1PresentCheck` | registered office street, house number, postal code and city all non-blank | no | B / B | - | - |
| `identifier.vat-valid` | `IdentifierVatValidCheck` | VAT scheme attested `ACTIVE` (VIES verdict) | yes | A / A | A / A | - |

### 1.2 Per-scheme verification

These derive from `IdentifierSchemeVerifiedCheck`: each names one scheme and reads the attestations the country's
evidence-type catalogue declares for it ([TDR-MARKETPLACE-0056](../09-decisions/tdr/TDR-MARKETPLACE-0056-per-scheme-identifier-verification-checks.md)).
All are admin-restatable.

| checkId | Class | Scheme | Evidence types read | NL | BE | DE |
|---|---|---|---|---|---|---|
| `identifier.euid.verified` | `IdentifierEuidVerifiedCheck` | `urn:bdi:legal-id:euid` | derivation evidence | A / A | A / A | A / B |
| `identifier.lei.verified` | `IdentifierLeiVerifiedCheck` | `urn:iso6523:0199` | GLEIF `LeiCheck` | A / A | A / A | - |
| `identifier.kbo.verified` | `IdentifierKboVerifiedCheck` | `urn:iso6523:0208` | register extract | - | - | - |
| `identifier.kvk.verified` | `IdentifierKvkVerifiedCheck` | `urn:iso6523:0106` | register extract | - | - | - |

`IdentifierVerifiedCheck` (`identifier.verified`) is the deprecated pre-TDR-MARKETPLACE-0056 single check, composed nowhere.

### 1.3 Business register

| checkId | Class | Reads | Admin restate | NL | BE | DE |
|---|---|---|---|---|---|---|
| `register.entry-present` | `RegisterEntryPresentCheck` | register scheme attested `PRESENT` | yes | A / B | A / B | - |
| `register.name-match` | `RegisterNameMatchCheck` | applicant name against the register denominations (`PRESENT`) and the VIES trader name | yes | A / A | A / A | - |
| `register.active` | `RegisterActiveCheck` | register scheme attested `ACTIVE` | yes | A / A | A / A | - |
| `register.no-blocked-writes` | `RegisterNoBlockedWritesCheck` | no enrichment write was blocked: a collision with a protected identifier, a foreign country, or a name mismatch | no | A / A | A / A | - |
| `register.manual-judgement` | `RegisterManualJudgementCheck` | nothing computed; the admin's recorded judgement | yes | - | - | - |

`register.manual-judgement` is composed by the marketplace
[`DefaultOnboardingEvaluator`](../../../bdi-marketplace-checks/src/main/java/org/bdinetwork/marketplace/asr/onboarding/DefaultOnboardingEvaluator.java)
(advisory / blocks) for countries with no evaluator of their own, beside `identifier.present` (B / BT),
`identifier.available` (A / BT) and `identifier.alias-scheme` (A / BT).

### 1.4 Terms and conditions

| checkId | Class | Reads | Admin restate | NL | BE | DE |
|---|---|---|---|---|---|---|
| `terms.signed` | `TermsSignedCheck` | the terms were signed | yes | B / B | B / B | B / B |
| `terms.signature-accepted` | `TermsSignatureAcceptedCheck` | the signature attestation was accepted | yes | A / B | A / B | A / B |
| `terms.signatory-authorized.eherkenning` | `TermsSignatoryAuthorizedEherkenningCheck` | the eHerkenning step-up `represents` flag; not applicable without one | no | A / A | - | - |
| `terms.signatory-authorized.mandate` | `TermsSignatoryAuthorizedMandateCheck` | admin judgement on an uploaded mandate; not applicable without one | yes | A / A | - | - |
| `terms.signatory-authorized` | NL: `TermsSignatoryAuthorizedCompositionCheck`; BE/DE: `TermsSignatoryAuthorizedCheck` | NL: one of the two paths above is satisfied, an admin judgement on it wins; BE/DE: the admin judgement alone | yes | A / B | A / A | A / A |
| `verification.on-file` | `VerificationOnFileCheck` | the newest live eHerkenning evidence is `Approved`, or a live, unflagged Mandate document is on file | no | B / A | - | - |

The two path checks and the composition are NL only. BE and DE run the judgement-only check under the same id, advisory
on both axes: with no judgement it reports `AWAITING_JUDGEMENT`.

## 2. Enrichment steps

Steps are composed into a country's Submission or Review enricher. Credential- or flag-gated steps resolve (their
beans are excluded from lookup otherwise) only while their activation key is set; without it the run reports nothing-to-run for that step.

| Class | Trigger | Produces (fact kind) | Activation | Countries |
|---|---|---|---|---|
| `NlEuidEnricher` | Submission | derived identifier, EUID `NLNHR.<kvk>` from the KvK number (offline) | always | NL |
| `BeEuidEnricher` | Submission | derived identifier, EUID `BEKBOBCE.<4.3.3>` from a 10-digit KBO/BCE number starting 0 or 1 (offline) | always | BE |
| `BeVatEnricher` | Submission | derived identifier, VAT number from the KBO/BCE number (offline, mod-97 checked) | always | BE |
| `NlKvkEnricher` | Review | register facts (name, address, end date); no derived identifier (the reference association removed the RSIN) | `kvk.api.key` non-empty | NL |
| `BeKboEnricher` | Review | register facts (denomination, alternative names, address, legal form, start and cessation date) | `cbe.kbodata.token` non-empty | BE |
| `GleifEnricher` | Review | derived identifier, LEI with its registration status | `gleif.enabled=true` (the default in every profile but `%test`) | NL, BE |
| `ViesEnricher` | Review | VAT validity verdict, written as `VatValidation` evidence | always (keyless) | NL, BE |

The trigger points that start each family are described in
BDI Core's `onboarding-enrichment-seam.md` (Onboarding Enrichment Seam) section 4.

## Related documents

- Onboarding Enrichment Seam (as-built), BDI Core's `onboarding-enrichment-seam.md` - the step contracts and the run flow
- SPI & Seam Architecture (as-built), BDI Core's `bdi-spi-seam-architecture.md` - the evaluator seam the checks compose into
- ADR-00024 (BDI Core) - per-country Onboarding Evaluator seam
