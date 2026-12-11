/// The GLEIF LEI integration for NL and BE: the keyless JSON:API client for `api.gleif.org`, its Jackson response view,
/// and the Review-family [org.bdinetwork.asr.onboarding.EnrichmentStep] that resolves a company's LEI from its national
/// register number. It serves two Intake Countries, so it sits outside the country packages. Non-null by default
/// (JSpecify `@NullMarked`), except the JSON:API DTO fields, which are `@Nullable` because GLEIF omits branches
/// per record.
@NullMarked
package org.bdinetwork.marketplace.asr.onboarding.gleif;

import org.jspecify.annotations.NullMarked;
