package paint.shared.io;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.objects.ExperimentInfo;
import paint.shared.utils.CsvUtils;
import paint.shared.utils.NumberInput;
import paint.shared.utils.TextFiles;
import paint.shared.validate.ConditionConsistencyChecker;
import paint.shared.validate.ExperimentInfoValidator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintFileNames.EXPERIMENT_INFO_CSV;

/**
 * Pins that an {@code Experiment Info.csv} saved by Excel with Dutch regional settings is read as
 * well as one in the app's own format: semicolons between the columns and a decimal comma in the
 * numbers. The separator is taken from the header line, whose column names contain neither; a
 * file with commas is read exactly as before. Writing the file back keeps the format it had.
 */
@DisplayName("CSV files from a Dutch Excel — semicolons and decimal commas")
class SemicolonCsvTest {

    private static final String COMMA =
            "Experiment Name,Recording Name,Condition Number,Replicate Number,Probe Name,Probe Type,"
                    + "Cell Type,Adjuvant,Concentration,Process Flag,Threshold\n"
                    + "230412,230412-Exp-1-A1-1,1,1,\"2,3SL\",Simple,CHO,No,0.5,TRUE,5\n"
                    + "230412,230412-Exp-1-A1-2,1,2,\"2,3SL\",Simple,CHO,No,0.5,FALSE,7.5\n";

    /** The same, as a Dutch Excel saves it; "2,3SL" needs no quotes there. */
    private static final String SEMICOLON =
            "Experiment Name;Recording Name;Condition Number;Replicate Number;Probe Name;Probe Type;"
                    + "Cell Type;Adjuvant;Concentration;Process Flag;Threshold\n"
                    + "230412;230412-Exp-1-A1-1;1;1;2,3SL;Simple;CHO;No;0,5;TRUE;5\n"
                    + "230412;230412-Exp-1-A1-2;1;2;2,3SL;Simple;CHO;No;0,5;FALSE;7,5\n";

    private static Path experiment(Path dir, String name, String content) throws IOException {
        Path experimentDir = Files.createDirectories(dir.resolve(name));
        Files.write(experimentDir.resolve(EXPERIMENT_INFO_CSV), content.getBytes(StandardCharsets.UTF_8));
        return experimentDir;
    }

    @Test
    @DisplayName("the separator is taken from the header line, also behind an Excel BOM")
    void separatorFromHeader(@TempDir Path dir) throws IOException {
        assertEquals(',', TextFiles.separatorOf(experiment(dir, "c", COMMA).resolve(EXPERIMENT_INFO_CSV)));
        assertEquals(';', TextFiles.separatorOf(experiment(dir, "s", SEMICOLON).resolve(EXPERIMENT_INFO_CSV)));
        assertEquals(';', TextFiles.separatorOf(experiment(dir, "b", "﻿" + SEMICOLON).resolve(EXPERIMENT_INFO_CSV)));
    }

    @Test
    @DisplayName("a header with both separators is refused")
    void mixedHeader(@TempDir Path dir) throws IOException {
        Path file = experiment(dir, "m", "Experiment Name;Recording Name,Condition Number\n").resolve(EXPERIMENT_INFO_CSV);
        assertThrows(IOException.class, () -> TextFiles.separatorOf(file));
    }

    @Test
    @DisplayName("numbers in a CSV: a decimal comma is read as a point; NaN and 1E-3 as before")
    void csvNumbers() {
        assertEquals(0.5,  NumberInput.parseCsvDouble("0,5"));
        assertEquals(0.5,  NumberInput.parseCsvDouble("0.5"));
        assertEquals(1e-3, NumberInput.parseCsvDouble("1E-3"));
        assertTrue(Double.isNaN(NumberInput.parseCsvDouble("NaN")), "NaN, as written for a Tau that could not be fitted");
        assertThrows(NumberFormatException.class, () -> NumberInput.parseCsvDouble("1,000.5"));
        assertThrows(NumberFormatException.class, () -> NumberInput.parseCsvDouble("abc"));
    }

    @Test
    @DisplayName("read: the semicolon file gives exactly what the comma file gives")
    void readsTheSame(@TempDir Path dir) throws IOException {
        List<ExperimentInfo> comma     = MainIOInterface.readExperimentInfo(experiment(dir, "c", COMMA));
        List<ExperimentInfo> semicolon = MainIOInterface.readExperimentInfo(experiment(dir, "s", SEMICOLON));

        assertEquals(comma.size(), semicolon.size());
        for (int i = 0; i < comma.size(); i++) {
            assertEquals(comma.get(i).toString(), semicolon.get(i).toString(), "row " + i);
        }
        assertEquals(0.5, semicolon.get(0).getConcentration(), 0);
        assertEquals(7.5, semicolon.get(1).getThreshold(), 0);
        assertEquals("2,3SL", semicolon.get(0).getProbeName());
    }

    @Test
    @DisplayName("validation, consistency check and the Process Flag count accept the semicolon file")
    void checksAccept(@TempDir Path dir) throws IOException {
        Path file = experiment(dir, "s", SEMICOLON).resolve(EXPERIMENT_INFO_CSV);

        assertTrue(new ExperimentInfoValidator().validate(file.toFile(), true).isValid(),
                   String.valueOf(new ExperimentInfoValidator().validate(file.toFile(), true).getErrors()));
        assertTrue(ConditionConsistencyChecker.check(file.toFile()).isValid(),
                   String.valueOf(ConditionConsistencyChecker.check(file.toFile()).getErrors()));
        assertEquals(1, CsvUtils.countProcessed(file));
    }

    @Test
    @DisplayName("writing back keeps the format of the file: semicolons and decimal commas stay")
    void writeBackKeepsTheFormat(@TempDir Path dir) throws IOException {
        Path experimentDir = experiment(dir, "s", SEMICOLON);
        Path file          = experimentDir.resolve(EXPERIMENT_INFO_CSV);

        List<ExperimentInfo> infos = MainIOInterface.readExperimentInfo(experimentDir);
        infos.get(0).setThreshold(12.5);
        MainIOInterface.writeSpecificExperimentInfoFile(file, infos);

        assertEquals(';', TextFiles.separatorOf(file));
        String written = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        assertTrue(written.contains("12,500"), written);
        assertTrue(written.contains("2,3SL"), written);
        assertEquals(12.5, MainIOInterface.readExperimentInfo(experimentDir).get(0).getThreshold(), 0);
    }

    @Test
    @DisplayName("writing a comma file, or a new file, gives commas and points as before")
    void writeCommaAsBefore(@TempDir Path dir) throws IOException {
        Path experimentDir = experiment(dir, "c", COMMA);
        Path file          = experimentDir.resolve(EXPERIMENT_INFO_CSV);

        MainIOInterface.writeSpecificExperimentInfoFile(file, MainIOInterface.readExperimentInfo(experimentDir));
        assertEquals(',', TextFiles.separatorOf(file));
        assertTrue(new String(Files.readAllBytes(file), StandardCharsets.UTF_8).contains("0.500"));

        Path fresh = experimentDir.resolve("new.csv");
        MainIOInterface.writeSpecificExperimentInfoFile(fresh, MainIOInterface.readExperimentInfo(experimentDir));
        assertEquals(',', TextFiles.separatorOf(fresh));
    }
}
