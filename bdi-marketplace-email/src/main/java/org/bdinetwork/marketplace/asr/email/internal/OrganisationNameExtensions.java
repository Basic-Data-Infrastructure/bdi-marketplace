package org.bdinetwork.marketplace.asr.email.internal;

import org.jspecify.annotations.Nullable;

import io.quarkus.qute.TemplateExtension;

/// One definition of "this mail has an organisation name" for every email template. A name of only whitespace is no
/// name, so templates ask `org:named(legalName)` or take `org:name(legalName)` instead of testing `legalName??`
/// themselves, which would treat a blank string as a name.
@TemplateExtension(namespace = "org")
public final class OrganisationNameExtensions {

    private OrganisationNameExtensions() {
    }

    /// True when `legalName` holds at least one non-whitespace character.
    static boolean named(@Nullable Object legalName) {
        return legalName != null && !legalName.toString().isBlank();
    }

    /// The stripped name, for a call that sits where `named(legalName)` already holds (an `{#if org:named(...)}`
    /// branch), so no fallback can apply. Called anywhere else with no name it prints nothing, never `null`.
    static Object name(@Nullable Object legalName) {
        return legalName == null ? "" : legalName.toString().strip();
    }

    /// The stripped name, or `fallback` when there is none.
    static Object name(@Nullable Object legalName, String fallback) {
        return named(legalName) ? name(legalName) : fallback;
    }

    /// The sentence with a trailing `..` collapsed to one full stop, so a name ending in a period ("B.V.") does not
    /// print two.
    static String closeSentence(Object sentence) {
        String text = String.valueOf(sentence);
        return text.endsWith("..") ? text.substring(0, text.length() - 1) : text;
    }
}
