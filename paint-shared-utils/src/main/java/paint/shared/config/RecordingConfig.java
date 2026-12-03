/*
 * Copyright (c) 2026 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.config;

import paint.shared.config.paintconfig.PaintConfig;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;
import static paint.shared.constants.PaintStringConstants.*;

/**
 * What a recording is expected to be, from the {@code Recording} section of
 * {@code Paint Configuration.json}: number of frames, frame interval, pixel size, image size and
 * image file type.
 * <p>
 * The calculations use these values (they replace the former constants in {@code PaintTiming}
 * and {@code PaintGeometry}); the defaults are exactly those constants, so a project that keeps
 * them computes as before.
 * <p>
 * The section is not added without the user agreeing, not even to a new project: a GUI
 * application asks at the start of a run ({@link #missingSettings()},
 * {@link #addMissingSettings()}). Where there is no one to ask, the defaults are used for the
 * run, with one warning, and nothing is written.
 * <p>
 * A value that is not valid refuses the run ({@link #findProblems()}): these values decide how
 * every square and density is computed, so the run does not go on with a value the user did not
 * write.
 */
public class RecordingConfig {

    /** The image file types that can be set; upper and lower case are both accepted. */
    public static final List<String> IMAGE_FILE_TYPES = Arrays.asList(".nd2", ".tiff", ".tif");

    /** The image file types that {@code Override Image File Type} can be set to. */
    public static final List<String> OVERRIDE_IMAGE_FILE_TYPES = Arrays.asList(".tiff", ".tif");

    private static final int    DEFAULT_STANDARD_NUMBER_OF_FRAMES = 2000;
    private static final double DEFAULT_FRAME_INTERVAL            = 0.05;
    private static final double DEFAULT_PIXEL_SIZE                = 0.1603251;
    private static final int    DEFAULT_IMAGE_WIDTH               = 512;
    private static final int    DEFAULT_IMAGE_HEIGHT              = 512;
    private static final String DEFAULT_DEFAULT_IMAGE_FILE_TYPE   = ".nd2";

    private final int    standardNumberOfFrames;
    private final double frameInterval;
    private final double pixelSize;
    private final int    imageWidth;
    private final int    imageHeight;
    private final String defaultImageFileType;
    private final String overrideImageFileType;

    /**
     * Reads the {@code Recording} section of the loaded configuration. Settings missing from the
     * file are reported once per reading of the file, with what is assumed instead.
     *
     * @throws IllegalStateException if a value is not valid; the message names each one (it is
     *                               also logged)
     */
    public RecordingConfig() {
        final List<String> problems = findProblems();
        if (!problems.isEmpty()) {
            final String message = problemsMessage(problems) + "\nThe run is not started.";
            PaintConfig.reportOnce(message);
            throw new IllegalStateException(message);
        }

        final Map<String, String> missing = missingSettings();
        if (!missing.isEmpty()) {
            PaintConfig.warnOnce(missingSettingsMessage(missing)
                                         + "\nThese values are used for this run; nothing is written to "
                                         + PAINT_CONFIGURATION_JSON + ".");
        }

        this.standardNumberOfFrames = PaintConfig.getInt(   RECORDING, STANDARD_NUMBER_OF_FRAMES, DEFAULT_STANDARD_NUMBER_OF_FRAMES);
        this.frameInterval          = PaintConfig.getDouble(RECORDING, FRAME_INTERVAL,            DEFAULT_FRAME_INTERVAL);
        this.pixelSize              = PaintConfig.getDouble(RECORDING, PIXEL_SIZE,                DEFAULT_PIXEL_SIZE);
        this.imageWidth             = PaintConfig.getInt(   RECORDING, IMAGE_WIDTH,               DEFAULT_IMAGE_WIDTH);
        this.imageHeight            = PaintConfig.getInt(   RECORDING, IMAGE_HEIGHT,              DEFAULT_IMAGE_HEIGHT);
        this.defaultImageFileType   = lowerCase(PaintConfig.getString(RECORDING, DEFAULT_IMAGE_FILE_TYPE,
                                                                      DEFAULT_DEFAULT_IMAGE_FILE_TYPE));
        this.overrideImageFileType  = lowerCase(PaintConfig.getOptionalString(RECORDING, OVERRIDE_IMAGE_FILE_TYPE));
    }

    // -------------------------------------------------------------------------
    // Values that are not valid
    // -------------------------------------------------------------------------

