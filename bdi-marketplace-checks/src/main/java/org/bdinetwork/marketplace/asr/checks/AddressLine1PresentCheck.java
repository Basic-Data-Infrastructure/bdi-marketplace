package org.bdinetwork.marketplace.asr.checks;

import jakarta.inject.Singleton;

import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.OnboardingCheck;
import org.jspecify.annotations.Nullable;

/// An [OnboardingCheck] (`address.line1-present`) that requires a non-blank registered office street, house number,
/// postal code and city (the address is split into discrete fields). `addition` stays optional and plays no part in this
/// check. Returns `SATISFIED` when all four required fields are non-blank, `MISSING` otherwise.
@Singleton
public class AddressLine1PresentCheck implements OnboardingCheck {

    @Override
    public String checkId() {
        return "address.line1-present";
    }

    @Override
    public CheckFinding evaluate(CheckView request) {
        return CheckFinding.of(outcome(request));
    }

    private CheckOutcome outcome(CheckView request) {
        var present = nonBlank(request.street()) && nonBlank(request.houseNumber()) && nonBlank(request.postalCode())
                && nonBlank(request.city());
        return present ? CheckOutcome.SATISFIED : CheckOutcome.MISSING;
    }

    private static boolean nonBlank(@Nullable String value) {
        return value != null && !value.isBlank();
    }

    @Override
    public String defaultMessage() {
        return "Registered office address is present";
    }
}
