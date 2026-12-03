package paint.shared.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.paintconfig.PaintConfig;
import paint.shared.config.paintconfig.StoredConfig;
import paint.shared.utils.PaintLogger;

import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;
import static paint.shared.constants.PaintStringConstants.GENERATE_SQUARES;
import static paint.shared.constants.PaintStringConstants.MIN_REQUIRED_DENSITY_RATIO;
import static paint.shared.constants.PaintStringConstants.RECORDING;

/**
 * Pins the {@code Recording} section of {@code Paint Configuration.json}: what a recording is
 * expected to be (number of frames, frame interval, pixel size, image size, image file type).
 *
 * <p>The defaults are exactly the values the code used to have as fixed constants, so a
 * project that keeps them computes as before. Unlike the other sections, the {@code Recording}
 * section is never added without the user agreeing, not even to a new file: it states what is
 * assumed about the data. Without anyone to ask, the defaults are used for the run, with a
 * warning, and nothing is written. A value that is not valid refuses the run.</p>
 */
@DisplayName("RecordingConfig — the assumptions about a recording")
class RecordingConfigTest {

    /** The values of the former constants in PaintTiming and PaintGeometry. */
    private static final int    FRAMES         = 2000;
    private static final double FRAME_INTERVAL = 0.05;
    private static final double PIXEL_SIZE     = 0.1603251;
    private static final int    PIXELS         = 512;

    private final List<String> lines = new ArrayList<>();

    @AfterEach
    void detachSink() {
        PaintLogger.clearSink();
    }

    private void captureLog() {
        lines.clear();
        PaintLogger.setSink(new PaintLogger.Sink() {
            @Override public void log(String line, Color color) { lines.add(line); }
            @Override public void print(String text) { }
        });
    }

    private long linesContaining(String text) {
        return lines.stream().filter(line -> line.contains(text)).count();
    }

    private static void writeConfig(Path projectDir, String json) throws IOException {
        Files.write(projectDir.resolve(PAINT_CONFIGURATION_JSON), json.getBytes(StandardCharsets.UTF_8));
    }

    // -------------------------------------------------------------------------
    // Defaults and reading
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("a new project does not get the Recording section until the user agrees; once added, it holds the former constants")
    void newProjectIsAskedFirst(@TempDir Path projectDir) throws IOException {
        PaintConfig.reinitialise(projectDir);

        assertNull(StoredConfig.read(projectDir, RECORDING, "Pixel Size"), "not added to a new file");
        assertEquals(6, RecordingConfig.missingSettings().size(), "all settings are missing");

        RecordingConfig.addMissingSettings();

        assertEquals(FRAMES,         StoredConfig.read(projectDir, RECORDING, "Standard Number of Frames").getAsInt());
        assertEquals(FRAME_INTERVAL, StoredConfig.read(projectDir, RECORDING, "Frame Interval").getAsDouble(), 0);
        assertEquals(PIXEL_SIZE,     StoredConfig.read(projectDir, RECORDING, "Pixel Size").getAsDouble(), 0);
        assertEquals(PIXELS,         StoredConfig.read(projectDir, RECORDING, "Image Width").getAsInt());
        assertEquals(PIXELS,         StoredConfig.read(projectDir, RECORDING, "Image Height").getAsInt());
        assertEquals(".nd2",         StoredConfig.read(projectDir, RECORDING, "Default Image File Type").getAsString());
        assertNull(StoredConfig.read(projectDir, RECORDING, "Override Image File Type"),
                   "Override Image File Type has no default and is never added");
    }

    @Test
    @DisplayName("with the defaults, the derived values equal the former constants exactly")
    void defaultsEqualTheFormerConstants(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        RecordingConfig recording = new RecordingConfig();

        assertEquals(FRAMES,         recording.getStandardNumberOfFrames());
        assertEquals(FRAME_INTERVAL, recording.getFrameInterval(), 0);
        assertEquals(PIXEL_SIZE,     recording.getPixelSize(), 0);
        assertEquals(PIXELS,         recording.getImageWidth());
        assertEquals(PIXELS,         recording.getImageHeight());
        assertEquals(".nd2",         recording.getDefaultImageFileType());
        assertNull(recording.getOverrideImageFileType());

        // Computed in the same order as the constants were, so bit for bit the same.
        double formerFrames = FRAMES;
        assertEquals(formerFrames * FRAME_INTERVAL, recording.getStandardRecordingDuration(), 0);
        assertEquals(PIXEL_SIZE * PIXELS,           recording.getImageWidthMicrons(), 0);
        assertEquals(PIXEL_SIZE * PIXELS,           recording.getImageHeightMicrons(), 0);
    }

