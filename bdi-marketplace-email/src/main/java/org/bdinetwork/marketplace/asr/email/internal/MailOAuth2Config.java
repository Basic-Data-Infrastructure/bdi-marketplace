package org.bdinetwork.marketplace.asr.email.internal;

import java.util.Optional;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

/// The SMTP relay that authenticates with an OAuth2 access token (SASL XOAUTH2) instead of a password, as Exchange
/// Online requires. Setting [#tokenUrl()] switches every mail the register sends to this relay.
@ConfigMapping(prefix = "asr.mail.oauth2")
public interface MailOAuth2Config {

    /// The token endpoint of the client-credentials grant, for example
    /// `https://login.microsoftonline.com/<tenant>/oauth2/v2.0/token`.
    Optional<String> tokenUrl();

    /// The client id of the app registration that may send as [#user()].
    Optional<String> clientId();

    /// The client secret of [#clientId()].
    Optional<String> clientSecret();

    /// The scope the token is requested for.
    @WithDefault("https://outlook.office365.com/.default")
    String scope();

    /// The mailbox the relay signs in as, which is also the only sender address it accepts.
    Optional<String> user();

    /// The relay's host name.
    @WithDefault("smtp.office365.com")
    String host();

    /// The relay's submission port.
    @WithDefault("587")
    int port();

    /// Whether the connection must upgrade to TLS before signing in.
    ///
    /// @apiNote `false` sends the access token in clear text: only for a relay on the same host, as in a test.
    @WithDefault("true")
    boolean startTls();
}
