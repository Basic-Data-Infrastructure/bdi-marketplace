package org.bdinetwork.asr.testsupport;

import java.nio.file.Files;
import java.nio.file.Path;

/// The `@basic-data-infrastructure/core-ui` package installed in `bdi-marketplace/node_modules`, where the marketplace tests read
/// Core's portal catalogs.
///
/// Core's catalogs are read from the installed package, never from Core's source: after the repository split, Core is
/// not part of the marketplace repository, only the package is.
public final class CoreUiPackage {

    private static final String INSTALL_DIRECTORY = "bdi-marketplace";

    private CoreUiPackage() {
    }

    /// @param locale a locale tag such as `en-GB`
    /// @return Core's catalog for the locale, `src/i18n/locales/<locale>.json` in the package
    /// @throws IllegalStateException when the package is not installed, naming the command that installs it
    public static Path locale(String locale) {
        return installed().resolve("src/i18n/locales").resolve(locale + ".json");
    }

    private static Path installed() {
        Path installed = ModuleFiles.at("../node_modules/@basic-data-infrastructure/core-ui");
        if (!Files.isDirectory(installed)) {
            throw new IllegalStateException("The @basic-data-infrastructure/core-ui package is not installed at " + installed
                    + "; run npm ci in " + INSTALL_DIRECTORY + " first");
        }
        return installed;
    }
}
