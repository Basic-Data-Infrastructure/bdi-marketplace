package org.bdinetwork.marketplace.asr.vies.internal;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.enterprise.context.ApplicationScoped;

import org.bdinetwork.asr.attribute.EvidenceView;
import org.bdinetwork.asr.attribute.entity.Evidence;
import org.bdinetwork.marketplace.asr.vies.VatValidations;

/// Implementation of the [VatValidations] read model in the marketplace, parsing the VIES metadata the VIES step
/// records in the evidence `reason`.
@ApplicationScoped
public class VatValidationsImpl implements VatValidations {

    private static final Pattern NAME_PATTERN = Pattern.compile(";\\s*name=(.*?)(?=;\\s*consultation=|$)");
    private static final Pattern CONSULTATION_PATTERN = Pattern.compile(";\\s*consultation=(.*?)$");

    @Override
    public VatVerdict verdictOf(EvidenceView evidence) {
        boolean valid = evidence.validationStatus() == Evidence.Status.Approved;
        String reason = evidence.reason();
        String traderName = null;
        String consultationNumber = null;
        if (reason != null) {
            Matcher nameMatcher = NAME_PATTERN.matcher(reason);
            if (nameMatcher.find()) {
                String candidate = nameMatcher.group(1).trim();
                if (!candidate.isBlank()) {
                    traderName = candidate;
                }
            }
            Matcher consultationMatcher = CONSULTATION_PATTERN.matcher(reason);
            if (consultationMatcher.find()) {
                String candidate = consultationMatcher.group(1).trim();
                if (!candidate.isBlank()) {
                    consultationNumber = candidate;
                }
            }
        }
        return new VatVerdict(valid, traderName, consultationNumber);
    }
}
