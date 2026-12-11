package org.bdinetwork.asr.docs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.bdinetwork.asr.testsupport.ModuleFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

/// Keeps `bdi-marketplace/docs/arc42/05-building-blocks/marketplace-catalogue.md` — the menu of checks and enrichment
/// steps offered to other associations — in step with the marketplace module source roots. A check or enrichment step
/// that ships without a menu entry fails here, naming the class.
///
/// @apiNote The implementation list is read from the source tree, not typed here, so a class nobody wrote down is still
///          caught. A check must appear under its class name and its `checkId()`; a step under its class name. The
///          abstract `IdentifierSchemeVerifiedCheck` base is not a menu item; its concrete subclasses are.
class MarketplaceCatalogueCoverageTest {

    private static final List<Path> MARKETPLACE_SOURCE_ROOTS = List.of(
            ModuleFiles.at(
                    "../bdi-marketplace-kvk/src/main/java/org/bdinetwork/marketplace/asr/onboarding/kvk"),
            ModuleFiles.at(
                    "../bdi-marketplace-kbo/src/main/java/org/bdinetwork/marketplace/asr/onboarding/kbo"),
            ModuleFiles.at(
                    "../bdi-marketplace-gleif/src/main/java/org/bdinetwork/marketplace/asr/onboarding/gleif"),
            ModuleFiles.at("../bdi-marketplace-vies/src/main/java/org/bdinetwork/marketplace/asr/vies"),
            ModuleFiles.at(
                    "../bdi-marketplace-eherkenning/src/main/java/org/bdinetwork/marketplace/asr/eherkenning"),
            ModuleFiles.at(
                    "../bdi-marketplace-document/src/main/java/org/bdinetwork/marketplace/asr/document"),
            ModuleFiles
                    .at("../bdi-marketplace-email/src/main/java/org/bdinetwork/marketplace/asr/email"),
            ModuleFiles.at("src/main/java/org/bdinetwork/marketplace/asr/checks"),
            ModuleFiles.at("src/main/java/org/bdinetwork/marketplace/asr/onboarding"));
    /// Composed from segments: the path is relative to this module, not to the repository root the document-link scan
    /// resolves written paths against.
    private static final Path CATALOGUE = ModuleFiles.at("../docs").resolve("arc42").resolve("05-building-blocks")
            .resolve("marketplace-catalogue.md");

    private static final Pattern CHECK_CLASS = Pattern.compile(
            "public\\s+(?:final\\s+)?class\\s+(\\w+)\\s+(?:implements\\s+OnboardingCheck|extends\\s+IdentifierSchemeVerifiedCheck)\\b");
    private static final Pattern STEP_CLASS = Pattern
            .compile("public\\s+(?:final\\s+)?class\\s+(\\w+)\\s+implements\\s+EnrichmentStep\\b");
    private static final Pattern CHECK_ID = Pattern.compile("checkId\\(\\)\\s*\\{\\s*return\\s+\"([^\"]+)\"");
    /// A check id held in a shared constant: `checkId()` returns `Owner.NAME`, declared as `NAME = "id"`.
    private static final Pattern CHECK_ID_CONSTANT = Pattern
            .compile("checkId\\(\\)\\s*\\{\\s*return\\s+(?:\\w+\\.)?(\\w+)\\s*;");

    @Test
    void theSourceTreeYieldsChecksAndSteps() {
        assertThat(checks()).as("concrete OnboardingCheck classes found under %s", MARKETPLACE_SOURCE_ROOTS)
                .hasSizeGreaterThan(10);
        assertThat(steps()).as("concrete EnrichmentStep classes found under %s", MARKETPLACE_SOURCE_ROOTS)
                .hasSizeGreaterThan(3);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("checks")
    void everyCheckIsOnTheMenu(Entry check) {
        var catalogue = read(CATALOGUE);
        assertThat(catalogue).as("the marketplace catalogue names check class %s", check.className())
                .contains(check.className());
        assertThat(catalogue).as("the marketplace catalogue names checkId `%s` of %s", check.checkId(),
                check.className()).contains("`" + check.checkId() + "`");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("steps")
    void everyEnrichmentStepIsOnTheMenu(Entry step) {
        assertThat(read(CATALOGUE)).as("the marketplace catalogue names enrichment step %s", step.className())
                .contains(step.className());
    }

    record Entry(String className, String checkId) {
        @Override
        public String toString() {
            return className;
        }
    }

    static List<Entry> checks() {
        return entries(CHECK_CLASS);
    }

    static List<Entry> steps() {
        return entries(STEP_CLASS);
    }

    private static List<Entry> entries(Pattern declaration) {
        return sources().stream().flatMap(source -> {
            var declared = declaration.matcher(source);
            if (!declared.find()) {
                return Stream.empty();
            }
            var id = CHECK_ID.matcher(source);
            var constant = CHECK_ID_CONSTANT.matcher(source);
            var checkId = id.find() ? id.group(1) : constant.find() ? constantValue(constant.group(1)) : "";
            return Stream.of(new Entry(declared.group(1), checkId));
        }).toList();
    }

    private static String constantValue(String name) {
        var declaration = Pattern.compile("\\b" + name + "\\s*=\\s*\"([^\"]+)\"");
        var values = sources().stream().map(declaration::matcher).filter(Matcher::find).map(m -> m.group(1))
                .distinct().toList();
        if (values.size() > 1) {
            throw new IllegalStateException("Constant " + name + " is declared with different values: " + values);
        }
        return values.isEmpty() ? "" : values.get(0);
    }

    private static List<String> sources() {
        var sources = new java.util.ArrayList<Path>();
        for (Path root : MARKETPLACE_SOURCE_ROOTS) {
            try (var files = Files.walk(root)) {
                sources.addAll(files.filter(path -> path.toString().endsWith(".java")).toList());
            } catch (IOException e) {
                throw new UncheckedIOException("Could not walk marketplace source root " + root, e);
            }
        }
        return sources.stream().map(MarketplaceCatalogueCoverageTest::read).toList();
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
