/// The marketplace's onboarding evaluators and enrichment steps, discovered as CDI beans. Home of the universal floor
/// [DefaultOnboardingEvaluator], the low-priority evaluator supporting every country, and of the offline identifier
/// derivations; the steps that poll a register or an external service live in the `kvk`, `kbo`, `gleif` and `vies`
/// subpackages. Non-null by default (JSpecify `@NullMarked`).
@NullMarked
package org.bdinetwork.marketplace.asr.onboarding;

import org.jspecify.annotations.NullMarked;
