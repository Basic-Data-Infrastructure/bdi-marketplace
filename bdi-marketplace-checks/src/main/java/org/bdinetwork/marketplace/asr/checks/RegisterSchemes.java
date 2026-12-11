package org.bdinetwork.marketplace.asr.checks;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.bdinetwork.asr.common.SchemeUri;
import org.bdinetwork.asr.onboarding.ConsumedAttestation;

/// The identifier schemes a register extract is read against, one per country with an online register: KvK in NL and
/// KBO in BE. The register checks read the extract whichever of these a request's country uses.
final class RegisterSchemes {

    private static final List<SchemeUri> SCHEMES = List.of(new SchemeUri("urn:iso6523:0106"),
            new SchemeUri("urn:iso6523:0208"));

    private RegisterSchemes() {
        // Stateless helper: no instances.
    }

    /// Returns whether `scheme` is one of the register schemes.
    static boolean contains(SchemeUri scheme) {
        return SCHEMES.contains(scheme);
    }

    /// Returns one pair per register scheme, each attested `attestationType`.
    static Set<ConsumedAttestation> attested(String attestationType) {
        return SCHEMES.stream().map(scheme -> new ConsumedAttestation(scheme, attestationType))
                .collect(Collectors.toUnmodifiableSet());
    }
}
