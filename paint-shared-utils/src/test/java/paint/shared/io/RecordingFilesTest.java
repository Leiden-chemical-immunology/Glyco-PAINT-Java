package paint.shared.io;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.RecordingConfig;
import paint.shared.config.paintconfig.PaintConfig;
import paint.shared.objects.ExperimentInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintStringConstants.DEFAULT_IMAGE_FILE_TYPE;
import static paint.shared.constants.PaintStringConstants.OVERRIDE_IMAGE_FILE_TYPE;
import static paint.shared.constants.PaintStringConstants.RECORDING;

/**
 * Pins which image file belongs to a recording, row by row of the table in part 4 of
 * {@code doc/Analysis - Recording Assumptions and TIFF Input 2026-12.md}.
 * <ul>
 *   <li>What {@code Experiment Info.csv} states explicitly wins: a name with an extension is read
 *       as exactly that file.</li>
 *   <li>Otherwise, with an {@code Override Image File Type} ({@code .tiff} or {@code .tif}, either
 *       accepting both), a TIFF is read when there is one; else the {@code Default Image File
 *       Type}. Without an override, only the default is looked at.</li>
 *   <li>The same for the brightfield ({@code -BF}, {@code -BF1}, {@code -BF2}).</li>
 * </ul>
 * Runs on files in a temporary folder, because the choice depends on which files exist.
 */
@DisplayName("RecordingFiles — the image file of a recording")
class RecordingFilesTest {

    @TempDir Path projectDir;
    @TempDir Path images;