    @Test
    @DisplayName("the values are read from the file")
    void valuesAreReadFromTheFile(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"Recording\": { \"Standard Number of Frames\": 1000, \"Frame Interval\": 0.02,"
                + " \"Pixel Size\": 0.1, \"Image Width\": 400, \"Image Height\": 300,"
                + " \"Default Image File Type\": \".nd2\", \"Override Image File Type\": \".tiff\" } }");
        PaintConfig.reinitialise(projectDir);
        RecordingConfig recording = new RecordingConfig();

        assertEquals(1000,    recording.getStandardNumberOfFrames());
        assertEquals(0.02,    recording.getFrameInterval(), 0);
        assertEquals(0.1,     recording.getPixelSize(), 0);
        assertEquals(400,     recording.getImageWidth());
        assertEquals(300,     recording.getImageHeight());
        assertEquals(40.0,    recording.getImageWidthMicrons(), 1e-9);
        assertEquals(30.0,    recording.getImageHeightMicrons(), 1e-9);
        assertEquals(20.0,    recording.getStandardRecordingDuration(), 1e-9);
        assertEquals(".tiff", recording.getOverrideImageFileType());
    }

    @Test
    @DisplayName("the assumptions are summarised in one log line")
    void assumptionsLine(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);

        assertEquals("Assumed: frame interval 0.05 s, standard 2000 frames, pixel size 0.1603251 µm, 512 × 512 pixels",
                     new RecordingConfig().assumptions());
    }

    @Test
    @DisplayName("values that are not valid are each named, and refuse the run")
    void invalidValuesRefuseTheRun(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"Recording\": { \"Standard Number of Frames\": 2000.5, \"Frame Interval\": -0.05,"
                + " \"Pixel Size\": 0, \"Image Width\": \"abc\", \"Image Height\": 0,"
                + " \"Default Image File Type\": \".png\", \"Override Image File Type\": \".nd2\" } }");
        PaintConfig.reinitialise(projectDir);

        List<String> problems = RecordingConfig.findProblems();
        assertEquals(Arrays.asList(
                "Standard Number of Frames is 2000.5; it must be a whole number more than 0.",
                "Frame Interval is -0.05; it must be a number more than 0.",
                "Pixel Size is 0; it must be a number more than 0.",
                "Image Width is abc; it must be a whole number more than 0.",
                "Image Height is 0; it must be a whole number more than 0.",
                "Default Image File Type is .png; it must be .nd2, .tiff or .tif.",
                "Override Image File Type is .nd2; it must be .tiff or .tif."), problems);

        assertEquals("The Recording section of Paint Configuration.json has a value that is not valid:\n"
                             + "Pixel Size is 0; it must be a number more than 0.",
                     RecordingConfig.problemsMessage(Arrays.asList("Pixel Size is 0; it must be a number more than 0.")),
                     "each value on its own line, starting where the first line starts");

        IllegalStateException refused = assertThrows(IllegalStateException.class, RecordingConfig::new);
        for (String problem : problems) {
            assertTrue(refused.getMessage().contains(problem), problem);
        }
    }

    @Test
    @DisplayName("valid values and missing values are not problems")
    void validValuesAreNoProblem(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"Recording\": { \"Standard Number of Frames\": 2000, \"Frame Interval\": 0.05,"
                + " \"Override Image File Type\": \".TIF\" } }");
        PaintConfig.reinitialise(projectDir);

        assertTrue(RecordingConfig.findProblems().isEmpty());
    }

    @Test
    @DisplayName("image file types are accepted in upper and lower case")
    void fileTypesAreCaseInsensitive(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"Recording\": { \"Default Image File Type\": \".ND2\","
                + " \"Override Image File Type\": \".TIF\" } }");
        PaintConfig.reinitialise(projectDir);
        RecordingConfig recording = new RecordingConfig();

        assertEquals(".nd2", recording.getDefaultImageFileType());
        assertEquals(".tif", recording.getOverrideImageFileType());
    }

    // -------------------------------------------------------------------------
    // The recording's own number of frames
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("the recording duration uses the recording's own number of frames")
    void durationUsesTheActualFrames(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        RecordingConfig recording = new RecordingConfig();

        double formerDuration = ((double) FRAMES) * FRAME_INTERVAL;
        assertEquals(formerDuration, recording.recordingDuration(2000), 0,
                     "2000 frames: bit for bit the duration used until now");
        assertEquals(2211 * FRAME_INTERVAL, recording.recordingDuration(2211), 1e-12);
        assertEquals(71   * FRAME_INTERVAL, recording.recordingDuration(71),   1e-12);
    }

    @Test
    @DisplayName("an unknown number of frames (0 or empty) falls back to the standard")
    void unknownFramesUseTheStandard(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        RecordingConfig recording = new RecordingConfig();

        double standard = ((double) FRAMES) * FRAME_INTERVAL;
        assertEquals(standard, recording.recordingDuration(0), 0);
        assertEquals(standard, recording.recordingDuration(Integer.MIN_VALUE), 0,
                     "an empty cell in Recordings.csv is read as Integer.MIN_VALUE");
    }

    @Test
    @DisplayName("a number of frames other than the standard gives a warning; the standard gives none")
    void frameCountWarnings(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        RecordingConfig recording = new RecordingConfig();

        assertNull(recording.frameCountWarning("221012-Exp-1-A1-1", 2000));
        assertEquals("230417-Exp-1-A1-1: 2211 frames, expected 2000 (Standard Number of Frames). "
                             + "Processed; density uses 2211 frames.",
                     recording.frameCountWarning("230417-Exp-1-A1-1", 2211));
        assertEquals("221012-Exp-1-A1-1: number of frames unknown. "
                             + "Density uses 2000 frames (Standard Number of Frames).",
                     recording.frameCountWarning("221012-Exp-1-A1-1", 0));
    }

    // -------------------------------------------------------------------------
    // Old projects: a missing or incomplete Recording section
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("an existing file without a Recording section does not get one silently; other sections do")
    void missingSectionIsNotAddedSilently(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"General\": { \"Log Level\": \"INFO\" } }");
        PaintConfig.reinitialise(projectDir);

        String text = new String(Files.readAllBytes(projectDir.resolve(PAINT_CONFIGURATION_JSON)),
                                 StandardCharsets.UTF_8);
        assertFalse(text.contains("\"Recording\""), "the Recording section must not be added");
        assertNotNull(StoredConfig.read(projectDir, GENERATE_SQUARES, MIN_REQUIRED_DENSITY_RATIO),
                      "other sections are still completed");
    }

    @Test
    @DisplayName("a missing section: all settings are missing, in order, with their defaults")
    void missingSectionListsAllSettings(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"General\": { \"Log Level\": \"INFO\" } }");
        PaintConfig.reinitialise(projectDir);

        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("Standard Number of Frames", "2000");
        expected.put("Frame Interval",            "0.05");
        expected.put("Pixel Size",                "0.1603251");
        expected.put("Image Width",               "512");
        expected.put("Image Height",              "512");
        expected.put("Default Image File Type",   ".nd2");
        assertEquals(new ArrayList<>(expected.entrySet()),
                     new ArrayList<>(RecordingConfig.missingSettings().entrySet()));
        assertEquals("This project's Paint Configuration.json has no Recording section.\n"
                             + "Glyco-PAINT assumes your recordings were made with:\n"
                             + "Standard Number of Frames   2000\n"
                             + "Frame Interval              0.05 s\n"
                             + "Pixel Size                  0.1603251 µm\n"
                             + "Image Width                 512\n"
                             + "Image Height                512\n"
                             + "Default Image File Type     .nd2",
                     RecordingConfig.missingSettingsMessage(RecordingConfig.missingSettings()));
    }

    @Test
    @DisplayName("a partly filled section: only the missing settings are listed")
    void partlyFilledSectionListsOnlyMissing(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"Recording\": { \"Standard Number of Frames\": 2000, \"Frame Interval\": 0.05,"
                + " \"Image Width\": 512, \"Image Height\": 512, \"Default Image File Type\": \".nd2\" } }");
        PaintConfig.reinitialise(projectDir);

        Map<String, String> missing = RecordingConfig.missingSettings();
        assertEquals(1, missing.size());
        assertEquals("0.1603251", missing.get("Pixel Size"));
        assertEquals("This project's Paint Configuration.json has no value for these Recording settings.\n"
                             + "Glyco-PAINT assumes your recordings were made with:\n"
                             + "Pixel Size   0.1603251 µm",
                     RecordingConfig.missingSettingsMessage(missing));
    }

    @Test
    @DisplayName("a complete section: nothing is missing")
    void completeSectionHasNothingMissing(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        assertTrue(RecordingConfig.missingSettings().isEmpty());
    }

    @Test
    @DisplayName("adding the missing settings writes exactly those, and keeps the values already there")
    void addingWritesOnlyTheMissing(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"Recording\": { \"Pixel Size\": 0.16028 } }");
        PaintConfig.reinitialise(projectDir);

        RecordingConfig.addMissingSettings();

        assertEquals(0.16028, StoredConfig.read(projectDir, RECORDING, "Pixel Size").getAsDouble(), 0,
                     "an existing value is kept");
        assertEquals(FRAMES,  StoredConfig.read(projectDir, RECORDING, "Standard Number of Frames").getAsInt());
        assertEquals(".nd2",  StoredConfig.read(projectDir, RECORDING, "Default Image File Type").getAsString());
        assertNull(StoredConfig.read(projectDir, RECORDING, "Override Image File Type"));
        assertTrue(RecordingConfig.missingSettings().isEmpty());
    }

    @Test
    @DisplayName("without anyone to ask: the defaults are used, a warning is given once, nothing is written")
    void headlessUsesDefaultsWarnsAndWritesNothing(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"General\": { \"Log Level\": \"INFO\" } }");
        PaintConfig.reinitialise(projectDir);
        Path configFile = projectDir.resolve(PAINT_CONFIGURATION_JSON);
        byte[] before = Files.readAllBytes(configFile);
        captureLog();

        RecordingConfig recording = new RecordingConfig();
        new RecordingConfig();

        assertEquals(PIXEL_SIZE, recording.getPixelSize(), 0);
        assertEquals(FRAMES,     recording.getStandardNumberOfFrames());
        assertEquals(1, linesContaining("has no Recording section"), "one clear warning per run");
        assertEquals(0, linesContaining("No value for"), "no warning per setting");

        // A later save of something else must not write the assumed values either.
        PaintConfig.setString(GENERATE_SQUARES, "Neighbour Mode", "Strict");
        String text = new String(Files.readAllBytes(configFile), StandardCharsets.UTF_8);
        assertFalse(text.contains("\"Recording\""), "the assumed values must not reach the file");
        assertFalse(Arrays.equals(before, Files.readAllBytes(configFile)), "the other value was saved");
    }

    @Test
    @DisplayName("a user-added Override Image File Type is kept, not marked as not in use, and not backfilled")
    void overrideIsKept(@TempDir Path projectDir) throws IOException {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        PaintConfig.setString(RECORDING, "Override Image File Type", ".tiff");

        PaintConfig.reinitialise(projectDir);

        assertEquals(".tiff", StoredConfig.read(projectDir, RECORDING, "Override Image File Type").getAsString());
        assertNull(StoredConfig.read(projectDir, RECORDING, "Override Image File Type-not-in-use"));
        assertEquals(".tiff", new RecordingConfig().getOverrideImageFileType());
    }

    @Test
    @DisplayName("reading a Recording setting does not write it to the file")
    void readingDoesNotWrite(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"General\": { \"Log Level\": \"INFO\" } }");
        PaintConfig.reinitialise(projectDir);
        byte[] before = Files.readAllBytes(projectDir.resolve(PAINT_CONFIGURATION_JSON));

        new RecordingConfig();

        assertArrayEquals(before, Files.readAllBytes(projectDir.resolve(PAINT_CONFIGURATION_JSON)));
    }
}
