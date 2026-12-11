package org.bdinetwork.marketplace.asr.eherkenning.internal;

import jakarta.enterprise.context.ApplicationScoped;

import org.bdinetwork.asr.attribute.AttributeWithEvidence;
import org.bdinetwork.asr.attribute.EvidenceOutcome;
import org.bdinetwork.asr.attribute.InteractiveEvidenceVerificationProvider;
import org.bdinetwork.asr.attribute.entity.LegalEntityIdentifier;
import org.bdinetwork.asr.common.IdentifierUri;
import org.bdinetwork.asr.common.SchemeUri;

/// The NL eHerkenning [InteractiveEvidenceVerificationProvider]: it decides whether a brokered login proved that the
/// acting person may represent the KvK on an Onboarding Request. It lives in the marketplace layer and is reusable
/// across NL consortia.
///
/// @apiNote The step-up round, from broker redirect to written evidence, is described in BDI Core's
///          `bdi-spi-seam-architecture.md` §5.
@ApplicationScoped
public class EHerkenningClaimVerificationProvider
        implements InteractiveEvidenceVerificationProvider<EHerkenningClaims> {

    /// The Validation Source recorded on every claim this provider attests.
    public static final String VALIDATION_SOURCE = "eherkenning";

    /// Default LoA value vocabulary per level: the short forms, the full eIDAS assurance-class URN, and the plain words
    /// `substantial` and `high` that the real eHerkenning connection and the eherkenning-sim realm emit. A deployment
    /// that sets no `eherkenning.token.loa.*` value uses these.
    public static final String DEFAULT_SUBSTANTIAL_LOA = "loa3,EH3,urn:etoegang:core:assurance-class:loa3,substantial";
    public static final String DEFAULT_HIGH_LOA = "loa4,EH4,urn:etoegang:core:assurance-class:loa4,high";

    /// The ISO 6523 scheme that denotes a KvK number. A proven LegalSubjectID is compared only against identifiers
    /// under this scheme.
    public static final SchemeUri KVK_SCHEME = new SchemeUri("urn:iso6523:0106");

    /// Frontend route of the eHerkenning step-up entry page, relative to the frontend's base URL; the service does not
    /// know the frontend origin.
    private static final String START_ROUTE = "/onboarding/eherkenning";

    @Override
    public String validationSource() {
        return VALIDATION_SOURCE;
    }

    @Override
    public String start(AttributeWithEvidence subject) {
        return START_ROUTE;
    }

    /// Classifies one round by comparing the proven KvK against the subject identifier. A round that proved no usable
    /// KvK, or whose subject is not a [LegalEntityIdentifier], is abandoned.
    @Override
    public EvidenceOutcome complete(AttributeWithEvidence subject, EHerkenningClaims claims) {
        if (claims.kvkNumber() == null || claims.kvkNumber().isBlank()) {
            return new EvidenceOutcome.Abandoned();
        }
        if (!(subject instanceof LegalEntityIdentifier identifier)) {
            return new EvidenceOutcome.Abandoned();
        }
        return matches(identifier.identifierUri, claims) ? new EvidenceOutcome.Matched()
                : new EvidenceOutcome.Mismatched();
    }

    /// Returns whether the proven KvK denotes the subject identifier, which must be under the KvK scheme.
    private boolean matches(IdentifierUri subject, EHerkenningClaims claims) {
        return subject.scheme().equals(KVK_SCHEME) && subject.value().equals(claims.kvkNumber());
    }
}
