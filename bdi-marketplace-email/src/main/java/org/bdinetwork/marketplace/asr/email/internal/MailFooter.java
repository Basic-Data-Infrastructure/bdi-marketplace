package org.bdinetwork.marketplace.asr.email.internal;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Named;

import org.jspecify.annotations.Nullable;

/// The footer settings as a template namespace: `{cdi:mailFooter.privacyUrl??}` is true only for a non-blank value, so
/// a template tests one thing and never has to treat an empty string as "set".
@Named("mailFooter")
@ApplicationScoped
public class MailFooter {

    private final MailFooterConfig config;

    MailFooter(MailFooterConfig config) {
        this.config = config;
    }

    public @Nullable String privacyUrl() {
        return nonBlank(config.privacyUrl());
    }

    public @Nullable String contactUrl() {
        return nonBlank(config.contactUrl());
    }

    public @Nullable String address() {
        return nonBlank(config.address());
    }

    /// True when at least one of the two links will render.
    public boolean hasLinks() {
        return privacyUrl() != null || contactUrl() != null;
    }

    private static @Nullable String nonBlank(java.util.Optional<String> value) {
        return value.filter(v -> !v.isBlank()).map(String::strip).orElse(null);
    }
}
