package org.bdinetwork.marketplace.asr.eherkenning.internal;

import org.bdinetwork.asr.error.ValidationProblemException;

/// Thrown when an eHerkenning round proved a level of assurance below substantial (LoA3), which a step-up refuses
/// before recording any evidence.
public class InsufficientAssuranceException extends ValidationProblemException {

    public InsufficientAssuranceException(String message) {
        super(message);
    }

    @Override
    public String getTitle() {
        return "eHerkenning assurance level too low";
    }
}
