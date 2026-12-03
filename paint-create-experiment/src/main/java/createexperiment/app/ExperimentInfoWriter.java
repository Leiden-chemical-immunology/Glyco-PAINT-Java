/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package createexperiment.app;

import paint.shared.objects.ExperimentInfo;
import paint.shared.objects.RecordingFileNames;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static paint.shared.constants.PaintFileNames.EXPERIMENT_INFO_CSV;
import static paint.shared.io.MainIOInterface.writeSpecificExperimentInfoFile;

/**
 * Provides functionality to generate and write an experiment information CSV file
 * based on a list of ND2 recording files. Automatically parses and extracts condition
 * and replicate numbers from filenames, and ensures unique file names to avoid overwriting.
 */
public class ExperimentInfoWriter {

    /**
     * Regular expression pattern for extracting metadata from filenames of experiment recordings.
     * <p>
     * Expected filename format:
     * <pre>
     * [digits]-Exp-[digits]-[uppercase letter][digits]-[digits].nd2  (or .tiff, .tif)
     * </pre>
     * Groups:
     * <ul>
     *   <li>Group 1 – Condition number</li>
     *   <li>Group 2 – Replicate number</li>
     * </ul>
     */
    private static final Pattern FILENAME_PATTERN =
            Pattern.compile("^\\d+-Exp-(\\d+)-[A-Z]\\d+-(\\d+)\\.(?i:nd2|tiff?)$");

    /**
     * Only the condition, for a name that does not match {@link #FILENAME_PATTERN} as a whole,
     * e.g. {@code 230412-Exp-5-A1-1a.nd2}: the condition (5) is read, the replicate is left 0.
     */
    private static final Pattern CONDITION_PATTERN = Pattern.compile("^\\d+-Exp-(\\d+)-");

    /**
     * The order of the rows: by condition, then replicate, then name. A condition or replicate that
     * could not be read (0) comes after those that could, so such rows stand out at the end.
     */
    private static final Comparator<ExperimentInfo> ROW_ORDER =
            Comparator.comparingInt((ExperimentInfo info) -> sortKey(info.getConditionNumber()))
                      .thenComparingInt(info -> sortKey(info.getReplicateNumber()))
                      .thenComparing(ExperimentInfo::getRecordingName);

    private static int sortKey(int number) {
        return number > 0 ? number : Integer.MAX_VALUE;
    }

    /**
     * Writes experiment recording metadata into a CSV file located in the specified experiment directory.
     * <p>
     * Each ND2 recording file is parsed into an {@link ExperimentInfo} instance containing structured
     * metadata such as condition and replicate numbers. The resulting table is serialized as
     * {@code Experiment Info.csv}, with numeric suffixing to avoid overwriting existing files.
     *
     * @param experimentDirPath the directory where the experiment CSV will be created
     * @param recordings        list of ND2 recording files to process
     * @return the created {@code File} object pointing to the resulting CSV file
     * @throws IOException if directory creation or file writing fails
     */
    public static Path exportExperimentInfo(Path experimentDirPath, List<File> recordings) throws IOException {
        Files.createDirectories(experimentDirPath);

        // Build ExperimentInfo objects from filenames
        List<ExperimentInfo> infos = new ArrayList<>();

        // The experiment is named after its folder (the images folder it was made from).
        String experimentName = experimentDirPath.getFileName().toString();

        for (File rec : recordings) {
            String name = rec.getName();
            ExperimentInfo info = new ExperimentInfo();
            info.setExperimentName(experimentName);
            // The name without extension: the extension belongs to the file, and which file types
            // are read is set in the Recording section of Paint Configuration.json.
            info.setRecordingName(RecordingFileNames.withoutExtension(name));

            // Try to parse condition and replicate from filename
            Matcher m = FILENAME_PATTERN.matcher(name);
            Matcher c = CONDITION_PATTERN.matcher(name);
            if (m.matches()) {
                info.setConditionNumber(Integer.parseInt(m.group(1)));
                info.setReplicateNumber(Integer.parseInt(m.group(2)));
            } else if (c.find()) {
                info.setConditionNumber(Integer.parseInt(c.group(1)));
                info.setReplicateNumber(0);
            } else {
                info.setConditionNumber(0);
                info.setReplicateNumber(0);
            }

            // Default values
            info.setProcessFlag(true);
            info.setProbeName("");
            info.setProbeType("");
            info.setCellType("");
            info.setAdjuvant("");
            info.setConcentration(0.0);
            info.setThreshold(0.0);

            infos.add(info);
        }

        // In a predictable order, not the order the disk returns the files in.
        infos.sort(ROW_ORDER);

        // --- Write table
        Path csvFilePath = uniqueFile(experimentDirPath, EXPERIMENT_INFO_CSV);
        writeSpecificExperimentInfoFile(csvFilePath, infos);

        return csvFilePath;

    }

    /**
     * Ensures the output filename is unique by appending an incremented suffix if needed.
     *
     * @param dirPath      directory for the file
     * @param fileName desired file name
     * @return a unique path reference that does not overwrite existing files
     */
    @SuppressWarnings("SameParameterValue")
    private static Path uniqueFile(Path dirPath, String fileName) {
        int    dot  = fileName.lastIndexOf('.');
        String stem = (dot >= 0) ? fileName.substring(0, dot) : fileName;
        String ext  = (dot >= 0) ? fileName.substring(dot) : "";

        Path candidate = dirPath.resolve(fileName);
        int n = 1;

        while (Files.exists(candidate)) {
            candidate = dirPath.resolve(stem + "-" + n + ext);
            n++;
        }

        return candidate;
    }
}