package org.bdinetwork.marketplace.asr.eherkenning.internal;

import org.bdinetwork.asr.error.ProblemException;

/// Thrown when the key set that verifies the eHerkenning token cannot be fetched (TDR-MARKETPLACE-0096). The token was
/// not judged: this is an outage of the key source, answered 503 so it reaches alerting instead of reading as a
/// bad login.
public class EHerkenningKeySourceUnavailableException extends ProblemException {

    public EHerkenningKeySourceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    @Override
    public int getStatus() {
        return 503;
    }

    @Override
    public String getTitle() {
        return "eHerkenning verification keys unavailable";
    }
}