    /**
     * The values in the {@code Recording} section that are not valid. A setting that is missing
     * is not a problem here (see {@link #missingSettings()}).
     *
     * @return one sentence per value that is not valid, e.g.
     *         {@code "Pixel Size is 0; it must be a number more than 0."}; empty if all are valid
     */
    public static List<String> findProblems() {
        final List<String> problems = new ArrayList<>();
        final JsonObject   section  = PaintConfig.instance().getSection(RECORDING);
        if (section == null) {
            return problems;
        }
        checkWholeNumber(section, STANDARD_NUMBER_OF_FRAMES, problems);
        checkNumber(     section, FRAME_INTERVAL,            problems);
        checkNumber(     section, PIXEL_SIZE,                problems);
        checkWholeNumber(section, IMAGE_WIDTH,               problems);
        checkWholeNumber(section, IMAGE_HEIGHT,              problems);
        checkFileType(   section, DEFAULT_IMAGE_FILE_TYPE,   IMAGE_FILE_TYPES,          problems);
        checkFileType(   section, OVERRIDE_IMAGE_FILE_TYPE,  OVERRIDE_IMAGE_FILE_TYPES, problems);
        return problems;
    }

    /**
     * The values that are not valid, in one text for the log or a dialog.
     *
     * @param problems as returned by {@link #findProblems()}
     */
    public static String problemsMessage(List<String> problems) {
        final StringBuilder text = new StringBuilder("The Recording section of ")
                .append(PAINT_CONFIGURATION_JSON).append(" has ")
                .append(problems.size() == 1 ? "a value that is" : "values that are").append(" not valid:");
        for (String problem : problems) {
            text.append('\n').append(problem);
        }
        return text.toString();
    }

    private static void checkWholeNumber(JsonObject section, String key, List<String> problems) {
        final String value = valueOf(section, key);
        if (value == null) {
            return;
        }
        final BigDecimal number = parse(value);
        boolean valid;
        try {
            valid = number != null && number.signum() > 0 && number.intValueExact() > 0;
        } catch (ArithmeticException notWhole) {
            valid = false;
        }
        if (!valid) {
            problems.add(String.format("%s is %s; it must be a whole number more than 0.", key, value));
        }
    }

    private static void checkNumber(JsonObject section, String key, List<String> problems) {
        final String value = valueOf(section, key);
        if (value == null) {
            return;
        }
        final BigDecimal number = parse(value);
        if (number == null || number.signum() <= 0) {
            problems.add(String.format("%s is %s; it must be a number more than 0.", key, value));
        }
    }

    private static void checkFileType(JsonObject section, String key, List<String> valid, List<String> problems) {
        final String value = valueOf(section, key);
        if (value != null && !valid.contains(value.trim().toLowerCase(Locale.ROOT))) {
            problems.add(String.format("%s is %s; it must be %s.", key, value, orList(valid)));
        }
    }

