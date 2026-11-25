package paint.shared.config.paintconfig;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.EdgeTrackExclusion;
import paint.shared.config.TrackMateConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;

/**
 * Pins how {@code Edge Track Exclusion} is read: the default, the three values, an invalid
 * value, and the conversion of the former boolean {@code Exclude Edge Tracks}.
 *
 * <p>Runs against an isolated {@code @TempDir}, so no real user configuration is touched.</p>
 */
@DisplayName("PaintConfig — Edge Track Exclusion")
class PaintConfigEdgeTrackExclusionTest {

    private static EdgeTrackExclusion modeFor(Path projectDir, String trackMateSection) throws IOException {
        Files.write(projectDir.resolve(PAINT_CONFIGURATION_JSON),
                ("{ \"TrackMate\": { " + trackMateSection + " } }").getBytes(StandardCharsets.UTF_8));
        PaintConfig.reinitialise(projectDir);
        return new TrackMateConfig().getEdgeTrackExclusion();
    }

    private static String fileIn(Path projectDir) throws IOException {
        return new String(Files.readAllBytes(projectDir.resolve(PAINT_CONFIGURATION_JSON)), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("a missing key gives None, and None is written to the file")
    void missingKeyGivesNone(@TempDir Path projectDir) throws IOException {
        assertEquals(EdgeTrackExclusion.NONE, modeFor(projectDir, ""));
        assertTrue(fileIn(projectDir).contains("\"Edge Track Exclusion\": \"None\""));
    }

    @Test
    @DisplayName("each of the three values is read")
    void threeValuesAreRead(@TempDir Path projectDir) throws IOException {
        assertEquals(EdgeTrackExclusion.NONE,
                modeFor(projectDir, "\"Edge Track Exclusion\": \"None\""));
        assertEquals(EdgeTrackExclusion.ALL,
                modeFor(projectDir, "\"Edge Track Exclusion\": \"All\""));
        assertEquals(EdgeTrackExclusion.ALL_EXCEPT_FULL_LENGTH,
                modeFor(projectDir, "\"Edge Track Exclusion\": \"All Except Full Length\""));
    }

    @Test
    @DisplayName("an invalid value gives None")
    void invalidValueGivesNone(@TempDir Path projectDir) throws IOException {
        assertEquals(EdgeTrackExclusion.NONE,
                modeFor(projectDir, "\"Edge Track Exclusion\": \"Sometimes\""));
    }

    @Test
    @DisplayName("the former 'Exclude Edge Tracks': true becomes All, and the old key is removed")
    void legacyTrueBecomesAll(@TempDir Path projectDir) throws IOException {
        assertEquals(EdgeTrackExclusion.ALL, modeFor(projectDir, "\"Exclude Edge Tracks\": true"));
        assertTrue(fileIn(projectDir).contains("\"Edge Track Exclusion\": \"All\""));
        assertFalse(fileIn(projectDir).contains("Exclude Edge Tracks"));
    }

    @Test
    @DisplayName("the former 'Exclude Edge Tracks': false becomes None, and the old key is removed")
    void legacyFalseBecomesNone(@TempDir Path projectDir) throws IOException {
        assertEquals(EdgeTrackExclusion.NONE, modeFor(projectDir, "\"Exclude Edge Tracks\": false"));
        assertTrue(fileIn(projectDir).contains("\"Edge Track Exclusion\": \"None\""));
        assertFalse(fileIn(projectDir).contains("Exclude Edge Tracks"));
    }
}
