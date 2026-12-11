package org.bdinetwork.marketplace.asr.checks;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.bdinetwork.asr.attribute.AttestationSupport;
import org.bdinetwork.asr.attribute.AttestationType;
import org.bdinetwork.asr.attribute.AttestationView;
import org.bdinetwork.asr.attribute.RegisterExtracts;
import org.bdinetwork.asr.attribute.RegisterExtracts.RegisterView;
import org.bdinetwork.asr.common.CompanyNames;
import org.bdinetwork.asr.onboarding.AttestationRead;
import org.bdinetwork.asr.onboarding.CheckFinding;
import org.bdinetwork.asr.onboarding.CheckOutcome;
import org.bdinetwork.asr.onboarding.CheckView;
import org.bdinetwork.asr.onboarding.ConsumedAttestation;
import org.bdinetwork.asr.onboarding.OnboardingCheck;
import org.bdinetwork.marketplace.asr.vies.VatValidations;
import org.jspecify.annotations.Nullable;

/// An [OnboardingCheck] (`register.name-match`) that requires the intake legal name to match a company name in the
/// newest approved register extract on the request's register identifier, or the EU VIES trader name. Returns
/// `SATISFIED` when the normalised intake name equals the register's normalised official name, any of its alternative
/// names, or the trader name of a VIES verdict that is neither rejected nor expired, and `FAILED` when it matches none
/// of them. A request whose extract awaits a verdict or is not yet recorded is `PENDING`, one whose extract is rejected
/// or found no entry `NOT_APPLICABLE`, and one without a legal name `MISSING`.
///
/// @apiNote Names are compared normalised rather than exactly, because the intake value is human-typed while the
///          register value is canonical: `"Enrich now probe B.V."` matches `"Enrich Now Probe BV"`. Alternative names
///          count because a register answer can carry multilingual and typed denominations, so a Walloon company may
///          submit its French name while the register lists the Dutch one first. The VIES trader name provides an
///          additional automated match candidate when tax authorities hold an alternative denomination. A reordered or
///          reworded name is a discrepancy the administrator sees as a checklist item, at the severity the country
///          evaluator assigns.
@Singleton
public class RegisterNameMatchCheck implements OnboardingCheck {

    private final RegisterExtracts registerExtracts;
    private final @Nullable VatValidations vatValidations;

    @Inject
    public RegisterNameMatchCheck(RegisterExtracts registerExtracts, @Nullable VatValidations vatValidations) {
        this.registerExtracts = registerExtracts;
        this.vatValidations = vatValidations;
    }

    public RegisterNameMatchCheck(RegisterExtracts registerExtracts) {
        this(registerExtracts, null);
    }

    @Override
    public String checkId() {
        return "register.name-match";
    }

    /// @implNote The VIES verdict is reported with the register extract whenever the names were compared, whether or
    ///           not its trader name took part.
    @Override
    public CheckFinding evaluate(CheckView request) {
        var extract = EnrichedAttestations.registerExtract(request, AttestationType.PRESENT);
        if (extract.isEmpty()) {
            return CheckFinding.of(CheckOutcome.PENDING, List.of());
        }
        var vies = viesCandidate(request);
        var outcome = EnrichedAttestations.judgeRegisterAnswer(extract.get(), registerExtracts,
                answer -> judge(request, answer, vies.map(ViesCandidate::traderName).orElse(null)));
        var namesCompared = outcome == CheckOutcome.SATISFIED || outcome == CheckOutcome.FAILED;
        var viesReads = namesCompared ? vies.map(candidate -> AttestationRead.of(candidate.verdict())).stream()
                : Stream.<AttestationRead>empty();
        return CheckFinding.of(outcome,
                Stream.concat(Stream.of(AttestationRead.of(extract.get())), viesReads).toList());
    }

    private CheckOutcome judge(CheckView request, RegisterView answer, @Nullable String viesName) {
        var legalName = request.legalName();
        if (legalName == null || legalName.isBlank()) {
            return CheckOutcome.MISSING;
        }
        var intakeName = CompanyNames.of(legalName);
        var candidateNames = Stream.concat(Stream.ofNullable(answer.officialName()),
                answer.alternativeNames().stream());
        if (viesName != null) {
            candidateNames = Stream.concat(candidateNames, Stream.of(viesName));
        }
        var matchesAnyName = candidateNames.anyMatch(intakeName::sameCompanyAs);
        return matchesAnyName ? CheckOutcome.SATISFIED : CheckOutcome.FAILED;
    }

    /// Returns the newest VIES verdict on the request's VAT identifier with its usable trader name; empty when VIES is
    /// not composed or was not consulted.
    private Optional<ViesCandidate> viesCandidate(CheckView request) {
        if (vatValidations == null) {
            return Optional.empty();
        }
        var verdictsOf = vatValidations;
        return EnrichedAttestations.vatValidation(request)
                .map(verdict -> new ViesCandidate(verdict, usableTraderName(verdictsOf, verdict)));
    }

    /// Returns the trader name `verdict` offers as a match candidate: none when the verdict supports nothing, or when
    /// VIES returned no name or a masked one.
    private static @Nullable String usableTraderName(VatValidations verdictsOf, AttestationView verdict) {
        if (verdict.support() == AttestationSupport.Unsupported) {
            return null;
        }
        var name = verdictsOf.verdictOf(verdict.evidence()).traderName();
        return name == null || name.isBlank() || "---".equals(name.trim()) ? null : name;
    }

    /// Reads the register extract's `present` attestation, on whichever register scheme the country uses.
    ///
    /// @implNote The VIES trader name is an optional extra match candidate. It never keeps this check `PENDING` and the
    ///           VIES step cannot settle it, so it is not declared.
    @Override
    public Set<ConsumedAttestation> consumedAttestations() {
        return RegisterSchemes.attested(AttestationType.PRESENT);
    }

    /// The register extract this check reads is evidence an administrator may reject, which takes it out of play.
    @Override
    public boolean restatableByAdmin() {
        return true;
    }

    @Override
    public String defaultMessage() {
        return "Company name matches the register";
    }

    /// The newest VIES verdict on the request, with the trader name it offers as a match candidate, if any.
    private record ViesCandidate(AttestationView verdict, @Nullable String traderName) {
    }
}
