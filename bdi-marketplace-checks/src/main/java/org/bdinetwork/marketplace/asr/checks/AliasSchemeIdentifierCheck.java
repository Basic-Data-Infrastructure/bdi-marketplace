package org.bdinetwork.marketplace.asr.checks;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;
import org.bdinetwork.asr.participant.OrganizationAliasSchemes;

/// An [OnboardingCheck] (`identifier.alias-scheme`) that requires exactly one identifier of the scheme the intake
/// country requires for its participants: `SATISFIED` for one, `MISSING` for none, `FAILED` for several.
///
/// @apiNote While the technical organization handle is now a stable UUID, this check ensures the request carries a
///          primary legal identifier (e.g., KVK) for metadata quality. An unstamped request, or a country with no
///          configured scheme, reports `MISSING`, which keeps the refusal on the review checklist instead of surfacing
///          as a failure inside admission.
@Singleton
public class AliasSchemeIdentifierCheck implements OnboardingCheck {

    private final OrganizationAliasSchemes schemes;

    public AliasSchemeIdentifierCheck(OrganizationAliasSchemes schemes) {
        this.schemes = schemes;
    }

    @Override
    public String checkId() {
        return "identifier.alias-scheme";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        return CheckFinding.of(outcome(request));
    }

    private CheckOutcome outcome(CheckView request) {
        var intakeCountry = request.intakeCountry();
        if (intakeCountry == null) {
            return CheckOutcome.MISSING;
        }
        return schemes.schemeFor(intakeCountry).map(scheme -> outcomeOf(countIdentifiersOf(request, scheme)))
                .orElse(CheckOutcome.MISSING);
    }

    private static long countIdentifiersOf(CheckView request, SchemeUri scheme) {
        return request.identifiers().stream()
                .filter(identifier -> identifier.identifierUri().scheme().equals(scheme))
                .count();
    }

    private static CheckOutcome outcomeOf(long matches) {
        if (matches == 0) {
            return CheckOutcome.MISSING;
        }
        return matches == 1 ? CheckOutcome.SATISFIED : CheckOutcome.FAILED;
    }

    @Override
    public String defaultMessage() {
        return "Valid registration number for the intake country";
    }
}
