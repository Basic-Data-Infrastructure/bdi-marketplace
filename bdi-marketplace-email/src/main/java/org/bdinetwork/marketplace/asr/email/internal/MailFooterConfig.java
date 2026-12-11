package org.bdinetwork.marketplace.asr.email.internal;

import java.util.Optional;

import io.smallrye.config.ConfigMapping;

/// The operator-supplied facts of the mail footer. Each is optional: an unset one is left out of the footer rather than
/// rendered as a dead link or an empty line, because no environment owns a real value by default.
@ConfigMapping(prefix = "asr.mail.footer")
public interface MailFooterConfig {

    /// Link target of the "Privacy statement" label, for example `https://example.org/privacy`.
    Optional<String> privacyUrl();

    /// Link target of the "Contact the register team" label, for example `mailto:register@example.org`.
    Optional<String> contactUrl();

    /// The postal address printed after the network name.
    Optional<String> address();
}
