package org.bdinetwork.marketplace.asr.checks;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.bdinetwork.asr.attribute.AttestationView;
import org.bdinetwork.asr.attribute.IdentifierView;
import org.bdinetwork.asr.onboarding.AttestationRead;
import org.bdinetwork.asr.onboarding.CheckFinding;

/// The attestation read every [org.bdinetwork.asr.onboarding.OnboardingCheck] in this package reads through: the live
/// attestations a [org.bdinetwork.asr.onboarding.CheckView] carries, each with its support, in one stable order.
///
/// @apiNote Shared so that "in a stable order" is stated once and two checks cannot drift apart on it. The view already
///          left out every attestation whose evidence is soft-deleted or superseded.
final class AttestationReads {

    private AttestationReads() {
        // Stateless helper: no instances.
    }

    /// Returns the attestations in `attestations` that `reads` selects, as the reads a finding carries, oldest evidence
    /// first with ties broken by evidence id and then Attestation Type.
    static List<AttestationRead> liveOf(Stream<AttestationView> attestations, Predicate<AttestationView> reads) {
        return live(attestations, reads).stream().map(AttestationRead::of).toList();
    }

    /// Returns the same attestations as [#liveOf], in the same order, still as views so that a check can reach the
    /// evidence behind each.
    ///
    /// @apiNote `createdAt` is a `@CreationTimestamp` Hibernate assigns on flush, so a row created earlier in the same
    ///          persistence context sorts through a null key; nulls sort last rather than throwing.
    static List<AttestationView> live(Stream<AttestationView> attestations, Predicate<AttestationView> reads) {
        return attestations.filter(reads)
                .sorted(Comparator
                        .comparing((AttestationView attestation) -> attestation.evidence().createdAt(),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(attestation -> attestation.evidence().id(),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(AttestationView::attestationType))
                .toList();
    }

    /// Returns every attestation of `identifiers`.
    static Stream<AttestationView> on(Collection<IdentifierView> identifiers) {
        return identifiers.stream().flatMap(identifier -> identifier.attestations().stream());
    }

    /// Returns the attestations `finding` declares, empty for a finding that read none.
    static List<AttestationRead> declaredBy(CheckFinding finding) {
        var declared = finding.attestations();
        return declared == null ? List.of() : declared;
    }

    /// Returns a selector of the attestations of `attestationType` whose evidence is of `evidenceType`.
    static Predicate<AttestationView> of(String evidenceType, String attestationType) {
        return attestation -> evidenceType.equals(attestation.evidence().type())
                && attestationType.equals(attestation.attestationType());
    }

    /// Returns a selector of every attestation, whatever its Attestation Type, whose evidence is of `evidenceType`.
    static Predicate<AttestationView> ofEvidenceType(String evidenceType) {
        return attestation -> evidenceType.equals(attestation.evidence().type());
    }
}
