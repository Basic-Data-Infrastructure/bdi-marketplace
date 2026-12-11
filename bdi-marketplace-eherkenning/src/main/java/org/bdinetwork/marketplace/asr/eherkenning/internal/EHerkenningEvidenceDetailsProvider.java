package org.bdinetwork.marketplace.asr.eherkenning.internal;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.bdinetwork.asr.attribute.EvidenceDetailsSPI;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.marketplace.asr.eherkenning.EHerkenningEvidenceTypes;
import org.bdinetwork.marketplace.asr.eherkenning.internal.persistence.EHerkenningEvidenceRepository;

/// The [EvidenceDetailsSPI] for eHerkenning evidence, reporting the assurance level, acting-subject pseudonym,
/// representation flag, stored claims and claims hash. eHerkenning evidence counts as control evidence.
@ApplicationScoped
public class EHerkenningEvidenceDetailsProvider implements EvidenceDetailsSPI {

    private final EHerkenningEvidenceRepository repository;

    @Inject
    public EHerkenningEvidenceDetailsProvider(EHerkenningEvidenceRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean supports(String type) {
        return EHerkenningEvidenceTypes.EVIDENCE_TYPE.equals(type);
    }

    @Override
    public Set<String> controlEvidenceTypes() {
        return Set.of(EHerkenningEvidenceTypes.EVIDENCE_TYPE);
    }

    @Override
    public Map<String, Object> getDetails(Evidence evidence) {
        var details = new HashMap<String, Object>();
        repository.find("evidence", evidence).firstResultOptional().ifPresent(eh -> {
            details.put("assuranceLevel", eh.assuranceLevel);
            details.put("actingSubjectPseudonym", eh.actingSubjectPseudonym);
            details.put("represents", eh.represents);
            details.put("claims", eh.claims);
            details.put("evidenceHash", eh.evidenceHash);
        });
        return details;
    }
}
