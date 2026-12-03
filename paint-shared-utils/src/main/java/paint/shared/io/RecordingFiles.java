/*
 * Copyright (c) 2026 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.io;

import paint.shared.config.RecordingConfig;
import paint.shared.objects.ExperimentInfo;
import paint.shared.objects.RecordingFileNames;

import java.nio.file.Path;
import java.util.List;

import static paint.shared.constants.PaintFileNames.EXPERIMENT_INFO_CSV;
import static paint.shared.constants.PaintStringConstants.DEFAULT_IMAGE_FILE_TYPE;

/**
 * Decides which image file belongs to a recording, for the validator, the TrackMate plugin and
 * the Viewer alike.
 * <p>
 * What {@code Experiment Info.csv} states explicitly wins: a recording name with an image file
 * extension (as older files made by Create Experiment have) is read as exactly that file, and its
 * brightfield with the same extension. Otherwise the {@code Recording} section decides: the
 * {@code Default Image File Type}.
 */
public final class RecordingFiles {

    private RecordingFiles() {
    }

    /** The recording file of a row of {@code Experiment Info.csv}. */
    public static Path recordingFile(Path imageDir, ExperimentInfo info, RecordingConfig config) {
        return recordingFile(imageDir, info.getRecordingNameAsWritten(), config);
    }

    /**
     * The recording file for a recording name, with or without an image file extension.
     *
     * @param imageDir the experiment's folder in the Images Root
     */
    public static Path recordingFile(Path imageDir, String recordingName, RecordingConfig config) {
        return imageDir.resolve(RecordingFileNames.withoutExtension(recordingName) + extension(recordingName, config));
    }

    /** The brightfield files to look for, in order: {@code -BF}, {@code -BF1}, {@code -BF2}. */
    public static List<Path> brightfieldCandidates(Path imageDir, ExperimentInfo info, RecordingConfig config) {
        final String name      = info.getRecordingName();
        final String extension = extension(info.getRecordingNameAsWritten(), config);
        return List.of(imageDir.resolve(name + "-BF"  + extension),
                       imageDir.resolve(name + "-BF1" + extension),
                       imageDir.resolve(name + "-BF2" + extension));
    }

    /** Why this file was chosen, for the log. */
    public static String reason(ExperimentInfo info) {
        return info.getImageFileExtension() != null
                ? "extension given in " + EXPERIMENT_INFO_CSV
                : DEFAULT_IMAGE_FILE_TYPE;
    }

    private static String extension(String recordingName, RecordingConfig config) {
        final String given = RecordingFileNames.extensionOf(recordingName);
        return given != null ? given : config.getDefaultImageFileType();
    }
}
