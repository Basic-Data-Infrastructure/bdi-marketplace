package org.bdinetwork.marketplace.asr.email.internal;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletionException;

import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import org.jspecify.annotations.Nullable;

import io.quarkus.oidc.client.OidcClient;
import io.quarkus.oidc.client.OidcClients;
import io.quarkus.oidc.client.Tokens;
import io.quarkus.oidc.client.runtime.OidcClientConfig;
import io.quarkus.oidc.common.runtime.config.OidcClientCommonConfig.Credentials.Secret.Method;
import io.vertx.core.Context;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.Vertx;
import io.vertx.ext.auth.authentication.UsernamePasswordCredentials;
import io.vertx.ext.mail.LoginOption;
import io.vertx.ext.mail.MailClient;
import io.vertx.ext.mail.MailConfig;
import io.vertx.ext.mail.MailMessage;
import io.vertx.ext.mail.StartTLSOptions;

/// Sends HTML mail through the SMTP relay of [MailOAuth2Config], signing in with an access token from the
/// client-credentials grant. The token is fetched on the first send and again once it is about to expire.
///
/// @implNote The Quarkus Mailer reads its password once from configuration, so it cannot follow a token that expires
///           within the hour. The Vert.x mail client underneath asks a supplier for credentials on every new connection;
///           keep-alive is off, so every mail opens a connection and signs in with a current token.
@ApplicationScoped
public class OAuth2SmtpTransport {

    private static final Logger LOG = Logger.getLogger(OAuth2SmtpTransport.class);

    /// A token this close to its expiry is replaced, so it cannot expire between the sign-in and the send.
    private static final Duration EXPIRY_MARGIN = Duration.ofSeconds(60);
    private static final Duration TOKEN_CLIENT_TIMEOUT = Duration.ofSeconds(10);
    private static final String XOAUTH2 = "XOAUTH2";

    /// Exchange Online allows a mailbox three concurrent submissions, and Keycloak's realms send as the same mailbox.
    private static final int MAX_CONNECTIONS = 1;

    private final Vertx vertx;
    private final MailOAuth2Config config;
    private final OidcClients oidcClients;
    private final String from;

    private @Nullable Relay relay;
    private volatile @Nullable Tokens tokens;

    @Inject
    public OAuth2SmtpTransport(
            Vertx vertx,
            MailOAuth2Config config,
            OidcClients oidcClients,
            @ConfigProperty(name = "asr.mail.from") String from) {
        this.vertx = vertx;
        this.config = config;
        this.oidcClients = oidcClients;
        this.from = from;
    }

    /// Whether this relay, rather than the Quarkus Mailer, carries the register's mail.
    boolean enabled() {
        return config.tokenUrl().isPresent();
    }

    /// Sends one HTML mail and returns once the relay has accepted it.
    ///
    /// @throws IllegalStateException when the configuration is incomplete, no token is issued, or the relay refuses the
    ///                               sign-in or the mail
    void send(String to, String subject, String html) {
        MailMessage message = new MailMessage().setFrom(from).setTo(to).setSubject(subject).setHtml(html);
        try {
            relay().mailClient().sendMail(message).toCompletionStage().toCompletableFuture().join();
        } catch (CompletionException e) {
            Throwable failure = e.getCause() != null ? e.getCause() : e;
            throw new IllegalStateException("Mail not sent through %s:%d: %s".formatted(config.host(), config.port(),
                    failure.getMessage()), failure);
        }
    }

    private synchronized Relay relay() {
        Relay current = relay;
        if (current == null) {
            current = connect();
            relay = current;
        }
        return current;
    }

    private Relay connect() {
        String user = required(config.user(), "user");
        OidcClientConfig tokenClientConfig = OidcClientConfig.builder()
                .id("asr-mail-oauth2")
                .discoveryEnabled(false)
                .tokenPath(required(config.tokenUrl(), "token-url"))
                .clientId(required(config.clientId(), "client-id"))
                .credentials().clientSecret(required(config.clientSecret(), "client-secret"), Method.POST).end()
                .scopes(config.scope())
                .build();
        OidcClient tokenClient = oidcClients.newClient(tokenClientConfig).await().atMost(TOKEN_CLIENT_TIMEOUT);

        // XOAUTH2 alone: Exchange also offers LOGIN, which the client must never try with a token as the password.
        MailConfig mailConfig = new MailConfig(config.host(), config.port(),
                config.startTls() ? StartTLSOptions.REQUIRED : StartTLSOptions.DISABLED, LoginOption.XOAUTH2)
                .setAuthMethods(XOAUTH2)
                .setKeepAlive(false)
                .setMaxPoolSize(MAX_CONNECTIONS);
        MailClient mailClient = MailClient.builder(vertx)
                .with(mailConfig)
                .withCredentialsSupplier(() -> credentials(tokenClient, user))
                .build();
        return new Relay(mailClient, tokenClient);
    }

    /// The mailbox with a current access token as its password, which is what XOAUTH2 signs in with.
    private Future<UsernamePasswordCredentials> credentials(OidcClient tokenClient, String user) {
        Tokens held = tokens;
        if (held != null && !expiresSoon(held)) {
            return Future.succeededFuture(new UsernamePasswordCredentials(user, held.getAccessToken()));
        }
        // The token arrives on the token client's thread; the mail client expects it on the connection's context.
        Context connectionContext = vertx.getOrCreateContext();
        Promise<UsernamePasswordCredentials> signIn = Promise.promise();
        tokenClient.getTokens().subscribe().with(fresh -> {
            tokens = fresh;
            connectionContext.runOnContext(
                    ignored -> signIn.complete(new UsernamePasswordCredentials(user, fresh.getAccessToken())));
        }, failure -> connectionContext.runOnContext(ignored -> signIn.fail(failure)));
        return signIn.future();
    }

    private static boolean expiresSoon(Tokens held) {
        Long expiresAtEpochSeconds = held.getAccessTokenExpiresAt();
        return expiresAtEpochSeconds == null
                || Instant.now().plus(EXPIRY_MARGIN).getEpochSecond() >= expiresAtEpochSeconds;
    }

    private static String required(Optional<String> value, String key) {
        return value.orElseThrow(() -> new IllegalStateException(
                "asr.mail.oauth2.token-url is set, so asr.mail.oauth2.%s must be set too".formatted(key)));
    }

    @PreDestroy
    synchronized void close() {
        Relay current = relay;
        if (current == null) {
            return;
        }
        relay = null;
        current.mailClient().close();
        try {
            current.tokenClient().close();
        } catch (IOException e) {
            LOG.debugf(e, "Closing the token client of the mail relay %s failed; the process is stopping",
                    config.host());
        }
    }

    /// The two clients one relay needs, built together on the first send.
    private record Relay(MailClient mailClient, OidcClient tokenClient) {
    }
}
