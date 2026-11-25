package paint.shared.config.paintconfig;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;

/**
 * Pins the marking of keys and sections that are not in use: they get {@code -not-in-use}
 * appended to their name, keep their value and place, and are marked only once.
 *
 * <p>Runs against an isolated {@code @TempDir}, so no real user configuration is touched.</p>
 */
@DisplayName("PaintConfig — keys and sections that are not in use are marked")
class PaintConfigNotInUseTest {

    private static JsonObject loadAndRead(Path projectDir, String json) throws IOException {
        Files.write(projectDir.resolve(PAINT_CONFIGURATION_JSON), json.getBytes(StandardCharsets.UTF_8));
        PaintConfig.reinitialise(projectDir);
        return read(projectDir);
    }

    private static JsonObject read(Path projectDir) throws IOException {
        String text = new String(Files.readAllBytes(projectDir.resolve(PAINT_CONFIGURATION_JSON)),
                                 StandardCharsets.UTF_8);
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    @DisplayName("an unused key is renamed, keeps its value and its place")
    void unusedKeyIsMarked(@TempDir Path projectDir) throws IOException {
        JsonObject file = loadAndRead(projectDir,
                "{ \"Generate Squares\": { \"Min Tracks to Calculate\": 7, \"Min Track Duration\": 3,"
                        + " \"Neighbour Mode\": \"Strict\" } }");

        JsonObject squares = file.getAsJsonObject("Generate Squares");
        assertFalse(squares.has("Min Track Duration"));
        assertEquals(3, squares.get("Min Track Duration-not-in-use").getAsInt());
        assertEquals(7, squares.get("Min Tracks to Calculate").getAsInt(), "a key in use is untouched");

        List<String> order = new ArrayList<>(squares.keySet());
        assertEquals(1, order.indexOf("Min Track Duration-not-in-use"), "the key stays where it was");
    }

    @Test
    @DisplayName("an unused section is renamed as a whole, its contents untouched")
    void unusedSectionIsMarked(@TempDir Path projectDir) throws IOException {
        JsonObject file = loadAndRead(projectDir,
                "{ \"Debug\": { \"Some Flag\": true }, \"TrackMate\": { \"RADIUS\": 0.7 } }");

        assertFalse(file.has("Debug"));
        assertTrue(file.getAsJsonObject("Debug-not-in-use").get("Some Flag").getAsBoolean());
        assertEquals(0.7, file.getAsJsonObject("TrackMate").get("RADIUS").getAsDouble(), 1e-9);
    }

    @Test
    @DisplayName("sections with free keys are left alone")
    void freeSectionsAreLeftAlone(@TempDir Path projectDir) throws IOException {
        JsonObject file = loadAndRead(projectDir,
                "{ \"Experiments\": { \"221012\": true },"
                        + " \"Single TrackMate Mode\": { \"SelectedExperiment\": \"221012\" } }");

        assertTrue(file.getAsJsonObject("Experiments").get("221012").getAsBoolean());
        assertEquals("221012",
                file.getAsJsonObject("Single TrackMate Mode").get("SelectedExperiment").getAsString());
    }

    @Test
    @DisplayName("what is already marked is not marked again")
    void markedOnce(@TempDir Path projectDir) throws IOException {
        loadAndRead(projectDir, "{ \"Debug\": { }, \"TrackMate\": { \"Old Key\": 1 } }");

        PaintConfig.reinitialise(projectDir);   // a second load of the file as it now is
        JsonObject file = read(projectDir);

        assertTrue(file.has("Debug-not-in-use"));
        assertFalse(file.has("Debug-not-in-use-not-in-use"));
        assertTrue(file.getAsJsonObject("TrackMate").has("Old Key-not-in-use"));
        assertFalse(file.getAsJsonObject("TrackMate").has("Old Key-not-in-use-not-in-use"));
    }

    @Test
    @DisplayName("a replaced key is converted, not marked")
    void legacyKeyIsConvertedNotMarked(@TempDir Path projectDir) throws IOException {
        JsonObject file = loadAndRead(projectDir, "{ \"TrackMate\": { \"Exclude Edge Tracks\": true } }");

        JsonObject trackMate = file.getAsJsonObject("TrackMate");
        assertEquals("All", trackMate.get("Edge Track Exclusion").getAsString());
        assertFalse(trackMate.has("Exclude Edge Tracks-not-in-use"));
    }

    @Test
    @DisplayName("a mistyped key is marked, and the real key gets its default")
    void mistypedKeyIsMarked(@TempDir Path projectDir) throws IOException {
        JsonObject file = loadAndRead(projectDir, "{ \"TrackMate\": { \"Edge Track Exclusionn\": \"All\" } }");

        JsonObject trackMate = file.getAsJsonObject("TrackMate");
        assertEquals("All",  trackMate.get("Edge Track Exclusionn-not-in-use").getAsString());
        assertEquals("None", trackMate.get("Edge Track Exclusion").getAsString());
    }
}
