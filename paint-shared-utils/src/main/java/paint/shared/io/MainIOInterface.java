/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.io;

import paint.shared.utils.TextFiles;
import java.nio.file.Files;
import paint.shared.io.internal.ExperimentInfoTableIO;
import paint.shared.io.internal.RecordingsTableIO;
import paint.shared.io.internal.SquaresTableIO;
import paint.shared.io.internal.TracksTableIO;

import paint.shared.objects.ExperimentInfo;
import paint.shared.objects.Recording;
import paint.shared.objects.Square;
import paint.shared.objects.Track;

import tech.tablesaw.api.ColumnType;
import tech.tablesaw.api.Table;

import paint.shared.utils.PaintLogger;

import java.nio.file.Path;
import java.util.List;

import static paint.shared.constants.PaintFileNames.EXPERIMENT_INFO_CSV;
import static paint.shared.constants.PaintFileNames.RECORDINGS_CSV;
import static paint.shared.constants.PaintFileNames.SQUARES_CSV;
import static paint.shared.constants.PaintFileNames.TRACKS_CSV;

import static paint.shared.utils.Miscellaneous.friendlyMessage;

/**
 * Provides a high-level API (façade) for reading and writing all core PAINT data tables
 * (Experiment Info, Recordings, Squares, and Tracks).
 * <p>
 * The {@code MainIOInterface} serves as the primary entry point for I/O operations. It
 * coordinates between high-level model requests and low-level Tablesaw-based implementations
 * found in the {@code internal} package. It handles path resolution, schema extraction from
 * enums, and error logging.
 * </p>
 * <ul>
 *   <li>Centralized access for all CSV table operations.</li>
 *   <li>Automated schema management using entity Column enums.</li>
 *   <li>Standardized error reporting via {@link PaintLogger}.</li>
 *   <li>Support for both project-level and experiment-level I/O.</li>
 * </ul>
 */
public final class MainIOInterface {

    private MainIOInterface() { }

    // =====================================================================
    //  INTERNAL HELPERS — Extract schema arrays from Column enums
    // =====================================================================

    private static String[] extractHeadersExperimentInfo() {
        ExperimentInfo.Column[] cols = ExperimentInfo.Column.values();
        String[]                arr  = new String[cols.length];
        for (int i = 0; i < cols.length; i++) {
            arr[i] = cols[i].header;
        }
        return arr;
    }

    private static ColumnType[] extractTypesExperimentInfo() {
        ExperimentInfo.Column[] cols = ExperimentInfo.Column.values();
        ColumnType[]            arr  = new ColumnType[cols.length];
        for (int i = 0; i < cols.length; i++) {
            arr[i] = cols[i].type;
        }
        return arr;
    }

    private static String[] extractHeadersRecording() {
        Recording.Column[] cols = Recording.Column.values();
        String[]           arr  = new String[cols.length];
        for (int i = 0; i < cols.length; i++) {
            arr[i] = cols[i].header;
        }
        return arr;
    }

    private static ColumnType[] extractTypesRecording() {
        Recording.Column[] cols = Recording.Column.values();
        ColumnType[]       arr  = new ColumnType[cols.length];
        for (int i = 0; i < cols.length; i++) {
            arr[i] = cols[i].type;
        }
        return arr;
    }

    private static String[] extractHeadersSquare() {
        Square.Column[] cols = Square.Column.values();
        String[]        arr  = new String[cols.length];
        for (int i = 0; i < cols.length; i++) {
            arr[i] = cols[i].header;
        }
        return arr;
    }

    private static ColumnType[] extractTypesSquare() {
        Square.Column[] cols = Square.Column.values();
        ColumnType[]    arr  = new ColumnType[cols.length];
        for (int i = 0; i < cols.length; i++) {
            arr[i] = cols[i].type;
        }
        return arr;
    }

    private static String[] extractHeadersTrack() {
        Track.Column[] cols = Track.Column.values();
        String[]       arr  = new String[cols.length];
        for (int i = 0; i < cols.length; i++) {
            arr[i] = cols[i].header;
        }
        return arr;
    }

    private static ColumnType[] extractTypesTrack() {
        Track.Column[] cols = Track.Column.values();
        ColumnType[]   arr  = new ColumnType[cols.length];
        for (int i = 0; i < cols.length; i++) {
            arr[i] = cols[i].type;
        }
        return arr;
    }


    // =====================================================================
    //  EXPERIMENT INFO
    // =====================================================================

    public static List<ExperimentInfo> readExperimentInfo(Path experimentPath) {
        ExperimentInfoTableIO experimentInfoTableIO = new ExperimentInfoTableIO();
        try {
            Table table = experimentInfoTableIO.readCsvWithSchema(
                    experimentPath.resolve(EXPERIMENT_INFO_CSV),
                    extractHeadersExperimentInfo(),
                    extractTypesExperimentInfo(),
                    false
            );
            return experimentInfoTableIO.toEntities(table);
        } catch (Exception e) {
            PaintLogger.errorf("Failed to read %s : %s",  EXPERIMENT_INFO_CSV, friendlyMessage(e));
            return null;
        }
    }


    /**
     * Writes an {@code Experiment Info.csv}. A file that already exists is written back in the
     * format it had: semicolons and decimal commas if it was saved that way by Excel with Dutch
     * regional settings, so that Excel keeps opening it properly; otherwise, and for a new file,
     * commas and points.
     */
    public static void writeSpecificExperimentInfoFile(Path file, Table table) {
        ExperimentInfoTableIO experimentInfoTableIO = new ExperimentInfoTableIO();
        try {
            char separator = Files.exists(file) ? TextFiles.separatorOf(file) : ',';
            experimentInfoTableIO.writeCsv(table, file, separator);
        } catch (Exception e) {
            PaintLogger.errorf("Failed to write %s : %s", file, friendlyMessage(e));
        }
    }

