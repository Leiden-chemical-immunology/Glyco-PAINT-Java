/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.validate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

import paint.shared.config.RecordingConfig;
import paint.shared.io.RecordingFiles;
import paint.shared.objects.ExperimentInfo;

import static paint.shared.constants.PaintFileNames.EXPERIMENT_INFO_CSV;
import static paint.shared.io.MainIOInterface.readExperimentInfo;

/**
 * Validates that all required experiment and image directories exist, that
 * each recording flagged for processing in an Experiment Info file has a
 * corresponding image file in the expected location ({@link RecordingFiles}), and (when a header
 * reader is given) that each of those recordings matches the assumptions in the
 * {@code Recording} section of the configuration ({@link RecordingCheck}).
 */
public final class ImageRootValidator {

    /**
     * Private constructor to prevent instantiation.
     */
    private ImageRootValidator() {
        // Deliberately empty
    }


    // ───────────────────────────────────────────────────────────────────────────────
    // CORE VALIDATION LOGIC
    // ───────────────────────────────────────────────────────────────────────────────

    /**
     * Validates that all required recording image files exist under the specified
     * image root for each experiment in the provided list.
     *
     * <p>For each experiment:
     * <ul>
     *   <li>Confirms the corresponding image directory exists under {@code imagesRoot}.</li>
     *   <li>Confirms the experiment folder under {@code projectRoot} contains
     *       the {@code Experiment Info.csv} file.</li>
     *   <li>Loads the Experiment Info table and verifies that each recording
     *       with {@code Process Flag = true} has a corresponding image file.</li>
     * </ul>
     *
     * @param projectRoot     path to the local PAINT project root
     * @param imagesRoot      path to the global image repository root
     * @param experimentNames list of experiment identifiers to check
     * @return a {@link ValidationResult} containing all missing files/directories
     */
    public static ValidationResult validateImageRoot(Path projectRoot,
            Path         imagesRoot,
            List<String> experimentNames) {
        return validateImageRoot(projectRoot, imagesRoot, experimentNames, null);
    }

    /**
     * As {@link #validateImageRoot(Path, Path, List)}, and also checks each recording to be
     * processed against the {@code Recording} section of the loaded configuration. Only the file
     * headers are read. Every refused recording is reported, followed by one line saying that the
     * run is stopped and what to do; warnings are left to the moment the recording is opened.
     *
     * @param headerReader reads the properties of a recording file; {@code null} to skip this check
     */
    public static ValidationResult validateImageRoot(Path projectRoot,
            Path         imagesRoot,
            List<String> experimentNames,
            Function<Path, RecordingProperties> headerReader) {

        ValidationResult result   = new ValidationResult();
        RecordingConfig  config   = new RecordingConfig();
        int              refused  = 0;

        for (String experiment : experimentNames) {
            Path experimentDir = projectRoot.resolve(experiment);
            Path imageDir      = imagesRoot.resolve(experiment);

            // ── 1. Check image directory existence
            if (!Files.isDirectory(imageDir)) {
                result.addError("[" + experiment + "] Missing Image Root: " + imageDir);
                continue;
            }

            // ── 2. Check Experiment Info CSV presence
            Path expInfoFile = experimentDir.resolve(EXPERIMENT_INFO_CSV);
            if (!Files.exists(expInfoFile)) {
                result.addError("[" + experiment + "] Missing " + EXPERIMENT_INFO_CSV + " in " + experimentDir);
                continue;
            }

            // ── 3. Load Experiment Info using standard reader (handles schema validation + entity conversion)
            List<ExperimentInfo> rows = readExperimentInfo(experimentDir);
            if (rows == null) {
                result.addError("[" + experiment + "] Cannot parse " + EXPERIMENT_INFO_CSV);
                continue;
            }

            // ── 4. Validate all ProcessFlag=true recordings by checking that their image file exists in the
            //       corresponding image directory (RecordingFiles decides which file that is)
            for (ExperimentInfo experimentInfo : rows) {
                if (experimentInfo.isProcessFlagSet()) {
                    Path recordingFile = RecordingFiles.recording(imageDir, experimentInfo, config).file();
                    if (!Files.exists(recordingFile)) {
                        result.addError("[" + experiment + "] Missing recording file: " + recordingFile);
                    } else if (headerReader != null) {
                        List<String> problems = refusals(experimentInfo.getRecordingName(), recordingFile,
                                                         headerReader, config);
                        for (String problem : problems) {
                            result.addError("[" + experiment + "] " + problem);
                        }
                        if (!problems.isEmpty()) {
                            refused++;
                        }
                    }
                }
            }
        }

        if (refused > 0) {
            result.addError(String.format("%d recording%s refused; run stopped. Fix the file, or set Process Flag to "
                                                  + "false for it in %s, and start again.",
                                          refused, refused == 1 ? "" : "s", EXPERIMENT_INFO_CSV));
        }

        // ── 5. Generate the summary report
        if (!result.hasErrors()) {
            result.setReport("All required image directories and files exist.");
        } else {
            result.setReport(String.join("\n", result.getErrors()));
        }

        return result;
    }

    /** The refusals of check A for one recording; a header that cannot be read is one too. */
    private static List<String> refusals(String recordingName, Path recordingFile,
                                         Function<Path, RecordingProperties> headerReader,
                                         RecordingConfig config) {
        RecordingProperties properties;
        try {
            properties = headerReader.apply(recordingFile);
        } catch (RuntimeException e) {
            return List.of(String.format("%s: the file cannot be read (%s). Refused.", recordingName, e.getMessage()));
        }
        properties = new RecordingProperties(recordingName, properties.numberOfFrames(), properties.width(),
                                             properties.height(), properties.pixelSize(), properties.frameInterval());
        return RecordingCheck.check(properties, config).stream()
                             .filter(RecordingCheck.Finding::refused)
                             .map(RecordingCheck.Finding::message)
                             .toList();
    }
}
