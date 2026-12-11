---
owner: MARKETPLACE
lastUpdate: 2026-12-07
status: Proposed
---

# TDR-MARKETPLACE-0007: Document entities stay hidden; the seam returns read models

*Date: 2026-07-08*  
*Status: Proposed*  
*Deciders: Hartmut Benz*

## Context and Problem Statement

The document module's seam-pattern migration (ADR-00022, COMP-140 branch) left one open question: where does the
`Document` JPA entity live once the `model`/`repository` parking packages dissolve? The seam at that point still
**returned the entity** — `store`/`correct` returned `Document`, `RetrievedDocument` wrapped it — so hiding the entity
in `internal.persistence` and keeping the seam signatures were mutually exclusive. Two options per ADR-00022
Amendment 1:

1. **Publish** `Document` in `document/entity/` and keep returning it. Legal, but publishes the whole mutable entity
   surface (public fields, no write protection), and Amendment 1 makes publication the *exception*, justified only by
   a cross-module association need.
2. **Hide** it in `internal.persistence` and change the seam to return read models.

Evidence on the ground: **no module holds or needs a `@ManyToOne` to `Document`.** The only cross-module link is
`DocumentEvidence.documentId` — a provenance-only bare UUID that already carries a real FK
(`fk_document_evidence_document`, changelog 022), the exact form Amendment 1 blesses for navigation-free links. The
two marketplace consumers needed only `documentId` + `fileName` from store results and metadata lookups; one of them
(`DocumentEvidenceService`) injected `DocumentRepository` without using it at all (dead injection), and the other
(`DocumentEvidenceDetailsProvider`) used it for a single `findById` to label a document id.

## Decision

**Hide it (option 2).** Chosen by the user 2026-07-08.

- `Document`, `DocumentBlob`, `DocumentRepository`, `DocumentBlobRepository` move to
  `document/internal/persistence` — no `entity/` zone for the document module.
- `DocumentType` and `ExpiryPolicy` move to the **module root** as seam enums (ADR-00022: non-record seam value types
  live at the root).
- The seam returns a new read model, `document/dto/DocumentResp` (Resp-named per the ArchUnit dto naming rule), mapped
  via `DocumentResp.from(entity)`; `RetrievedDocument` wraps `DocumentResp` instead of the entity.
- The seam gains `find(UUID): Optional<DocumentResp>` — a metadata-only lookup for in-process composition (evidence
  details labelling), deliberately **without** a `CallerContext`: the composing module already holds a reference it is
  entitled to resolve, and the byte-reading path keeps `read`'s ownership check. `DocumentEvidenceDetailsProvider` now
  uses this instead of `DocumentRepository`; the dead repository injection in `DocumentEvidenceService` is gone.

## Consequences

- **Positive**: callers cannot mutate document metadata or reach a data-access path — write-once discipline is
  structural, not review-enforced; the document module contributes no published-entity surface to the data graph; the
  parking dissolution for the document family is complete.
- **Negative**: entity↔record mapping ceremony at the seam; a future consumer needing more metadata fields must widen
  `DocumentResp` (cheap, additive).
- **Neutral**: the bare-UUID `DocumentEvidence.documentId` link stays, FK-backed (Amendment 1 rule 3 satisfied). If a
  genuine `@ManyToOne` need ever appears, publication via `document/entity/` remains available — that is a new
  decision, superseding this one.

## Related Documents

- ADR-00022: Module seam pattern (BDI Core) — Amendment 1
  (published-entity zone) is what makes "hide" the default and "publish" the justified exception
- ADR-00021: Document store (BDI Core) — the
  store's write-once/expiry rules the read model now shields
- TDR-CORE-0006 (BDI Core) — the evidence-side precedent for
  seam-published read models (`EvidenceResp`)
