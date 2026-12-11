package org.bdinetwork.marketplace.asr.eherkenning.internal;

import org.bdinetwork.asr.error.ValidationProblemException;

/// Thrown when a verified eHerkenning token carries no KvK number, or a blank one, so the round proved nothing to match
/// against. A step-up refuses it before recording any evidence or audit record.
public class MissingKvkNumberException extends ValidationProblemException {

    public MissingKvkNumberException(String message) {
        super(message);
    }

    @Override
    public String getTitle() {
        return "eHerkenning round proved no KvK number";
    }
}
