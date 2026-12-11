package org.bdinetwork.marketplace.asr.email.internal;

import jakarta.enterprise.context.ApplicationScoped;

import org.bdinetwork.asr.common.EmailProvider;
import org.bdinetwork.asr.common.EmailRequest;

import io.quarkus.arc.properties.IfBuildProperty;

/// An [EmailProvider] for Azure Communication Services, selected by the build property `asr.email.provider=azure`.
/// Every call to [#send(EmailRequest)] throws [UnsupportedOperationException].
@ApplicationScoped
@IfBuildProperty(name = "asr.email.provider", stringValue = "azure")
public class AzureCommunicationEmailProvider implements EmailProvider {

    @Override
    public void send(EmailRequest request) {
        throw new UnsupportedOperationException("Azure Communication Services email provider is not yet implemented.");
    }
}
