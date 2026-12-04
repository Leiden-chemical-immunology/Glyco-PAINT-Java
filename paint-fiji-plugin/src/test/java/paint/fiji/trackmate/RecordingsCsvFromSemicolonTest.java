package paint.fiji.trackmate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.RecordingConfig;
import paint.shared.config.paintconfig.PaintConfig;
import paint.shared.utils.PaintLogger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintFileNames.EXPERIMENT_INFO_CSV;
import static paint.shared.constants.PaintFileNames.RECORDINGS_CSV;

/**
 * Pins that a TrackMate run on an {@code Experiment Info.csv} saved by a Dutch Excel (semicolons,
 * decimal commas) writes its {@code Recordings.csv} in the app's own format, commas and points, so
 * that Generate Squares and R can read it. Runs with all recordings switched off, so TrackMate
 * itself does not run.
 */
@DisplayName("Recordings.csv from a semicolon Experiment Info.csv — commas and points")
class RecordingsCsvFromSemicolonTest {

    @AfterEach
    void closeLogger() {
        PaintLogger.close();
    }

    @Test
    @DisplayName("Concentration 0,5 and Threshold 7,5 are written as 0.5 and 7.5, with commas between the columns")
    void appFormat(@TempDir Path projectDir) throws IOException {
        Path experimentDir = Files.createDirectories(projectDir.resolve("230412"));
        Files.write(experimentDir.resolve(EXPERIMENT_INFO_CSV), (
                "Experiment Name;Recording Name;Condition Number;Replicate Number;Probe Name;Probe Type;"
                        + "Cell Type;Adjuvant;Concentration;Process Flag;Threshold\n"
                        + "230412;230412-Exp-1-A1-1;1;1;2,3SL;Simple;CHO;No;0,5;FALSE;7,5\n").getBytes(StandardCharsets.UTF_8));
        PaintLogger.initialise(projectDir, "test");
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();

        RunTrackMateOnExperiment.runTrackMateOnExperiment(experimentDir, projectDir.resolve("images"), null);

        String recordings = new String(Files.readAllBytes(experimentDir.resolve(RECORDINGS_CSV)), StandardCharsets.UTF_8);
        assertTrue(recordings.startsWith("Experiment Name,Recording Name,"), recordings);
        assertTrue(recordings.contains("230412,230412-Exp-1-A1-1,1,1,\"2,3SL\",Simple,CHO,No,0.5,FALSE,7.5,"), recordings);
    }
}
