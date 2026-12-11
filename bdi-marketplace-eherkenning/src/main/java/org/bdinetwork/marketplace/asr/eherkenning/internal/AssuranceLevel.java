package org.bdinetwork.marketplace.asr.eherkenning.internal;

/// A broker-neutral assurance level for a verified claim, aligned with the eIDAS scale. Declared weakest-first, so
/// ordinal order is assurance order: a claim set is only as strong as its weakest claim.
///
/// @implSpec A verification provider maps its source's wire vocabulary (eHerkenning LoA, eIDAS class) onto this scale,
///           so consumers never branch on a broker.
public enum AssuranceLevel {
    LOW, SUBSTANTIAL, HIGH
}
