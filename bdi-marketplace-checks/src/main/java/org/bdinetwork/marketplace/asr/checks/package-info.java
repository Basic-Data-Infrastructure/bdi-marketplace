/// The reusable [org.bdinetwork.asr.onboarding.OnboardingCheck] beans a consortium ships alongside its country
/// evaluators, which compose them into their onboarding requirements. Each check computes a
/// [org.bdinetwork.asr.onboarding.CheckFinding] from the request, its attestations, the core read-model seams
/// ([org.bdinetwork.asr.onboarding.EnrichmentRuns], [org.bdinetwork.asr.attribute.RegisterExtracts]) and the
/// marketplace's own [org.bdinetwork.marketplace.asr.vies.VatValidations]. Non-null by default (JSpecify `@NullMarked`).
///
/// @apiNote These checks depend on core, keeping `marketplace -> core` the single direction the ArchitectureTest allows.
///          Four edges reach marketplace siblings: a check reads the evidence-type constant of each enricher that writes
///          what it declares (TDR-MARKETPLACE-0056).
@NullMarked
package org.bdinetwork.marketplace.asr.checks;

import org.jspecify.annotations.NullMarked;
