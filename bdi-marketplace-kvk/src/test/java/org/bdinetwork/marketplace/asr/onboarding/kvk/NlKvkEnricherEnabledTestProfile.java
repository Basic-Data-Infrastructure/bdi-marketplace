package org.bdinetwork.marketplace.asr.onboarding.kvk;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

public class NlKvkEnricherEnabledTestProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("kvk.api.key", "test-kvk-key");
    }
}