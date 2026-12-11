/// The document-evidence module: the marketplace-layer plugin that accepts an uploaded document as evidence. A leaf
/// adapter that implements the core `spi` evidence-details interface and drives the document, evidence and onboarding
/// seams. The HTTP upload boundary lives under `rest/`, everything else under `internal/`; non-null by default
/// (JSpecify `@NullMarked`).
@NullMarked
package org.bdinetwork.marketplace.asr.document;

import org.jspecify.annotations.NullMarked;
