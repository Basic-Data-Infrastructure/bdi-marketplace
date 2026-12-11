package org.bdinetwork.marketplace.asr.email.internal;

import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.qute.Engine;
import io.vertx.core.Vertx;

/// The parsed-subject cache is keyed on the bundle that was resolved, so requested locales that fall back to one bundle
/// do not each parse and hold their own copy of the same template. Only subjects are resolved, so no mail is sent and
/// the provider needs neither a mailer nor a relay.
class SmtpEmailProviderSubjectCacheTest {

    private static final String SUBJECT_KEY = "email_participant_subject_suspended";
    private static final Map<String, Object> DATA = Map.of("legalName", "Acme Logistics B.V.");

    private final Engine qute = Engine.builder().addDefaults().build();
    private final Vertx vertx = Vertx.vertx();

    @AfterEach
    void closeVertx() {
        vertx.close();
    }

    /// A provider that only resolves subjects: the mailer and relay are used by `send` alone, which these tests never
    /// call.
    @SuppressWarnings("NullAway")
    private SmtpEmailProvider subjectOnlyProvider() {
        return new SmtpEmailProvider(null, null, qute, vertx);
    }

    @Test
    void twoRequestedLocalesResolvingToOneBundle_shareOneCacheEntry() {
        var provider = subjectOnlyProvider();

        String dutch = provider.resolveSubject(SUBJECT_KEY, Locale.forLanguageTag("nl"), DATA);
        String belgianDutch = provider.resolveSubject(SUBJECT_KEY, Locale.forLanguageTag("nl-BE"), DATA);

        assertThat(belgianDutch).isEqualTo(dutch);
        assertThat(provider.subjectTemplateCount()).isEqualTo(1);
    }

    @Test
    void localesResolvingToDifferentBundles_holdSeparateEntries() {
        var provider = subjectOnlyProvider();

        provider.resolveSubject(SUBJECT_KEY, Locale.forLanguageTag("de"), DATA);
        provider.resolveSubject(SUBJECT_KEY, Locale.forLanguageTag("nl"), DATA);

        assertThat(provider.subjectTemplateCount()).isEqualTo(2);
    }
}
