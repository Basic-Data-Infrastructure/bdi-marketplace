package org.bdinetwork.marketplace.asr.eherkenning.internal.persistence;

import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;

/// A Panache repository for [EHerkenningEvidence] rows, keyed by UUID.
@ApplicationScoped
public class EHerkenningEvidenceRepository implements PanacheRepositoryBase<EHerkenningEvidence, UUID> {
}
