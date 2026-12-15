package org.bdinetwork.marketplace.asr.onboarding.kbo;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

public class BeKboEnricherEnabledTestProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("cbe.kbodata.token", "test-kbodata-token");
    }
}