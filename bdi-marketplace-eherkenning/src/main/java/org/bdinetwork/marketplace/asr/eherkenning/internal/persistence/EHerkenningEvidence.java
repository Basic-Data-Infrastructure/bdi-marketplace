package org.bdinetwork.marketplace.asr.eherkenning.internal.persistence;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.asr.persistence.MetaEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/// Marketplace-specific eHerkenning evidence data, pointing to the base [Evidence] entity.
@Entity
@Table(name = "eherkenning_evidence")
public class EHerkenningEvidence extends MetaEntity {

    @Id
    @GeneratedValue
    @Column(name = "eherkenning_evidence_id")
    public UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "evidence_id", nullable = false)
    public Evidence evidence;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "claims", updatable = false)
    public @Nullable String claims;

    @Column(name = "assurance_level", updatable = false)
    public @Nullable String assuranceLevel;

    @Column(name = "acting_subject_pseudonym", columnDefinition = "text", updatable = false)
    public @Nullable String actingSubjectPseudonym;

    @Column(name = "represents", updatable = false)
    public boolean represents = false;

    @Column(name = "evidence", columnDefinition = "text", updatable = false)
    public @Nullable String evidenceHash;
}
