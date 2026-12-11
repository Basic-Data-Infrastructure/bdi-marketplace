package org.bdinetwork.marketplace.asr.onboarding;

import java.util.List;

import jakarta.annotation.Priority;
import jakarta.inject.Singleton;

import org.bdinetwork.asr.onboarding.AttributeRequirement;
import org.bdinetwork.asr.onboarding.BooleanAttributeId;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingEvaluator;
import org.bdinetwork.asr.onboarding.OnboardingRequirement;
import org.bdinetwork.asr.onboarding.Severity;
import org.bdinetwork.marketplace.asr.checks.AliasSchemeIdentifierCheck;
import org.bdinetwork.marketplace.asr.checks.IdentifierAvailableCheck;
import org.bdinetwork.marketplace.asr.checks.IdentifierPresentCheck;
import org.bdinetwork.marketplace.asr.checks.RegisterManualJudgementCheck;

/// An [OnboardingEvaluator] that supports every country at the lowest priority. A dedicated country evaluator wins for
/// the countries it owns, so this one is reached only for countries without an evaluator of their own. Its three
/// requirements are the universal onboarding floor: a business register identifier must be present to submit and held by
/// no participant to approve, and register-specific matters await an administrator's judgement.
///
/// @apiNote A deployment ships this evaluator to give an unclaimed country the mostly-manual route rather than the empty
///          evaluation it would otherwise get.
@Singleton
@Priority(Integer.MIN_VALUE)
public class DefaultOnboardingEvaluator implements OnboardingEvaluator {

    /// The single decision the universal floor asks the admin for. The floor answers for every country, so it groups
    /// its checks under the one decision that holds regardless of register: the applicant's registration is confirmed.
    static final BooleanAttributeId REGISTRATION_CONFIRMED = new BooleanAttributeId("registration-confirmed",
            "Company registration confirmed");

    private final List<AttributeRequirement> attributeRequirements;

    DefaultOnboardingEvaluator(
            IdentifierPresentCheck identifierPresent,
            IdentifierAvailableCheck identifierAvailable,
            AliasSchemeIdentifierCheck aliasScheme) {
        this.attributeRequirements = List.of(new AttributeRequirement(REGISTRATION_CONFIRMED, List.of(
                new OnboardingRequirement(identifierPresent, Severity.BLOCKS, Severity.BLOCKS_TECHNICAL),
                new OnboardingRequirement(identifierAvailable, Severity.ADVISORY, Severity.BLOCKS_TECHNICAL),
                // A country nobody configured an alias scheme for reports MISSING here, so its approval is refused on
                // the checklist rather than failing inside admission with no alias to mint an organization from.
                new OnboardingRequirement(aliasScheme, Severity.ADVISORY, Severity.BLOCKS_TECHNICAL),
                new OnboardingRequirement(new RegisterManualJudgementCheck(), Severity.ADVISORY, Severity.BLOCKS))));
    }

    @Override
    public boolean supports(String intakeCountry) {
        return true;
    }

    @Override
    public List<AttributeRequirement> getAttributeRequirements(CheckView request) {
        return attributeRequirements;
    }

    /// Raised to [Severity#BLOCKS] (ADR-00024): the floor's whole point is the "mostly manual" route, so its one
    /// `BLOCKS`-tier check (`register.manual-judgement`) must stay overridable, matching NL rather than the
    /// strict default.
    @Override
    public Severity approvalOverrideCeiling() {
        return Severity.BLOCKS;
    }
}
