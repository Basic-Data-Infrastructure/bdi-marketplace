package org.bdinetwork.marketplace.asr.checks;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.EnrichmentRuns;
import org.bdinetwork.asr.onboarding.OnboardingCheck;

/// An [OnboardingCheck] (`register.no-blocked-writes`) that requires the latest Enrichment Run to have recorded no
/// blocked write. Returns `FAILED` when the run recorded one, `SATISFIED` when it recorded none, and `PENDING` while no
/// run has completed for the request.
///
/// @apiNote A blocked write is an enrichment-derived identifier a guard refused: it collided with a protected identifier
///          under the same scheme, its source placed the company in another country, or none of the names its source
///          reported matched the legal name.
@Singleton
public class RegisterNoBlockedWritesCheck implements OnboardingCheck {

    private final EnrichmentRuns enrichmentRuns;

    public RegisterNoBlockedWritesCheck(EnrichmentRuns enrichmentRuns) {
        this.enrichmentRuns = enrichmentRuns;
    }

    @Override
    public String checkId() {
        return "register.no-blocked-writes";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        return CheckFinding.of(enrichmentRuns.latestFor(request.requestId())
                .map(run -> run.blockedWrites().isEmpty() ? CheckOutcome.SATISFIED : CheckOutcome.FAILED)
                .orElse(CheckOutcome.PENDING));
    }

    @Override
    public String defaultMessage() {
        return "No conflicts found during enrichment";
    }
}
