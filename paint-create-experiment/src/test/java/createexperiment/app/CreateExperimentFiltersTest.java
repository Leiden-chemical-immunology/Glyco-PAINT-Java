package createexperiment.app;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the preset filters of Create Experiment: they list recordings as .nd2, .tiff and .tif
 * files alike, and not the brightfield images. The "Exp" preset used to require exactly one digit
 * before "-Exp", so it matched no real name.
 */
@DisplayName("Create Experiment — the preset filters")
class CreateExperimentFiltersTest {

    private static boolean matches(int preset, String name) {
        return Pattern.compile(CreateExperimentUI.DEFAULT_REGEXES[preset]).matcher(name).matches();
    }

    @Test
    @DisplayName("the Exp preset: real names, as .nd2, .tiff and .tif; no brightfield")
    void expPreset() {
        assertTrue(matches(1, "221012-Exp-1-A1-1.nd2"));
        assertTrue(matches(1, "221012-Exp-1-A1-1.tiff"));
        assertTrue(matches(1, "221012-Exp-1-A1-1.TIF"));
        assertFalse(matches(1, "221012-Exp-1-A1-1-BF1.nd2"));
        assertFalse(matches(1, "221012-Exp-1-A1-1.jpg"));
    }

    @Test
    @DisplayName("the no-brightfield preset: any recording as .nd2, .tiff or .tif, no brightfield")
    void noBrightfieldPreset() {
        assertTrue(matches(2, "FlatFieldcorrected_20261124-A1-SE-2,3SL-10nM-001.tif"));
        assertTrue(matches(2, "20261124-A1-SE-2,3SL-10nM-001.nd2"));
        assertFalse(matches(2, "221012-Exp-1-A1-1-BF.tiff"));
        assertFalse(matches(2, "notes.txt"));
    }
}
