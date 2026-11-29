package paint.shared.config.paintconfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.TrackMateConfig;
import paint.shared.utils.PaintLogger;

import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;

/**
 * Pins that an invalid value in {@code Paint Configuration.json} is reported once per reading
 * of the file, not each time the settings are built.
 *
 * <p>A batch run builds the TrackMate settings once per experiment, and used to build them once
 * more at the end, so the same error appeared several times in one run. The file is read again
 * at the start of each run, so the error must appear again then, once.</p>
 */
@DisplayName("PaintConfig — an invalid value is reported once per reading of the file")
class PaintConfigReportOnceTest {

    private static final String ERROR = "Invalid 'Edge Track Exclusion' value 'Alll'";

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

    private long errorCount() {
        return lines.stream().filter(line -> line.contains(ERROR)).count();
    }

    @Test
    @DisplayName("building the settings several times reports the error once; reading the file again reports it again")
    void reportedOncePerReading(@TempDir Path projectDir) throws IOException {
        Files.write(projectDir.resolve(PAINT_CONFIGURATION_JSON),
                "{ \"TrackMate\": { \"Edge Track Exclusion\": \"Alll\" } }".getBytes(StandardCharsets.UTF_8));

        PaintConfig.reinitialise(projectDir);
        captureLog();
        new TrackMateConfig();      // first experiment
        new TrackMateConfig();      // second experiment
        new TrackMateConfig();      // third experiment
        assertEquals(1, errorCount(), "one reading of the file, one report");

        PaintConfig.reinitialise(projectDir);   // the next run reads the file again
        captureLog();
        new TrackMateConfig();
        new TrackMateConfig();
        assertEquals(1, errorCount(), "the next reading reports it again, once");
    }

    @Test
    @DisplayName("different messages are each reported")
    void differentMessagesAreEachReported(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        captureLog();

        PaintConfig.reportOnce("First problem");
        PaintConfig.reportOnce("Second problem");
        PaintConfig.reportOnce("First problem");

        assertEquals(1, lines.stream().filter(line -> line.contains("First problem")).count());
        assertEquals(1, lines.stream().filter(line -> line.contains("Second problem")).count());
    }
}
