/// The Review-family KVK Basisprofiel integration for the Netherlands: the paid REST client, its Jackson response view,
/// and the [org.bdinetwork.asr.onboarding.OnboardingEnricher] that spends one call per Enrichment Run. Non-null by
/// default (JSpecify `@NullMarked`).
///
/// @apiNote The Basisprofiel DTO fields are `@Nullable` because the register omits whole branches: a registered company
///          has no end date.
@NullMarked
package org.bdinetwork.marketplace.asr.onboarding.kvk;

import org.jspecify.annotations.NullMarked;