    /** The value of a key as written in the file (key matched case-insensitively), or {@code null} if absent. */
    private static String valueOf(JsonObject section, String key) {
        for (Map.Entry<String, JsonElement> entry : section.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) {
                final JsonElement value = entry.getValue();
                return value.isJsonPrimitive() ? value.getAsString() : value.toString();
            }
        }
        return null;
    }

    private static BigDecimal parse(String value) {
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** {@code ".nd2", ".tiff", ".tif"} as {@code ".nd2, .tiff or .tif"}. */
    private static String orList(List<String> values) {
        if (values.size() == 1) {
            return values.get(0);
        }
        return String.join(", ", values.subList(0, values.size() - 1)) + " or " + values.get(values.size() - 1);
    }

    private static String lowerCase(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    // -------------------------------------------------------------------------
    // A missing or incomplete section
    // -------------------------------------------------------------------------

    /**
     * The settings of the {@code Recording} section that are not in the file.
     *
     * @return setting to the value that is assumed for it, in the order of the file; empty if
     *         the section is complete
     */
    public static Map<String, String> missingSettings() {
        return PaintConfig.missingKeys(RECORDING);
    }

    /**
     * Writes the settings that are not in the file, with the values assumed for them, and saves
     * the file. Values already in the file are kept. Only after the user has agreed.
     */
    public static void addMissingSettings() {
        PaintConfig.addMissingKeys(RECORDING);
    }

    /**
     * Says which settings are missing and what is assumed for them, for the question to the user
     * and for the warning when there is no one to ask.
     *
     * @param missing as returned by {@link #missingSettings()}
     */
    public static String missingSettingsMessage(Map<String, String> missing) {
        final StringBuilder text = new StringBuilder();
        if (PaintConfig.instance().getSection(RECORDING) == null) {
            text.append("This project's ").append(PAINT_CONFIGURATION_JSON)
                .append(" has no Recording section.\n");
        } else {
            text.append("This project's ").append(PAINT_CONFIGURATION_JSON)
                .append(" has no value for these Recording settings.\n");
        }
        text.append("Glyco-PAINT assumes your recordings were made with:");
        int width = 0;
        for (String key : missing.keySet()) {
            width = Math.max(width, key.length());
        }
        for (Map.Entry<String, String> entry : missing.entrySet()) {
            text.append('\n').append(String.format("%-" + (width + 3) + "s", entry.getKey()))
                .append(entry.getValue()).append(unit(entry.getKey()));
        }
        return text.toString();
    }

    private static String unit(String key) {
        if (FRAME_INTERVAL.equalsIgnoreCase(key)) {
            return " s";
        }
        if (PIXEL_SIZE.equalsIgnoreCase(key)) {
            return " µm";
        }
        return "";
    }

    /** A number as written in the file: no trailing zeros, no exponent. */
    private static String plain(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    // -------------------------------------------------------------------------
    // Log
    // -------------------------------------------------------------------------

    /**
     * The assumptions in one line, for the log at the start of a run, e.g.
     * {@code Assumed: frame interval 0.05 s, standard 2000 frames, pixel size 0.1603251 µm, 512 × 512 pixels}.
     */
    public String assumptions() {
        return String.format("Assumed: frame interval %s s, standard %d frames, pixel size %s µm, %d × %d pixels",
                             plain(frameInterval), standardNumberOfFrames, plain(pixelSize), imageWidth, imageHeight);
    }

    // -------------------------------------------------------------------------
    // Accessors
    // -------------------------------------------------------------------------

    /** @return the number of frames a recording is expected to have */
    public int getStandardNumberOfFrames() {
        return standardNumberOfFrames;
    }

    /** @return the time between frames, in s */
    public double getFrameInterval() {
        return frameInterval;
    }

    /** @return the size of one pixel on the sample, in µm */
    public double getPixelSize() {
        return pixelSize;
    }

    /** @return the number of pixels across */
    public int getImageWidth() {
        return imageWidth;
    }

    /** @return the number of pixels down */
    public int getImageHeight() {
        return imageHeight;
    }

    /** @return the image width in µm: pixel size × image width */
    public double getImageWidthMicrons() {
        return pixelSize * imageWidth;
    }

    /** @return the image height in µm: pixel size × image height */
    public double getImageHeightMicrons() {
        return pixelSize * imageHeight;
    }

    /**
     * @return the duration of a recording with the standard number of frames, in s
     */
    public double getStandardRecordingDuration() {
        return recordingDuration(standardNumberOfFrames);
    }

    /**
     * The duration of a recording, as used for density: its own number of frames × the frame
     * interval. When the number of frames is not known (0, or empty in {@code Recordings.csv},
     * which is read as a negative number), the standard number of frames is used.
     *
     * @param numberOfFrames the recording's number of frames, from {@code Recordings.csv}
     * @return the duration in s
     */
    public double recordingDuration(int numberOfFrames) {
        final double frames = numberOfFrames > 0 ? numberOfFrames : standardNumberOfFrames;
        return frames * frameInterval;
    }

    /**
     * The warning for a recording whose number of frames is not the standard, or is not known.
     *
     * @param recordingName  the recording, for the message
     * @param numberOfFrames the recording's number of frames; 0 or less if not known
     * @return the warning, or {@code null} if the recording has the standard number of frames
     */
    public String frameCountWarning(String recordingName, int numberOfFrames) {
        if (numberOfFrames <= 0) {
            return String.format("%s: number of frames unknown. Density uses %d frames (%s).",
                                 recordingName, standardNumberOfFrames, STANDARD_NUMBER_OF_FRAMES);
        }
        if (numberOfFrames != standardNumberOfFrames) {
            return String.format("%s: %d frames, expected %d (%s). Processed; density uses %d frames.",
                                 recordingName, numberOfFrames, standardNumberOfFrames,
                                 STANDARD_NUMBER_OF_FRAMES, numberOfFrames);
        }
        return null;
    }

    /** @return the image file type read when there is no override, in lower case */
    public String getDefaultImageFileType() {
        return defaultImageFileType;
    }

    /** @return the image file type read in preference when present, in lower case; {@code null} if none is set */
    public String getOverrideImageFileType() {
        return overrideImageFileType;
    }
}
