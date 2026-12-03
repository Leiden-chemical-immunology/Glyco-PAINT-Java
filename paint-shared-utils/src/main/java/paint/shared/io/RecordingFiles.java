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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static paint.shared.constants.PaintFileNames.EXPERIMENT_INFO_CSV;
import static paint.shared.constants.PaintStringConstants.DEFAULT_IMAGE_FILE_TYPE;
import static paint.shared.constants.PaintStringConstants.OVERRIDE_IMAGE_FILE_TYPE;

/**
 * Decides which image file belongs to a recording, for the validator, the TrackMate plugin and
 * the Viewer alike, so that they agree.
 * <ol>
 *   <li>What {@code Experiment Info.csv} states explicitly wins: a recording name with an image
 *       file extension (as older files made by Create Experiment have) is read as exactly that
 *       file, and its brightfield with the same extension.</li>
 *   <li>Otherwise, with an {@code Override Image File Type} in the {@code Recording} section, a
 *       TIFF is read when there is one. {@code .tiff} and {@code .tif} are the same format and
 *       either setting accepts both; if both exist, {@code .tiff} is read.</li>
 *   <li>Otherwise the {@code Default Image File Type} ({@code .nd2}).</li>
 * </ol>
 * When a file of another type is there as well, the choice comes with a warning naming the file
 * that is ignored.
 */
public final class RecordingFiles {

    /** The TIFF extensions, in the order they are tried. */
    private static final List<String> TIFF_EXTENSIONS = List.of(".tiff", ".tif");

    /** The brightfield suffixes, in the order they are tried. */
    private static final List<String> BRIGHTFIELD_SUFFIXES = List.of("-BF", "-BF1", "-BF2");

    /**
     * The file chosen for a recording or brightfield.
     *
     * @param file     the file to read; for a recording, the expected file when none is found
     *                 (it then does not exist); for a brightfield, {@code null} when none is found
     * @param logLine  which file is read and why, e.g. {@code "X: read X.nd2 (Default Image File Type)"}
     * @param warnings files of another type that are there too and are ignored
     */
    public record Choice(Path file, String logLine, List<String> warnings) {
    }

    private RecordingFiles() {
    }

    /** The recording file of a row of {@code Experiment Info.csv}. */
    public static Choice recording(Path imageDir, ExperimentInfo info, RecordingConfig config) {
        return recording(imageDir, info.getRecordingNameAsWritten(), config);
    }

    /**
     * The recording file for a recording name, with or without an image file extension.
     *
     * @param imageDir the experiment's folder in the Images Root
     */
    public static Choice recording(Path imageDir, String recordingName, RecordingConfig config) {
        final String name     = RecordingFileNames.withoutExtension(recordingName);
        final String explicit = RecordingFileNames.extensionOf(recordingName);
        if (explicit != null) {
            return choose(imageDir, name, List.of(""), List.of(explicit), null,
                          "extension given in " + EXPERIMENT_INFO_CSV, true, false);
        }
        return lookup(imageDir, name, List.of(""), config, true, false);
    }

    /** The brightfield file of a row of {@code Experiment Info.csv}: {@code -BF}, {@code -BF1} or {@code -BF2}. */
    public static Choice brightfield(Path imageDir, ExperimentInfo info, RecordingConfig config) {
        final String name     = info.getRecordingName();
        final String explicit = info.getImageFileExtension();
        if (explicit != null) {
            return choose(imageDir, name, BRIGHTFIELD_SUFFIXES, List.of(explicit), null,
                          "extension given in " + EXPERIMENT_INFO_CSV, false, true);
        }
        return lookup(imageDir, name, BRIGHTFIELD_SUFFIXES, config, false, true);
    }

    /** The override (both TIFF extensions) when it is set and a file of that type exists; else the default. */
    private static Choice lookup(Path imageDir, String name, List<String> suffixes, RecordingConfig config,
                                 boolean expectedWhenMissing, boolean brightfield) {
        final List<String> defaults = List.of(config.getDefaultImageFileType());
        if (config.getOverrideImageFileType() != null) {
            final Choice override = choose(imageDir, name, suffixes, TIFF_EXTENSIONS, defaults,
                                           OVERRIDE_IMAGE_FILE_TYPE, false, brightfield);
            if (override.file() != null) {
                return override;
            }
        }
        return choose(imageDir, name, suffixes, defaults, null, DEFAULT_IMAGE_FILE_TYPE,
                      expectedWhenMissing, brightfield);
    }

    /**
     * The first existing file among the extensions (in order) and suffixes (in order).
     *
     * @param ignoredIfPresent extensions of a lower rank: when such a file exists too, a warning
     * @param expectedWhenMissing whether to return the first candidate when none exists
     */
    private static Choice choose(Path imageDir, String name, List<String> suffixes, List<String> extensions,
                                 List<String> ignoredIfPresent, String reason,
                                 boolean expectedWhenMissing, boolean brightfield) {
        final List<Path> found = new ArrayList<>();
        for (String extension : extensions) {
            for (String suffix : suffixes) {
                final Path candidate = imageDir.resolve(name + suffix + extension);
                if (Files.exists(candidate)) {
                    found.add(candidate);
                    break;          // one per extension: the first suffix that exists
                }
            }
        }
        if (found.isEmpty()) {
            final Path expected = expectedWhenMissing
                    ? imageDir.resolve(name + suffixes.get(0) + extensions.get(0)) : null;
            return new Choice(expected, null, List.of());
        }

        final Path         chosen   = found.get(0);
        final List<String> warnings = new ArrayList<>();
        final List<Path>   ignored  = new ArrayList<>(found.subList(1, found.size()));
        if (ignoredIfPresent != null) {
            final Choice lower = choose(imageDir, name, suffixes, ignoredIfPresent, null, reason, false, brightfield);
            if (lower.file() != null) {
                ignored.add(lower.file());
            }
        }
        for (Path other : ignored) {
            warnings.add(String.format("%s: both %s and %s found; read %s, ignored %s.", name,
                                       chosen.getFileName(), other.getFileName(),
                                       chosen.getFileName(), other.getFileName()));
        }
        final String logLine = String.format("%s: read %s%s (%s)", name, brightfield ? "brightfield " : "",
                                             chosen.getFileName(), reason);
        return new Choice(chosen, logLine, warnings);
    }
}
