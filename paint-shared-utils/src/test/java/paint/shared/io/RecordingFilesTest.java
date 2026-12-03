package paint.shared.io;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.RecordingConfig;
import paint.shared.config.paintconfig.PaintConfig;
import paint.shared.objects.ExperimentInfo;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static paint.shared.constants.PaintStringConstants.DEFAULT_IMAGE_FILE_TYPE;
import static paint.shared.constants.PaintStringConstants.RECORDING;

/**
 * Pins which image file belongs to a recording: what {@code Experiment Info.csv} states
 * explicitly wins, otherwise the {@code Recording} section decides. A name with an extension is
 * read as exactly that file, and its brightfield with the same extension; a name without one gets
 * the {@code Default Image File Type}. This replaces the {@code + ".nd2"} that was appended in
 * four places, which made a name that already had {@code .nd2} look for {@code ….nd2.nd2}.
 */
@DisplayName("RecordingFiles — the image file of a recording")
class RecordingFilesTest {

    private final Path images = Path.of("/images/221012");
    private RecordingConfig config;

    @BeforeEach
    void defaults(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        config = new RecordingConfig();
    }

    private static ExperimentInfo named(String name) {
        ExperimentInfo info = new ExperimentInfo();
        info.setRecordingName(name);
        return info;
    }

    @Test
    @DisplayName("no extension: the Default Image File Type")
    void defaultType() {
        assertEquals(images.resolve("221012-Exp-1-A1-1.nd2"),
                     RecordingFiles.recordingFile(images, named("221012-Exp-1-A1-1"), config));
    }

    @Test
    @DisplayName("an extension in Experiment Info.csv: exactly that file, not ….nd2.nd2")
    void explicitExtension() {
        assertEquals(images.resolve("221012-Exp-1-A1-1.nd2"),
                     RecordingFiles.recordingFile(images, named("221012-Exp-1-A1-1.nd2"), config));
    }

    @Test
    @DisplayName("an explicit extension wins over the Default Image File Type")
    void explicitWinsOverDefault(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        PaintConfig.setString(RECORDING, DEFAULT_IMAGE_FILE_TYPE, ".tiff");
        RecordingConfig tiff = new RecordingConfig();

        assertEquals(images.resolve("X.nd2"),  RecordingFiles.recordingFile(images, named("X.nd2"), tiff));
        assertEquals(images.resolve("X.tiff"), RecordingFiles.recordingFile(images, named("X"), tiff));
    }

    @Test
    @DisplayName("a dot that is not an image file extension: the Default Image File Type is added")
    void dotInName() {
        assertEquals(images.resolve("A-10.5nM-001.nd2"),
                     RecordingFiles.recordingFile(images, named("A-10.5nM-001"), config));
    }

    @Test
    @DisplayName("the brightfield candidates have the same extension as the recording")
    void brightfieldCandidates() {
        assertEquals(List.of(images.resolve("X-BF.nd2"), images.resolve("X-BF1.nd2"), images.resolve("X-BF2.nd2")),
                     RecordingFiles.brightfieldCandidates(images, named("X"), config));
        assertEquals(List.of(images.resolve("X-BF.TIF"), images.resolve("X-BF1.TIF"), images.resolve("X-BF2.TIF")),
                     RecordingFiles.brightfieldCandidates(images, named("X.TIF"), config));
    }

    @Test
    @DisplayName("the reason for the file, for the log")
    void reason() {
        assertEquals("extension given in Experiment Info.csv", RecordingFiles.reason(named("X.nd2")));
        assertEquals("Default Image File Type", RecordingFiles.reason(named("X")));
    }
}
