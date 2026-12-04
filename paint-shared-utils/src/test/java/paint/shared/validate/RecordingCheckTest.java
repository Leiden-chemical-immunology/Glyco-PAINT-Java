package paint.shared.validate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.RecordingConfig;
import paint.shared.config.paintconfig.PaintConfig;
import paint.shared.validate.RecordingCheck.Finding;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintStringConstants.RECORDING;
import static paint.shared.constants.PaintStringConstants.STANDARD_NUMBER_OF_FRAMES;

/**
 * Pins check A: each recording is compared with what the {@code Recording} section says it
 * should be. What can be corrected for gives a warning (another number of frames, no frame
 * interval in the file); what cannot refuses the recording (too few frames, another image size,
 * pixel size or frame interval, no pixel size).
 *
 * <p>The values in the "good" recording are those of the real 221012 recordings: 2000 frames,
 * 512 × 512, 0.160325 µm, 0.05002 s.</p>
 */
@DisplayName("RecordingCheck — a recording against the assumptions (check A)")
class RecordingCheckTest {

    private RecordingConfig config;

    /**
     * Every test runs with Dutch regional settings, where a decimal number is written with a
     * comma. The messages must still write numbers with a dot, as in Paint Configuration.json;
     * they used to follow the computer's settings, which only showed on a Dutch Windows machine.
     */
    private Locale originalLocale;

    @BeforeEach
    void dutchRegionalSettings() {
        originalLocale = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("nl-NL"));
    }

    @AfterEach
    void restoreRegionalSettings() {
        Locale.setDefault(originalLocale);
    }

    @BeforeEach
    void defaults(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        config = new RecordingConfig();
    }

    private static RecordingProperties recording(int frames, int width, int height, Double pixelSize, Double interval) {
        return new RecordingProperties("REC", frames, width, height, pixelSize, interval);
    }

    private static RecordingProperties good() {
        return recording(2000, 512, 512, 0.160325, 0.05002);
    }

    private static List<String> messages(List<Finding> findings) {
        return findings.stream().map(Finding::message).collect(java.util.stream.Collectors.toList());
    }

    private static boolean refused(List<Finding> findings) {
        return findings.stream().anyMatch(Finding::refused);
    }

    @Test
    @DisplayName("a recording that matches gives nothing")
    void matchingRecording() {
        assertTrue(RecordingCheck.check(good(), config).isEmpty());
    }

    @Test
    @DisplayName("the 2024 recalibration (0.160280 µm, -0.03 %) and the broken timestamp (0.049522 s, -0.96 %) pass")
    void realDeviationsPass() {
        assertTrue(RecordingCheck.check(recording(2000, 512, 512, 0.16028041552995498, 0.049522271536158326), config).isEmpty());
    }

    // --- number of frames -------------------------------------------------------------------

    @Test
    @DisplayName("another number of frames: a warning, not refused")
    void otherFramesWarn() {
        List<Finding> findings = RecordingCheck.check(recording(2211, 512, 512, 0.160325, 0.05002), config);
        assertFalse(refused(findings));
        assertEquals(List.of("REC: 2211 frames, expected 2000 (Standard Number of Frames). Processed; density uses 2211 frames."),
                     messages(findings));
    }

    @Test
    @DisplayName("80 % of the standard: 1600 frames pass with a warning, 1599 are refused")
    void minimumFrames() {
        assertFalse(refused(RecordingCheck.check(recording(1600, 512, 512, 0.160325, 0.05002), config)));

        List<Finding> findings = RecordingCheck.check(recording(1599, 512, 512, 0.160325, 0.05002), config);
        assertEquals(List.of("REC: 1599 frames, minimum 1600 (80 % of Standard Number of Frames 2000). Refused."),
                     messages(findings), "refused, and no separate warning about the number");
        assertTrue(refused(findings));

        assertTrue(refused(RecordingCheck.check(recording(71, 512, 512, 0.160325, 0.05002), config)), "the aborted recording");
    }

    @Test
    @DisplayName("the minimum follows a changed Standard Number of Frames")
    void minimumFollowsTheStandard(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();
        PaintConfig.setInt(RECORDING, STANDARD_NUMBER_OF_FRAMES, 1000);
        RecordingConfig thousand = new RecordingConfig();

        assertFalse(refused(RecordingCheck.check(recording(800, 512, 512, 0.160325, 0.05002), thousand)));
        assertTrue(refused(RecordingCheck.check(recording(799, 512, 512, 0.160325, 0.05002), thousand)));
    }

    // --- image size ---------------------------------------------------------------------------

    @Test
    @DisplayName("another image size is refused")
    void otherImageSize() {
        List<Finding> findings = RecordingCheck.check(recording(2000, 256, 256, 0.160325, 0.05002), config);
        assertTrue(refused(findings));
        assertEquals(List.of("REC: image 256 × 256 pixels, expected 512 × 512 (Image Width × Image Height). Refused."),
                     messages(findings));
    }

    // --- pixel size ---------------------------------------------------------------------------

    @Test
    @DisplayName("no pixel size in the file is refused")
    void noPixelSize() {
        List<Finding> findings = RecordingCheck.check(recording(2000, 512, 512, null, 0.05002), config);
        assertTrue(refused(findings));
        assertEquals(List.of("REC: no pixel size in the file (image not calibrated). Refused."), messages(findings));
    }

    @Test
    @DisplayName("a pixel size more than 0.1 % off is refused")
    void otherPixelSize() {
        assertFalse(refused(RecordingCheck.check(recording(2000, 512, 512, 0.1604, 0.05002), config)), "+0.05 %");

        List<Finding> findings = RecordingCheck.check(recording(2000, 512, 512, 0.2100, 0.05002), config);
        assertTrue(refused(findings));
        assertEquals(List.of("REC: pixel size 0.2100 µm, expected 0.1603 µm (Pixel Size, tolerance 0.1 %). Refused."),
                     messages(findings));
        assertTrue(refused(RecordingCheck.check(recording(2000, 512, 512, 0.1605, 0.05002), config)), "+0.11 %");
    }

    // --- frame interval -------------------------------------------------------------------

    @Test
    @DisplayName("no frame interval in the file: a warning, not refused")
    void noFrameInterval() {
        List<Finding> findings = RecordingCheck.check(recording(2000, 512, 512, 0.160325, null), config);
        assertFalse(refused(findings));
        assertEquals(List.of("REC: no frame interval in the file. Processed with 0.05 s (Frame Interval)."),
                     messages(findings));
    }

    @Test
    @DisplayName("a frame interval more than 1 % off is refused")
    void otherFrameInterval() {
        List<Finding> findings = RecordingCheck.check(recording(2000, 512, 512, 0.160325, 0.1), config);
        assertTrue(refused(findings));
        assertEquals(List.of("REC: frame interval 0.1000 s, expected 0.0500 s (Frame Interval, tolerance 1 %). Refused."),
                     messages(findings));
        assertTrue(refused(RecordingCheck.check(recording(2000, 512, 512, 0.160325, 0.0494), config)), "-1.2 %");
    }

    // --- several ------------------------------------------------------------------------------

    @Test
    @DisplayName("every failure is reported, not only the first")
    void allFailuresReported() {
        List<Finding> findings = RecordingCheck.check(recording(71, 256, 256, null, 0.1), config);
        assertEquals(4, findings.size());
        assertTrue(findings.stream().allMatch(Finding::refused));
    }
}
