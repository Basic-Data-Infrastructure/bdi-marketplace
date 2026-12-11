---
owner: MARKETPLACE
lastUpdate: 2026-12-07
status: Proposed
---

# TDR-MARKETPLACE-0009: Belgian register acquisition uses the official CBE Public Search SOAP web service

*Date: 2026-07-12*  
*Status: Proposed*  
*Deciders: Project team (COMP-194)*

> **Amendment 2 (COMP-334, 2026-08-03) reverses the Decision Outcome below.** The Belgian channel is now
> `kbodata.app` alone; the SOAP channel and its `cbe.provider` selector are removed from the codebase. Read the
> Decision Outcome and Amendment 1 as the history that led there, and [Amendment 2](#amendment-2-comp-334-the-soap-channel-is-withdrawn-kbodataapp-becomes-the-only-channel)
> for what the code does today.

## Context and Problem Statement

The EXTERNAL-tier onboarding enricher for Belgium (COMP-194) is the direct counterpart of the NL KVK enricher
(COMP-190, TDR-CORE-0113 (BDI Core)): on start-review / Enrich-now it
must acquire the official enterprise register facts (denominations, address, active status) for one Belgian enterprise
and land them as `Automatic`-source Evidence for the pure `register.*` checks to judge offline.

The unresolved decision was **which channel** to acquire those facts through. The Belgian register (Kruispuntbank van
Ondernemingen / Banque-Carrefour des Entreprises, CBE) exposes several:

- the official **FOD Economie CBE Public Search Web Service** — SOAP, WS-Security UsernameToken, paid;
- the **CBE Open Data** bulk files — full monthly CSV dumps, no per-enterprise lookup;
- third-party wrappers (e.g. `kbodata.app`, used by an earlier Poort8 experiment).

The channel has to satisfy TDR-CORE-0113's acquisition contract: exactly **one** call per Enrichment Run, keyed on the
`urn:iso6523:0208` KBO identifier, with a clean success/fault distinction so a non-answer becomes this enricher's FAILED
outcome (recoverable via Enrich-now) rather than silent data loss.

## Considered Options

### Option 1: Official FOD Economie CBE Public Search Web Service (SOAP)
- **Description**: The government's own per-enterprise `ReadEnterprise` SOAP operation. WS-Security UsernameToken with a
  `PasswordDigest`, production + acceptance endpoints, paid per prepaid package (~EUR 50 / 2000 requests).
- **Pros**: Authoritative source; exact one-call-per-enterprise semantics; official, contractually supported; multilingual
  (NL/FR/DE) and typed denominations returned in one reply — exactly what `register.name-match` needs.
- **Cons**: SOAP with a hand-rolled WS-Security digest (no JAX-WS stack in the service); paid; no public sandbox
  company, so the offline contract is a pinned wire sample.

### Option 2: CBE Open Data bulk files
- **Description**: Download and index the monthly full-register CSV dumps, look enterprises up locally.
- **Pros**: No per-call cost; no network at enrichment time.
- **Cons**: Enormous ingest/index/storage burden; staleness up to a month; wildly out of proportion to a per-request
  onboarding lookup. Wrong tool for a point query.

### Option 3: A third-party wrapper (kbodata.app)
- **Description**: Reuse the REST wrapper an earlier Poort8 experiment called.
- **Pros**: Simple REST/JSON.
- **Cons**: Not authoritative, not contractually supported for production onboarding, opaque freshness and availability,
  an external dependency on a private party for a legal-admission decision. Unacceptable trust chain.

## Decision Outcome

**Chosen option**: Option 1 — the official FOD Economie CBE Public Search SOAP web service.

### Rationale
Onboarding admission is a legal decision, so the register facts must come from the authoritative register on an official,
supported channel; that rules out the wrapper. The lookup is a point query per request, which rules out the bulk files.
The SOAP channel is the only one that both is authoritative and answers a single enterprise in one call — matching
TDR-CORE-0113's one-call acquisition contract exactly.

Rather than pull in a JAX-WS stack for a single operation, the channel is a **hand-rolled adapter** (`CbeSoapClient`):
a pure `static` envelope builder (WS-Security UsernameToken, `Base64(SHA-1(nonce + created + password))` digest, dotted
number stripped to the bare `[0-9]{10}` form the register requires) and a pure `static` JDK-DOM reply parser, wrapped by
one JDK `HttpClient` POST. The two pure halves are unit-tested offline against a pinned `ReadEnterpriseReply` sample; the
transport runs only under a skip-gated live smoke test.

### Consequences
- **Positive**: Authoritative facts; the same offline `register.*` checks (TDR-CORE-0113) serve BE unchanged; no heavyweight
  SOAP framework; every default-verify test stubs `CbePublicSearchClient` so CI needs no network or credentials.
- **Negative**: A hand-rolled WS-Security digest and DOM parser are bespoke code to maintain; paid per call, so the
  one-call invariant is the spend control; no public sandbox, so the offline contract is a hand-derived wire sample that
  a human must re-check against the live acceptance endpoint (the skip-gated `CbeLiveSmokeIT`).
- **Neutral**: The enricher derives no additional identifier (unlike KVK's RSIN) — the CBE reply carries none the
  register-generic checks need, so the register facts are the whole contribution.

## Implementation Plan

1. **Phase 1**: `CbeSoapClient` (envelope + parser + POST) behind the `CbePublicSearchClient` one-operation seam;
   `BeKboEnricher` (EXTERNAL, `supports("BE")`) maps the snapshot to `RegisterFacts` — first `001` denomination as the
   official name, every other denomination as an alternative name. Gated on `cbe.public-search.password` (mirrors
   `kvk.api.key`) so an unconfigured deployment resolves nothing-to-run.
2. **Phase 2**: Compose `register.name-match` + `register.active` into the BE admission requirements at ADVISORY (nothing auto-rejects);
   the register facts ride the existing `VerifiedIdentifierGatekeeper` write path as `Automatic` Evidence, append-only.
3. **Phase 3**: A human with acceptance credentials runs `CbeLiveSmokeIT` to confirm the wire contract, and the exact
   endpoint path is verified against the cookbook per deployment.

## Amendment 1 (COMP-206): a second, operator-selected channel — kbodata.app

*Date: 2026-07-14*
*Deciders: Project team (COMP-206)*

### Context

COMP-19 asked for a second CBE Public Search channel: the commercial `kbodata.app` REST wrapper (Option 3 above),
selectable per deployment via one config property, default `soap`. This amendment must confront this TDR's own prior
rejection of that option head-on, not just append a new option next to it.

### Reconciling the Option 3 rejection

The original rejection said the wrapper carries "an unacceptable trust chain" for a legal-admission decision — not
authoritative, not contractually supported, opaque freshness/availability. **That rejection stands, and is not
overturned by this amendment.** It was written for one specific role: *the automatic, unattended, always-on channel a
production onboarding decision defaults to.* In that role, an unaudited commercial reseller of CBE open data is still
the wrong trust anchor, for exactly the reasons already given — no deployment should end up admitting an applicant on
the strength of `kbodata.app` data *by accident*, and nothing in this amendment changes that.

What changes is the **scope of the claim being rejected**. This amendment does not ask the wrapper to serve as the
default, unattended channel — it asks for it as a **secondary channel an operator deliberately opts into**, with the
consequence made visible in the config surface itself (`cbe.provider=kbodata` is an explicit, named, single-property
choice — not a fallback, not automatic failover, not silently substituted when SOAP is unreachable). Under that
narrower framing the trust-chain objection is addressed rather than dismissed:

- **Authoritative-source requirement**: unchanged and still owned by `soap`. `cbe.provider` **defaults to `soap`** and
  every existing SOAP-configured deployment stays byte-for-byte unchanged (COMP-206 acceptance criterion) — choosing
  `kbodata` is something an operator must actively do, not something that happens to them. The FOD Economie SOAP
  channel remains "the" answer to *"which channel does a legal-admission decision run on by default"* — this
  amendment does not touch that answer.
- **Reseller trade-offs, named rather than waved away**: `kbodata.app` resells CBE open data with better ergonomics
  (REST/JSON, a sandbox, per-field sub-resources) at the cost of freshness/availability/licence/SLA being the
  reseller's, not FOD Economie's (the project's kbodata.app wrapper research). An operator who has a
  procurement reason to prefer it (cost — no per-2000-request prepaid package; a wrapper sandbox to test against
  before committing to CBE's paid production package; an existing commercial relationship) can now make that trade-off
  **explicitly, for their own deployment**, with the choice visible in one config property rather than buried in code.
  This TDR does not endorse that trade-off as the *recommended* choice for a legal-admission pipeline — it records
  that the choice now exists, cleanly, for an operator who wants it.
- **Conditions under which the rejection no longer applies**: only when (a) the operator has deliberately set
  `cbe.provider=kbodata` (never the unset default), and (b) the operator accepts that the register facts an
  Enrichment Run records then carry the reseller's freshness/availability/licence, not FOD Economie's. Outside those
  two conditions — i.e. for every deployment that has not opted in — the original "unacceptable trust chain" verdict
  is exactly as true today as it was in the initial proposal.

### Decision

Add `KbodataCbeClient` as a second implementation of the `CbePublicSearchClient` seam (REST v2 JSON, Bearer auth,
`api.kbodata.app`/`api.kbodata.io` sandbox), selected by **one ad hoc config property**, `cbe.provider` (`soap` |
`kbodata`, default `soap`). This is deliberately **not** a reusable provider-selection framework (COMP-19 discussion
2026-07-13, `CbeProviderSelector`'s javadoc) — it exists solely for this one enricher's two CBE channels; a future
register with a similar need designs its own selector.

An explicitly-chosen provider without its credential (or an unrecognised value) fails fast at startup with a clear
message; an unset property stays lenient, so a deployment with neither channel configured still degrades to
nothing-to-run exactly as before this amendment.

### Register-fact parity and the one degraded case checked for

The project's kbodata.app wrapper research checked the wrapper's v2 schema against the SOAP reply field by
field:

- **Denomination type codes are *not* exposed 1:1** — the wrapper uses semantic strings (`social`/`abbreviation`/
  `commercial`) rather than CBE's numeric codes (`001`/`002`/`003`/`004`). `KbodataCbeClient` translates them onto the
  matching CBE code so downstream `"001"`-official-name matching is channel-agnostic; an unrecognised type is
  WARN-logged and passed through raw rather than dropped.
- **Registration end date (`dateEnd`) *is* exposed 1:1** with the SOAP reply's `Period/End`, per the live wrapper docs
  checked 2026-07-14 — no architectural degradation of this register fact was needed. Because that finding rests on a
  moderate-confidence source (a summarised doc fetch, not a verbatim schema or a live sandbox call), `KbodataCbeClient`
  still carries a **defensive absent-fact convention**: a present-but-unparseable `dateEnd` is WARN-logged and mapped to
  `null` rather than thrown, so if live reality ever contradicts the docs, the failure is a visible log line and one
  missing register fact — never a crashed Enrichment Run, never a silently wrong date. The skip-gated
  `KbodataLiveSmokeIT` is the actual verification net against the real sandbox.

### Consequences

- **Positive**: an operator with a procurement/cost/sandbox reason can now select the wrapper channel explicitly,
  without forking the enricher or the seam; the default deployment behaviour (SOAP, or nothing-to-run) is provably
  unchanged (existing registration tests pass unmodified); the two channels produce the same `EnterpriseSnapshot`
  shape, so every downstream `register.*` check and the Evidence write path are channel-agnostic.
- **Negative**: a second bespoke JSON-mapping adapter to maintain; the wrapper's schema-parity findings rest on a
  moderate-confidence doc read rather than a verified sandbox response, so the true wire contract is only closed by a
  human running `KbodataLiveSmokeIT`; an operator who chooses `kbodata` inherits the reseller's freshness/licence/SLA,
  which this TDR explicitly does not vouch for.
- **Neutral**: the original SOAP-as-default decision and its rationale (Decision Outcome, above) are unchanged — this
  amendment adds an opt-in escape hatch, it does not revisit the default.

## Amendment 2 (COMP-334): the SOAP channel is withdrawn, kbodata.app becomes the only channel

*Date: 2026-08-03*
*Deciders: Project team (COMP-309 decision, COMP-334 implementation)*

### Context

Amendment 1 left the deployment with a choice it could not actually exercise. Both channels were built behind one
seam, but **the reference association never obtained FOD Economie credentials**: registering for the official service requires a
registration and a prepaid per-request package that nobody had applied for. The kbodata.app token, by contrast, was
in hand for both production and sandbox. So the `soap` default resolved, in every real deployment, to *no credential
at all* — which the registration gate correctly read as nothing-to-run. BE register enrichment was dark.

COMP-309 weighed the two options once more with that asymmetry made explicit — authoritative-but-inaccessible versus
non-authoritative-but-available — and chose **kbodata.app for the association's Belgian onboarding**. The choice was recorded as
policy, not technique: the amendment-1 seam meant switching cost one config flag.

### Decision

`kbodata.app` is the Belgian register channel. `CbeSoapClient` and `CbeProviderSelector` are deleted, along with the
`cbe.provider` property, the `cbe.public-search.*` properties, and the derived `cbe.credential.*` /
`cbe.enrichment.credential` expressions. `KbodataCbeClient` becomes the sole implementation of the
`CbePublicSearchClient` seam and resolves as that type directly, so no producer sits between them. `BeKboEnricher`'s
registration gate reads `cbe.kbodata.token`, mirroring `kvk.api.key`.

The `CbePublicSearchClient` seam **stays**, on one implementation. It is what every `@QuarkusTest` stubs
(`StubCbePublicSearchClient`), which is what keeps CI free of network and credentials — and it is where a future
authoritative channel would land if credentials are ever obtained.

### What this costs, stated plainly

The original Option 3 rejection — "not authoritative, not contractually supported for production onboarding, opaque
freshness and availability, an external dependency on a private party for a legal-admission decision" — is **not
refuted by this amendment**. It is *accepted as a consequence*. Amendment 1 narrowed that rejection to "does not
apply to a deliberate, explicit opt-in"; Amendment 2 makes the opt-in the only option, so the deployment now runs
in exactly the posture Amendment 1 described as an operator's own trade-off. The association's Belgian register facts carry
kbodata.app's freshness, licence and SLA, not FOD Economie's.

That is a real reduction in the trust chain behind a BE admission decision, and it is worth naming what would undo
it: obtaining FOD Economie credentials. Re-adding an authoritative channel is a new adapter behind the unchanged
seam plus a selection mechanism — the work Amendment 1 already did once and this amendment deletes. It is recoverable
from git history, not from nothing.

### Consequences

- **Positive**: BE register enrichment works in a real deployment for the first time, with a credential the association actually
  holds. One channel instead of two removes the hand-rolled WS-Security digest, the DOM reply parser, the ad hoc
  provider selector, and their tests and config indirection.
- **Negative**: the register facts behind a Belgian admission decision are a commercial reseller's, with the trust
  consequences the original Option 3 rejection listed. No authoritative fallback exists in code.
- **Neutral**: the `EnterpriseSnapshot` shape, `RegisterFacts`, the `register.*` checks and the Evidence write path
  are untouched — they were already channel-agnostic, which is why this change is a deletion rather than a rewrite.
  The skip-gated `KbodataLiveSmokeIT` remains the only wire-contract verification.

## Related Documents

- TDR-CORE-0113 (BDI Core) — the register-generic checks and one-call
  acquisition contract this reuses.
- ADR-00026 (BDI Core) — the OnboardingEnricher seam.
- BDI Core's `onboarding-enrichment-seam.md` — the as-built enrichment-seam living doc.
- The project's KBO API research (WSDL and cookbooks) — the channel research assets.
- The project's kbodata.app wrapper research — the kbodata.app v2 schema-parity check (Amendment 1).

## Status History

| Date | Status | Notes |
|------|--------|-------|
| 2026-07-12 | Proposed | Initial proposal (COMP-194) |
| 2026-07-14 | Proposed | Amendment 1 (COMP-206): kbodata.app added as a second, operator-selected channel via `cbe.provider`; the Option 3 rejection is confirmed to still hold for the unattended default and is narrowed to not apply to a deliberate, explicit opt-in |
| 2026-08-03 | Proposed | Amendment 2 (COMP-309 decision, COMP-334 implementation): the Decision Outcome is reversed. The reference association never obtained FOD Economie credentials, so the `soap` default resolved to nothing-to-run in every real deployment; kbodata.app becomes the only channel and `CbeSoapClient` + `CbeProviderSelector` + `cbe.provider` are deleted. The Option 3 trust-chain objection is accepted as a consequence rather than refuted |

*Status flow: `Proposed → Accepted → Reviewed → Approved` (or `Rejected`). A superseded TDR keeps its file; only its
status changes to `Superseded by TDR-NNNN`.*

---

*TDR format based on Michael Nygard's ADR template, scoped to builder-level technical decisions.*
