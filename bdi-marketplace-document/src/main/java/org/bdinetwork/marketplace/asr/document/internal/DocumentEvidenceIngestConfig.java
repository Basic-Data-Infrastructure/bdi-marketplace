package org.bdinetwork.marketplace.asr.document.internal;

import java.util.Map;

import io.smallrye.config.ConfigMapping;

/// Upload caps enforced by [DocumentEvidenceService] before storing evidence documents, configurable
/// under `document.ingest`.
@ConfigMapping(prefix = "document.ingest")
public interface DocumentEvidenceIngestConfig {

    /// Returns the maximum stored size in bytes per MIME type. A content type absent from the map has no cap.
    Map<String, Long> maxSizeBytesByType();
}
