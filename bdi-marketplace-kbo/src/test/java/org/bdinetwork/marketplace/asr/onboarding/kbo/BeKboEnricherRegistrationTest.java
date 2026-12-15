package org.bdinetwork.marketplace.asr.onboarding.kbo;

import java.util.List;

import jakarta.inject.Inject;

import org.bdinetwork.asr.onboarding.EnrichmentStep;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.arc.All;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

/// With `cbe.kbodata.token` set, [BeKboEnricher] is CDI-discoverable as an [EnrichmentStep].
@QuarkusTest
@TestProfile(BeKboEnricherEnabledTestProfile.class)
class BeKboEnricherRegistrationTest {

    @Inject
    @All
    List<EnrichmentStep<?>> steps;

    @Test
    void kbodataTokenConfigured_beKboEnricherStepIsRegistered() {
        assertThat(steps).filteredOn(BeKboEnricher.class::isInstance).hasSize(1);
    }

}
