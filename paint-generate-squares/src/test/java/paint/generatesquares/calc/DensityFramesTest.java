package paint.generatesquares.calc;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.GenerateSquaresConfig;
import paint.shared.config.RecordingConfig;
import paint.shared.config.paintconfig.PaintConfig;
import paint.shared.io.ExperimentDataLoader;
import paint.shared.objects.Experiment;
import paint.shared.objects.Recording;
import paint.shared.objects.Square;
import paint.shared.utils.PaintLogger;

import java.awt.Color;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintStringConstants.BACKGROUND_PLOTS;
import static paint.shared.constants.PaintStringConstants.GENERATE_SQUARES;
import static paint.shared.constants.PaintStringConstants.TAU_FITTING_PLOTS;

/**
 * Pins that density is computed with the recording's own number of frames, not with the
 * standard: a recording of 2211 frames lasts 2211 × 0.05 s, so its densities are 2000/2211 of
 * what a 2000-frame recording with the same tracks gives. Before, every recording was taken to
 * last 2000 frames, and such a recording came out about 10.5 % too dense.
 *
 * <p>Runs the real computation on a recording of the reference project, once as recorded
 * (2000 frames) and once with its number of frames set to 2211; nothing else differs.</p>
 */
@DisplayName("Density — computed with the recording's own number of frames")
class DensityFramesTest {

    private final List<String> lines = new ArrayList<>();

    @AfterEach
    void detach() {
        PaintLogger.clearSink();
        PaintLogger.close();
    }

    private Recording compute(Path configDir, int numberOfFrames) throws Exception {
        PaintConfig.reinitialise(configDir);
        PaintConfig.setBoolean(GENERATE_SQUARES, BACKGROUND_PLOTS, false);
        PaintConfig.setBoolean(GENERATE_SQUARES, TAU_FITTING_PLOTS, false);
        RecordingConfig.addMissingSettings();
        GenerateSquaresConfig config = new GenerateSquaresConfig();

        Path       projectRoot = Path.of(getClass().getResource("/reference-project").toURI());
        Experiment experiment  = ExperimentDataLoader.loadExperiment(projectRoot, "221012", false, true);
        Recording  recording   = experiment.getRecordings().stream()
                                           .filter(Recording::isProcessFlagSet)
                                           .findFirst()
                                           .orElseThrow(AssertionError::new);
        assertEquals(2000, recording.getNumberOfFrames(), "the reference recording has 2000 frames");

        recording.setNumberOfFrames(numberOfFrames);
        assertTrue(SquareGenerationService.computeRecording(recording, config, projectRoot));
        return recording;
    }

    private void captureLog() {
        lines.clear();
        PaintLogger.setSink(new PaintLogger.Sink() {
            @Override public void log(String line, Color color) { lines.add(line); }
            @Override public void print(String text) { }
        });
    }

    @Test
    @DisplayName("2211 frames: every density is 2000/2211 of the 2000-frame density, and one warning is given")
    void densityScalesWithTheNumberOfFrames(@TempDir Path configDir) throws Exception {
        Recording standard = compute(configDir, 2000);
        captureLog();
        Recording longer   = compute(configDir, 2211);

        double expectedRatio = 2000.0 / 2211.0;
        int    compared      = 0;
        for (int i = 0; i < standard.getSquaresOfRecording().size(); i++) {
            Square a = standard.getSquaresOfRecording().get(i);
            Square b = longer.getSquaresOfRecording().get(i);
            if (a.getDensity() > 0.1) {     // densities are rounded to 5 decimals; skip the tiny ones
                assertEquals(expectedRatio, b.getDensity() / a.getDensity(), 1e-3,
                             "square " + a.getSquareNumber());
                compared++;
            }
        }
        assertTrue(compared > 10, "enough squares compared: " + compared);
        // The recording density is written with 3 decimals; compare within one unit of the last.
        assertEquals(standard.getDensity() * expectedRatio, longer.getDensity(), 0.001, "recording density");
        assertTrue(longer.getDensity() < standard.getDensity(), "recording density is lower");

        long warnings = lines.stream().filter(l -> l.contains("2211 frames, expected 2000")).count();
        assertEquals(1, warnings, "one warning for the recording");
    }

    @Test
    @DisplayName("an unknown number of frames gives the same densities as the standard, with a warning")
    void unknownFramesUseTheStandard(@TempDir Path configDir) throws Exception {
        Recording standard = compute(configDir, 2000);
        captureLog();
        Recording unknown  = compute(configDir, 0);

        assertEquals(standard.getDensity(), unknown.getDensity(), 0);
        for (int i = 0; i < standard.getSquaresOfRecording().size(); i++) {
            assertEquals(standard.getSquaresOfRecording().get(i).getDensity(),
                         unknown.getSquaresOfRecording().get(i).getDensity(), 0);
        }
        assertEquals(1, lines.stream().filter(l -> l.contains("number of frames unknown")).count());
    }
}
