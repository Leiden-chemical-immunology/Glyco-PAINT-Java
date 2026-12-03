package paint.shared.config.paintconfig;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.GenerateSquaresConfig;
import paint.shared.config.RecordingConfig;
import paint.shared.config.TrackMateConfig;
import paint.shared.utils.PaintLogger;

import java.nio.file.Path;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static paint.shared.constants.PaintStringConstants.MAX_FRAME_GAP;
import static paint.shared.constants.PaintStringConstants.TRACKMATE;

/**
 * Ties the defaults list in {@link DefaultConfigLoader} to the code that reads the
 * configuration, in both directions and for the default values.
 *
 * <p>The defaults list decides which keys exist: it fills in missing keys and it is what a
 * key in a file is checked against. So it must hold exactly the keys the code uses, with the
 * same defaults the code passes when reading. This test fails when that is no longer so.</p>
 *
 * <p>If it fails after a change: a key that the code newly reads must be added to
 * {@code DefaultConfigLoader.buildDefaults()}; a key that nothing reads any more must be
 * removed from it; a key that is deliberately read somewhere else than in the classes used
 * below must be read here as well.</p>
 */
@DisplayName("PaintConfig — the defaults list matches the keys the code uses")
class PaintConfigKeysTest {

    @Test
    @DisplayName("every key in the defaults list is read, with the same default, and no other key is")
    void defaultsListMatchesTheKeysRead(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        PaintConfig.resetKeyTracking();

        // Everything that reads the configuration.
        new TrackMateConfig();
        new GenerateSquaresConfig();
        new RecordingConfig();
        PaintConfig.applyLogLevel();
        PaintLogger.setLevel("INFO");

        assertEquals(Collections.emptySet(), PaintConfig.keyProblems(),
                "a key that is not in the defaults list, or a default that differs from it");
        assertEquals(DefaultConfigLoader.knownKeys(), PaintConfig.keysUsed(),
                "the keys in the defaults list and the keys that were read must be the same");
    }

    @Test
    @DisplayName("reading a key that is not in the defaults list is reported")
    void unknownKeyIsReported(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        PaintConfig.resetKeyTracking();

        PaintConfig.getInt(TRACKMATE, "No Such Key", 1);

        assertFalse(PaintConfig.keyProblems().isEmpty());
    }

    @Test
    @DisplayName("reading a key with another default than the one in the list is reported")
    void differingDefaultIsReported(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        PaintConfig.resetKeyTracking();

        PaintConfig.getInt(TRACKMATE, MAX_FRAME_GAP, 99);

        assertFalse(PaintConfig.keyProblems().isEmpty());
    }

    @Test
    @DisplayName("sections with free keys are not checked")
    void freeSectionsAreNotChecked(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        PaintConfig.resetKeyTracking();

        PaintConfig.setBoolean("Experiments", "221012", true);
        PaintConfig.getString("Single TrackMate Mode", "SelectedExperiment", "");

        assertEquals(Collections.emptySet(), PaintConfig.keyProblems());
    }
}
