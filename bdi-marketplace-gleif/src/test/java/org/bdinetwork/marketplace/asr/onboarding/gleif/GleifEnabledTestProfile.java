package org.bdinetwork.marketplace.asr.onboarding.gleif;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

public class GleifEnabledTestProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("gleif.enabled", "true");
    }
}