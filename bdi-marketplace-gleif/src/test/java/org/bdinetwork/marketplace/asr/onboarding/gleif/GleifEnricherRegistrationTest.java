package org.bdinetwork.marketplace.asr.onboarding.gleif;

import java.util.List;

import jakarta.inject.Inject;

import org.bdinetwork.asr.onboarding.EnrichmentStep;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.arc.All;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

/// With `gleif.enabled=true`, the [GleifEnricher] is CDI-discovered as an [EnrichmentStep].
@QuarkusTest
@TestProfile(GleifEnabledTestProfile.class)
class GleifEnricherRegistrationTest {

    @Inject
    @All
    List<EnrichmentStep<?>> steps;

    @Test
    void flagOn_gleifEnricherStepIsRegistered() {
        assertThat(steps).filteredOn(GleifEnricher.class::isInstance).hasSize(1);
    }
}
