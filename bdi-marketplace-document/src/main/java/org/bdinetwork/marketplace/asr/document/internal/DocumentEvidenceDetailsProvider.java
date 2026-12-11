package org.bdinetwork.marketplace.asr.document.internal;

import java.util.HashMap;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.bdinetwork.asr.attribute.DocumentEvidenceRepository;
import org.bdinetwork.asr.attribute.EvidenceDetailsSPI;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.asr.document.DocumentService;
import org.bdinetwork.marketplace.asr.document.DocumentEvidenceTypes;

/// The [EvidenceDetailsSPI] for uploaded-document evidence, reporting the stored document's id under `documentId` and
/// its name under `fileName`.
@ApplicationScoped
public class DocumentEvidenceDetailsProvider implements EvidenceDetailsSPI {

    private final DocumentEvidenceRepository repository;
    private final DocumentService documents;

    @Inject
    public DocumentEvidenceDetailsProvider(DocumentEvidenceRepository repository, DocumentService documents) {
        this.repository = repository;
        this.documents = documents;
    }

    @Override
    public boolean supports(String type) {
        return DocumentEvidenceTypes.isDocument(type);
    }

    @Override
    public Map<String, Object> getDetails(Evidence evidence) {
        var details = new HashMap<String, Object>();
        repository.find("evidence", evidence).firstResultOptional().ifPresent(docEv -> {
            details.put("documentId", docEv.documentId);
            documents.find(docEv.documentId).ifPresent(doc -> details.put("fileName", doc.fileName()));
        });
        return details;
    }
}
