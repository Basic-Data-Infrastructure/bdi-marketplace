package org.bdinetwork.marketplace.asr.eherkenning.internal;

import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.bdinetwork.asr.attribute.AttestationTypeResolver;
import org.bdinetwork.asr.attribute.EvidenceService;
import org.bdinetwork.asr.attribute.NewEvidence;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.asr.attribute.entity.LegalEntityIdentifier;
import org.bdinetwork.marketplace.asr.eherkenning.EHerkenningEvidenceTypes;
import org.bdinetwork.marketplace.asr.eherkenning.internal.persistence.EHerkenningEvidence;
import org.bdinetwork.marketplace.asr.eherkenning.internal.persistence.EHerkenningEvidenceRepository;
import org.jboss.logging.Logger;
import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/// The [ClaimEvidencePersister] for eHerkenning rounds, writing [Evidence] of type `EHerkenning`.
@ApplicationScoped
public class EHerkenningEvidencePersister implements ClaimEvidencePersister {

    private static final Logger log = Logger.getLogger(EHerkenningEvidencePersister.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final EvidenceService evidenceService;
    private final AttestationTypeResolver attestationTypes;
    private final EHerkenningEvidenceRepository ehEvidences;

    private final EHerkenningAssurance assurance;

    @Inject
    public EHerkenningEvidencePersister(
            EvidenceService evidenceService,
            EHerkenningEvidenceRepository ehEvidences,
            AttestationTypeResolver attestationTypes,
            EHerkenningAssurance assurance) {
        this.evidenceService = evidenceService;
        this.ehEvidences = ehEvidences;
        this.attestationTypes = attestationTypes;
        this.assurance = assurance;
    }

    @Override
    public String validationSource() {
        return EHerkenningClaimVerificationProvider.VALIDATION_SOURCE;
    }

    @Override
    public Evidence persist(
            LegalEntityIdentifier identifier,
            Object brokerClaims,
            Evidence.Status status,
            @Nullable UUID applicantUserId,
            @Nullable String intakeCountry) {
        if (!(brokerClaims instanceof EHerkenningClaims claims)) {
            throw new IllegalArgumentException("Expected EHerkenningClaims, got " + brokerClaims.getClass().getName());
        }

        // The attribute module owns creating, linking and persisting the Evidence row; this persister only attaches its
        // eHerkenning-specific row to the returned entity.
        var evidence = evidenceService.record(identifier,
                new NewEvidence(EHerkenningEvidenceTypes.EVIDENCE_TYPE, Evidence.Source.Automatic, status,
                        applicantUserId),
                attestationTypes.attestationTypes(EHerkenningEvidenceTypes.EVIDENCE_TYPE, intakeCountry, identifier));

        var ehEvidence = new EHerkenningEvidence();
        var payload = serialize(claims);
        ehEvidence.claims = payload;
        ehEvidence.assuranceLevel = assuranceOf(claims.loa()).name();
        ehEvidence.actingSubjectPseudonym = claims.actingSubjectPseudonym();
        ehEvidence.represents = claims.represents();
        // The stored reference to the underlying assertion is a hash of the claims payload, not the assertion itself.
        ehEvidence.evidenceHash = evidenceHash(payload);
        ehEvidence.evidence = evidence;
        ehEvidence.createdBy = evidence.createdBy;

        ehEvidences.persist(ehEvidence);
        return evidence;
    }

    /// Returns the assurance level of a round about to be persisted, which a step-up has already held to substantial.
    ///
    /// @throws IllegalStateException when `loa` is below substantial, as such a round must be refused before this point
    private AssuranceLevel assuranceOf(@Nullable String loa) {
        var level = assurance.levelOf(loa);
        if (level == AssuranceLevel.LOW) {
            throw new IllegalStateException("eHerkenning LoA '" + loa + "' below substantial reached the persister");
        }
        return level;
    }

    private static String serialize(Object claims) {
        try {
            return JSON.writeValueAsString(claims);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize claims", e);
        }
    }

    private static String evidenceHash(String payload) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "sha256:" + java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