    public static void writeSpecificExperimentInfoFile(Path file, List<ExperimentInfo> list) {
        ExperimentInfoTableIO experimentInfoTableIO = new ExperimentInfoTableIO();
        writeSpecificExperimentInfoFile(file, experimentInfoTableIO.toTable(list));
    }


    // =====================================================================
    //  RECORDINGS
    // =====================================================================

    public static List<Recording> readRecordings(Path experimentPath) {
        RecordingsTableIO recordingsTableIO = new RecordingsTableIO();
        try {
            Table table = recordingsTableIO.readCsvWithSchema(
                    experimentPath.resolve(RECORDINGS_CSV),
                    extractHeadersRecording(),
                    extractTypesRecording(),
                    false
            );
            return recordingsTableIO.toEntities(table);
        } catch (Exception e) {
            PaintLogger.errorf("Failed to read %s : %s", RECORDINGS_CSV, friendlyMessage(e));
            return null;
        }
    }

    public static Table readRecordingsTable(Path experimentPath) {
        RecordingsTableIO recordingsTableIO = new RecordingsTableIO();
        try {
            return recordingsTableIO.readCsvWithSchema(
                    experimentPath.resolve(RECORDINGS_CSV),
                    extractHeadersRecording(),
                    extractTypesRecording(),
                    false
            );
        } catch (Exception e) {
            PaintLogger.errorf("Failed to read %s : %s", RECORDINGS_CSV, friendlyMessage(e));
            return null;
        }
    }

    public static void writeRecordings(Path experimentPath, List<Recording> list) {
        try {
            writeSpecificRecordingsFile(experimentPath.resolve(RECORDINGS_CSV), list);
        } catch (Exception e) {
            PaintLogger.errorf("Failed to write %s : %s", RECORDINGS_CSV, friendlyMessage(e));
        }
    }

    public static void writeSpecificRecordingsFile(Path file, Table table) {
        RecordingsTableIO recordingsTableIO = new RecordingsTableIO();
        try {
            recordingsTableIO.writeCsv(table, file);
        } catch (Exception e) {
            PaintLogger.errorf("Failed to write %s : %s", file, friendlyMessage(e));
        }
    }

    public static void writeSpecificRecordingsFile(Path file, List<Recording> list) {
        writeSpecificRecordingsFile(file, new RecordingsTableIO().toTable(list));
    }

    // =====================================================================
    //  SQUARES
    // =====================================================================

    public static Table readSquaresTable(Path experimentPath) {
        SquaresTableIO squaresTableIO = new SquaresTableIO();
        try {
            return squaresTableIO.readCsvWithSchema(
                    experimentPath.resolve(SQUARES_CSV),
                    extractHeadersSquare(),
                    extractTypesSquare(),
                    false
            );
        } catch (Exception e) {
            PaintLogger.errorf("Failed to read %s : %s", SQUARES_CSV, friendlyMessage(e));
            return null;
        }
    }

    public static void writeSquares(Path experimentPath, Table table) {
        try {
            writeSpecificSquaresFile(experimentPath.resolve(SQUARES_CSV), table);
        } catch (Exception e) {
            PaintLogger.errorf("Failed to write %s : %s", SQUARES_CSV, friendlyMessage(e));
        }
    }

    public static void writeSpecificSquaresFile(Path file, Table table) {
        SquaresTableIO squaresTableIO = new SquaresTableIO();
        try {
            squaresTableIO.writeCsv(table, file);
        } catch (Exception e) {
            PaintLogger.errorf("Failed to write %s : %s", file, friendlyMessage(e));
        }
    }

    public static List<Square> squareTableToList(Table table) {
        return new SquaresTableIO().toEntities(table);
    }

    public static Table squareListToTable(List<Square> squares) {
        return new SquaresTableIO().toTable(squares);
    }

    public static Table newEmptySquareTable() {
        return new SquaresTableIO().emptyTable();
    }

    public static void appendSquareTableInPlace(Table target, Table source) {
        new SquaresTableIO().appendInPlace(target, source);
    }


    // =====================================================================
    //  TRACKS
    // =====================================================================

    public static Table readTracksTable(Path experimentPath) {
        TracksTableIO tracksTableIO = new TracksTableIO();
        try {
            return tracksTableIO.readCsvWithSchema(
                    experimentPath.resolve(TRACKS_CSV),
                    extractHeadersTrack(),
                    extractTypesTrack(),
                    false
            );
        } catch (Exception e) {
            PaintLogger.errorf("Failed to read %s : %s", TRACKS_CSV, friendlyMessage(e));
            return null;
        }
    }

    public static void writeTracks(Path experimentPath, Table table) {
        try {
            writeSpecificTracksFile(experimentPath.resolve(TRACKS_CSV), table);
        } catch (Exception e) {
            PaintLogger.errorf("Failed to write %s : %s", TRACKS_CSV, friendlyMessage(e));
        }
    }

    public static void writeSpecificTracksFile(Path file, Table table) {
        TracksTableIO tracksTableIO = new TracksTableIO();
        try {
            tracksTableIO.writeCsv(table, file);
        } catch (Exception e) {
            PaintLogger.errorf("Failed to write %s : %s",  file, friendlyMessage(e));
        }
    }

    public static List<Track> trackTableToList(Table table) {
        return new TracksTableIO().toEntities(table);
    }

    public static Table trackListToTable(List<Track> tracks) {
        return new TracksTableIO().toTable(tracks);
    }

    public static Table newEmptyTrackTable() {
        return new TracksTableIO().emptyTable();
    }

    public static void appendTrackTableInPlace(Table target, Table source) {
        new TracksTableIO().appendInPlace(target, source);
    }
}