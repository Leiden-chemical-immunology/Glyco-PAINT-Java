/*
 * Copyright (c) 2026 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.validate;

import paint.shared.config.RecordingConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static paint.shared.constants.PaintStringConstants.FRAME_INTERVAL;
import static paint.shared.constants.PaintStringConstants.PIXEL_SIZE;
import static paint.shared.constants.PaintStringConstants.STANDARD_NUMBER_OF_FRAMES;

/**
 * Check A: compares a recording with what the {@code Recording} section of the configuration
 * says a recording is.
 * <p>
 * What can be corrected for gives a warning: another number of frames (density uses the actual
 * number) and no frame interval in the file ({@code Frame Interval} is used). What cannot be
 * corrected for refuses the recording: fewer than {@link #MINIMUM_FRACTION_OF_FRAMES} of the
 * standard number of frames (too short for a reliable Tau), another image size (the square grid
 * assumes the full image), another pixel size (tracks would land in the wrong squares), another
 * frame interval (TrackMate uses the file's value, the diffusion coefficient the configured one),
 * or no pixel size at all. Every failure is reported, not only the first.
 * <p>
 * The same check runs before a TrackMate run, on the file headers, and again when a recording
 * has been opened.
 * <p>
 * Numbers in the messages are written with a dot, as in {@code Paint Configuration.json}, whatever
 * the regional settings of the computer ({@link Locale#ROOT}).
 */
public final class RecordingCheck {

    /** A recording with fewer frames than this fraction of the standard is refused. */
    public static final double MINIMUM_FRACTION_OF_FRAMES = 0.8;

    /** Largest relative difference between the pixel size of a file and {@code Pixel Size}. */
    public static final double PIXEL_SIZE_TOLERANCE = 0.001;

    /** Largest relative difference between the frame interval of a file and {@code Frame Interval}. */
    public static final double FRAME_INTERVAL_TOLERANCE = 0.01;

    /**
     * One outcome of the check.
     *
     * @param refused {@code true} if the recording cannot be processed; {@code false} for a warning
     * @param message what was expected, what was found and what happens, naming the recording
     */
    public record Finding(boolean refused, String message) {
    }

    private RecordingCheck() {
    }

    /**
     * Compares a recording with the configuration.
     *
     * @return the warnings and refusals; empty if the recording matches
     */
    public static List<Finding> check(RecordingProperties recording, RecordingConfig config) {
        final List<Finding> findings = new ArrayList<>();
        final String        name     = recording.name();

        // Number of frames
        final int standard = config.getStandardNumberOfFrames();
        final int minimum  = (int) Math.ceil(MINIMUM_FRACTION_OF_FRAMES * standard);
        if (recording.numberOfFrames() < minimum) {
            findings.add(refuse(String.format(Locale.ROOT, "%s: %d frames, minimum %d (%s of %s %d).",
                                              name, recording.numberOfFrames(), minimum,
                                              percent(MINIMUM_FRACTION_OF_FRAMES), STANDARD_NUMBER_OF_FRAMES,
                                              standard)));
        } else {
            final String warning = config.frameCountWarning(name, recording.numberOfFrames());
            if (warning != null) {
                findings.add(new Finding(false, warning));
            }
        }

        // Image size
        if (recording.width() != config.getImageWidth() || recording.height() != config.getImageHeight()) {
            findings.add(refuse(String.format(Locale.ROOT, "%s: image %d × %d pixels, expected %d × %d (Image Width × Image Height).",
                                              name, recording.width(), recording.height(),
                                              config.getImageWidth(), config.getImageHeight())));
        }

        // Pixel size
        if (recording.pixelSize() == null) {
            findings.add(refuse(String.format(Locale.ROOT, "%s: no pixel size in the file (image not calibrated).", name)));
        } else if (differs(recording.pixelSize(), config.getPixelSize(), PIXEL_SIZE_TOLERANCE)) {
            findings.add(refuse(String.format(Locale.ROOT, "%s: pixel size %.4f µm, expected %.4f µm (%s, tolerance %s).",
                                              name, recording.pixelSize(), config.getPixelSize(),
                                              PIXEL_SIZE, percent(PIXEL_SIZE_TOLERANCE))));
        }

        // Frame interval
        if (recording.frameInterval() == null) {
            findings.add(new Finding(false, String.format(Locale.ROOT, "%s: no frame interval in the file. Processed with %s s (%s).",
                                                          name, plain(config.getFrameInterval()), FRAME_INTERVAL)));
        } else if (differs(recording.frameInterval(), config.getFrameInterval(), FRAME_INTERVAL_TOLERANCE)) {
            findings.add(refuse(String.format(Locale.ROOT, "%s: frame interval %.4f s, expected %.4f s (%s, tolerance %s).",
                                              name, recording.frameInterval(), config.getFrameInterval(),
                                              FRAME_INTERVAL, percent(FRAME_INTERVAL_TOLERANCE))));
        }
        return findings;
    }

    /** Whether any of the findings refuses the recording. */
    public static boolean isRefused(List<Finding> findings) {
        return findings.stream().anyMatch(Finding::refused);
    }

    private static Finding refuse(String message) {
        return new Finding(true, message + " Refused.");
    }

    private static boolean differs(double found, double expected, double tolerance) {
        return Math.abs(found - expected) > tolerance * expected;
    }

    /** 0.8 as "80 %", 0.001 as "0.1 %". */
    private static String percent(double fraction) {
        return plain(fraction * 100) + " %";
    }

    private static String plain(double value) {
        return java.math.BigDecimal.valueOf(value).round(new java.math.MathContext(10))
                                   .stripTrailingZeros().toPlainString();
    }
}