    private RecordingConfig config(String override) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        if (override != null) {
            PaintConfig.setString(RECORDING, OVERRIDE_IMAGE_FILE_TYPE, override);
        }
        return new RecordingConfig();
    }

    private void files(String... names) throws IOException {
        for (String name : names) {
            Files.createFile(images.resolve(name));
        }
    }

    private static ExperimentInfo named(String name) {
        ExperimentInfo info = new ExperimentInfo();
        info.setRecordingName(name);
        return info;
    }

    private RecordingFiles.Choice recording(String name, RecordingConfig config) {
        return RecordingFiles.recording(images, named(name), config);
    }

    // --- without an override: only the Default Image File Type ----------------------------

    @Test
    @DisplayName("no override: the .nd2, also when a TIFF is there (not looked at)")
    void noOverride() throws IOException {
        files("X.nd2", "X.tiff");
        RecordingFiles.Choice choice = recording("X", config(null));

        assertEquals(images.resolve("X.nd2"), choice.file());
        assertEquals("X: read X.nd2 (Default Image File Type)", choice.logLine());
        assertTrue(choice.warnings().isEmpty());
    }

    @Test
    @DisplayName("no override, nothing there: the expected .nd2 is named, and it does not exist")
    void noOverrideNothingThere() {
        RecordingFiles.Choice choice = recording("X", config(null));
        assertEquals(images.resolve("X.nd2"), choice.file());
        assertTrue(Files.notExists(choice.file()));
    }

    @Test
    @DisplayName("another Default Image File Type is used as the default")
    void otherDefault() throws IOException {
        files("X.tif");
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        PaintConfig.setString(RECORDING, DEFAULT_IMAGE_FILE_TYPE, ".tif");

        assertEquals(images.resolve("X.tif"), recording("X", new RecordingConfig()).file());
    }

    // --- with an override -------------------------------------------------------------------

    @Test
    @DisplayName("override, only the .nd2 there: the .nd2")
    void overrideOnlyNd2() throws IOException {
        files("X.nd2");
        RecordingFiles.Choice choice = recording("X", config(".tiff"));
        assertEquals(images.resolve("X.nd2"), choice.file());
        assertTrue(choice.warnings().isEmpty());
    }

    @Test
    @DisplayName("override .tiff or .tif: X.tiff and X.tif are both found, whichever is set")
    void eitherOverrideFindsBoth() throws IOException {
        files("A.tiff", "B.tif");
        for (String override : new String[]{".tiff", ".tif"}) {
            RecordingConfig config = config(override);
            assertEquals(images.resolve("A.tiff"), recording("A", config).file(), override);
            assertEquals(images.resolve("B.tif"),  recording("B", config).file(), override);
            assertEquals("B: read B.tif (Override Image File Type)", recording("B", config).logLine());
        }
    }

    @Test
    @DisplayName("override, X.tiff and X.tif both there: X.tiff, with a warning naming the ignored X.tif")
    void bothTiffs() throws IOException {
        files("X.tiff", "X.tif");
        RecordingFiles.Choice choice = recording("X", config(".tif"));

        assertEquals(images.resolve("X.tiff"), choice.file());
        assertEquals(List.of("X: both X.tiff and X.tif found; read X.tiff, ignored X.tif."), choice.warnings());
    }

    @Test
    @DisplayName("override, TIFF and .nd2 both there: the TIFF, with a warning naming the ignored .nd2")
    void tiffAndNd2() throws IOException {
        files("X.tiff", "X.nd2");
        RecordingFiles.Choice choice = recording("X", config(".tiff"));

        assertEquals(images.resolve("X.tiff"), choice.file());
        assertEquals(List.of("X: both X.tiff and X.nd2 found; read X.tiff, ignored X.nd2."), choice.warnings());
    }

    // --- an extension in Experiment Info.csv ------------------------------------------------

    @Test
    @DisplayName("an extension in Experiment Info.csv: exactly that file, even with an override and a TIFF there")
    void explicitExtension() throws IOException {
        files("X.nd2", "X.tiff");
        RecordingFiles.Choice choice = recording("X.nd2", config(".tiff"));

        assertEquals(images.resolve("X.nd2"), choice.file());
        assertEquals("X: read X.nd2 (extension given in Experiment Info.csv)", choice.logLine());
        assertTrue(choice.warnings().isEmpty());
    }

    @Test
    @DisplayName("a dot that is not an image file extension: the normal lookup")
    void dotInName() throws IOException {
        files("A-10.5nM-001.nd2");
        assertEquals(images.resolve("A-10.5nM-001.nd2"), recording("A-10.5nM-001", config(null)).file());
    }

    @Test
    @DisplayName("by name only (the Viewer): the same lookup")
    void byName() throws IOException {
        files("X.tif");
        assertEquals(images.resolve("X.tif"), RecordingFiles.recording(images, "X", config(".tiff")).file());
    }

    // --- brightfield --------------------------------------------------------------------------

    @Test
    @DisplayName("brightfield, no override: -BF, -BF1, -BF2 with .nd2, the first that exists")
    void brightfieldNd2() throws IOException {
        files("X-BF1.nd2", "X-BF2.nd2");
        RecordingFiles.Choice choice = RecordingFiles.brightfield(images, named("X"), config(null));

        assertEquals(images.resolve("X-BF1.nd2"), choice.file());
        assertEquals("X: read brightfield X-BF1.nd2 (Default Image File Type)", choice.logLine());
    }

    @Test
    @DisplayName("brightfield, override: a TIFF brightfield first, else the .nd2 one")
    void brightfieldOverride() throws IOException {
        files("X-BF.nd2", "X-BF2.tif", "Y-BF.nd2");
        RecordingConfig config = config(".tiff");

        RecordingFiles.Choice x = RecordingFiles.brightfield(images, named("X"), config);
        assertEquals(images.resolve("X-BF2.tif"), x.file());
        assertEquals(List.of("X: both X-BF2.tif and X-BF.nd2 found; read X-BF2.tif, ignored X-BF.nd2."), x.warnings());

        assertEquals(images.resolve("Y-BF.nd2"), RecordingFiles.brightfield(images, named("Y"), config).file());
    }

    @Test
    @DisplayName("brightfield with an extension in Experiment Info.csv: the same extension")
    void brightfieldExplicit() throws IOException {
        files("X-BF.nd2", "X-BF.tiff");
        assertEquals(images.resolve("X-BF.nd2"),
                     RecordingFiles.brightfield(images, named("X.nd2"), config(".tiff")).file());
    }

    @Test
    @DisplayName("no brightfield: no file")
    void noBrightfield() {
        assertNull(RecordingFiles.brightfield(images, named("X"), config(".tiff")).file());
    }
}
