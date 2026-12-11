package org.bdinetwork.marketplace.asr.eherkenning.internal;

import org.bdinetwork.asr.error.ValidationProblemException;

/**
 * Thrown when the transient eHerkenning signed token fails verification.
 */
public class EHerkenningTokenException extends ValidationProblemException {

    public EHerkenningTokenException(String message, Throwable cause) {
        super(message);
        initCause(cause);
    }

    public EHerkenningTokenException(String message) {
        super(message);
    }

    @Override
    public String getTitle() {
        return "eHerkenning token failed verification";
    }
}
