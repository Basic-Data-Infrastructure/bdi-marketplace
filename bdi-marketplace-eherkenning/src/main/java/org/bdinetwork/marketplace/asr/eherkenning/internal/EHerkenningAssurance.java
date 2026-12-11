package org.bdinetwork.marketplace.asr.eherkenning.internal;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jspecify.annotations.Nullable;

/// The eHerkenning LoA vocabulary: maps a wire LoA value onto the broker-neutral [AssuranceLevel] and enforces the
/// substantial minimum a step-up requires.
///
/// @implNote Only the vocabulary is configurable, via `eherkenning.token.loa.*`; which level a value stands for is fixed
///           in code.
@ApplicationScoped
public class EHerkenningAssurance {

    private final Set<String> substantialLoaValues;
    private final Set<String> highLoaValues;

    @Inject
    public EHerkenningAssurance(
            @ConfigProperty(name = "eherkenning.token.loa.substantial", defaultValue = EHerkenningClaimVerificationProvider.DEFAULT_SUBSTANTIAL_LOA) String substantialLoa,
            @ConfigProperty(name = "eherkenning.token.loa.high", defaultValue = EHerkenningClaimVerificationProvider.DEFAULT_HIGH_LOA) String highLoa) {
        this.substantialLoaValues = parseLoaValues(substantialLoa);
        this.highLoaValues = parseLoaValues(highLoa);
    }

    /// Parses a comma-separated LoA value list into a set, trimming each entry and dropping blanks.
    private static Set<String> parseLoaValues(String commaList) {
        return Arrays.stream(commaList.split(",")).map(String::trim).filter(value -> !value.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /// Returns the assurance level the LoA value stands for; a missing or unrecognised value is [AssuranceLevel#LOW].
    public AssuranceLevel levelOf(@Nullable String loa) {
        if (loa != null && highLoaValues.contains(loa)) {
            return AssuranceLevel.HIGH;
        }
        if (loa != null && substantialLoaValues.contains(loa)) {
            return AssuranceLevel.SUBSTANTIAL;
        }
        return AssuranceLevel.LOW;
    }

    /// Refuses an LoA value below substantial.
    ///
    /// @throws InsufficientAssuranceException when `loa` is missing or stands for [AssuranceLevel#LOW]
    public void requireSubstantial(@Nullable String loa) {
        if (levelOf(loa).compareTo(AssuranceLevel.SUBSTANTIAL) < 0) {
            throw new InsufficientAssuranceException(
                    "eHerkenning level of assurance '%s' is below the required substantial (loa3)".formatted(loa));
        }
    }
}
