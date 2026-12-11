package org.bdinetwork.marketplace.asr.email.internal;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.bdinetwork.asr.common.EmailProvider;
import org.bdinetwork.asr.common.EmailRequest;

import io.quarkus.arc.properties.UnlessBuildProperty;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.Mailer;
import io.quarkus.qute.Engine;
import io.quarkus.qute.Template;
import io.vertx.core.Context;
import io.vertx.core.Vertx;
import io.vertx.core.impl.VertxInternal;

/// An [EmailProvider] that renders a Qute template and sends the result as HTML mail over SMTP: through
/// [OAuth2SmtpTransport] when that relay is configured, else through the Quarkus Mailer. A subject naming a key in the
/// `messages` resource bundle is sent as that key's localized value.
///
/// Active unless `asr.email.provider=azure`, so it never meets [AzureCommunicationEmailProvider]. It replaces Core's
/// logging default because that one is a `@DefaultBean`.
///
/// @implNote Templates resolve under `src/main/resources/templates/marketplace/email/`. Every send runs on one Vert.x
///           context the provider owns, because the Vert.x mail client hangs the first send made from a worker thread
///           that carries no context — the thread a `ManagedExecutor` dispatch runs on.
@ApplicationScoped
@UnlessBuildProperty(name = "asr.email.provider", stringValue = "azure", enableIfMissing = true)
public class SmtpEmailProvider implements EmailProvider {

    private final Mailer mailer;
    private final OAuth2SmtpTransport oauth2Relay;
    private final Engine qute;
    private final Map<SubjectKey, Template> subjectTemplates = new ConcurrentHashMap<>();

    /// The context every send runs on. Created here rather than taken from the calling thread, which may carry a
    /// request's context or none at all.
    private final Context mailContext;

    @Inject
    public SmtpEmailProvider(Mailer mailer, OAuth2SmtpTransport oauth2Relay, Engine qute, Vertx vertx) {
        this.mailer = mailer;
        this.oauth2Relay = oauth2Relay;
        this.qute = qute;
        this.mailContext = ((VertxInternal) vertx).createEventLoopContext();
    }

    @Override
    public void send(EmailRequest request) {
        Locale locale = request.locale() != null ? request.locale() : Locale.getDefault();
        Template template = qute.getTemplate("marketplace/email/" + request.templateId());
        if (template == null) {
            throw new IllegalArgumentException("Email template not found: marketplace/email/" + request.templateId());
        }

        Map<String, Object> data = new HashMap<>(request.data());
        String subject = resolveSubject(request.subject(), locale, data);
        data.put("locale", locale);
        data.put("locale_tag", locale.toLanguageTag());
        String body = template.instance()
                .setLocale(locale)
                .data(data)
                .render();

        sendOnMailContext(request.to(), subject, body);
    }

    /// Sends the mail from a worker of [#mailContext] and waits for the outcome, so the mail client sees one context
    /// across the whole send. Without one, each step of the send picks up a fresh context, and the first send of a fresh
    /// mail client never completes.
    private void sendOnMailContext(String to, String subject, String html) {
        try {
            mailContext.executeBlocking(() -> {
                if (oauth2Relay.enabled()) {
                    oauth2Relay.send(to, subject, html);
                } else {
                    mailer.send(Mail.withHtml(to, subject, html));
                }
                return null;
            }, false).toCompletionStage().toCompletableFuture().join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw e;
        }
    }

    /// Returns the `messages`-bundle value for `subject` when it names a key, else `subject` unchanged. The bundle
    /// value is rendered as a Qute template over the mail's `legalName` datum, the same mechanism the bodies use, so a
    /// subject can name the organisation it is about. A missing, null or blank name selects the `<key>_noname` variant
    /// when the bundle has one, since a noun substituted into a name slot reads wrongly in a subject; without a variant
    /// it reads as the bundle's organisation fallback rather than as `null` or a gap. A padded name is stripped, by the
    /// same [OrganisationNameExtensions] rule the bodies use, so subject and body print the name alike.
    String resolveSubject(String subject, Locale locale, Map<String, Object> data) {
        try {
            ResourceBundle bundle = ResourceBundle.getBundle("messages.msg", locale, applicationClassLoader());
            if (bundle.containsKey(subject)) {
                Object legalName = data.get("legalName");
                String noNameKey = subject + "_noname";
                if (!OrganisationNameExtensions.named(legalName) && bundle.containsKey(noNameKey)) {
                    return bundle.getString(noNameKey);
                }
                Object resolved = OrganisationNameExtensions.name(legalName,
                        bundle.getString("emailOrganisationFallback"));
                return subjectTemplates.computeIfAbsent(new SubjectKey(subject, bundle.getLocale()),
                        key -> qute.parse(bundle.getString(key.subject()))).instance().data("legalName", resolved)
                        .render();
            }
        } catch (MissingResourceException ignored) {
            // No bundle for this locale: the raw subject stands.
        }
        return subject;
    }

    /// The loader that sees the application's `messages` bundles. This class's own loader can be one that sees only
    /// this library's jar, as in a Quarkus test or dev-mode run against the published artifact.
    private static ClassLoader applicationClassLoader() {
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        return context != null ? context : SmtpEmailProvider.class.getClassLoader();
    }

    /// Number of parsed subject templates held, for tests that pin the cache key.
    int subjectTemplateCount() {
        return subjectTemplates.size();
    }

    /// Parsed subject templates are cached by what determines the parse (bundle key and the locale of the bundle that
    /// was resolved, so requests falling back to one bundle share an entry), never by the rendered text, which varies
    /// with the legal name.
    private record SubjectKey(String subject, Locale locale) {
    }
}
