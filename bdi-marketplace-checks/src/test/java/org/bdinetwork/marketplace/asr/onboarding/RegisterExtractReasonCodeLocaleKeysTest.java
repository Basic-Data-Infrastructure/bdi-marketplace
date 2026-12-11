package org.bdinetwork.marketplace.asr.onboarding;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.bdinetwork.asr.testsupport.CoreUiPackage;
import org.bdinetwork.marketplace.asr.onboarding.RegisterExtractArchival.ReasonCode;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/// Plain-JUnit proof that every [ReasonCode] a register-extract evidence row can carry has a translation in every
/// portal locale, so a new or renamed code fails here rather than rendering as its raw code on the admin's screen.
class RegisterExtractReasonCodeLocaleKeysTest {

    private static final List<String> LOCALES = List.of("en-GB", "nl-NL", "de-DE");

    @Test
    void everyReasonCode_hasATranslationInEveryLocale() {
        for (var locale : LOCALES) {
            var reasonCodes = reasonCodesIn(locale);
            for (var code : ReasonCode.values()) {
                assertThat(reasonCodes.path(code.name()).isTextual())
                        .as("locale %s is missing evidence.reasonCode.%s", locale, code.name()).isTrue();
            }
        }
    }

    private static JsonNode reasonCodesIn(String locale) {
        var path = CoreUiPackage.locale(locale);
        try {
            return new ObjectMapper().readTree(path.toFile()).at("/evidence/reasonCode");
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the core-ui locale " + path, e);
        }
    }
}
