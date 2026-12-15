package org.bdinetwork.marketplace.asr.onboarding.kvk;

import java.util.List;

import jakarta.inject.Inject;

import org.bdinetwork.asr.onboarding.EnrichmentStep;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.arc.All;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

/// With `kvk.api.key` set, [NlKvkEnricher] is CDI-discoverable as an [EnrichmentStep].
@QuarkusTest
@TestProfile(NlKvkEnricherEnabledTestProfile.class)
class NlKvkEnricherRegistrationTest {

    @Inject
    @All
    List<EnrichmentStep<?>> steps;

    @Test
    void kvkKeyConfigured_nlKvkEnricherStepIsRegistered() {
        assertThat(steps).filteredOn(NlKvkEnricher.class::isInstance).hasSize(1);
    }

}
