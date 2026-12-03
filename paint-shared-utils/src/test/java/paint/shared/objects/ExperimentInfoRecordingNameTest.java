package paint.shared.objects;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.io.MainIOInterface;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintFileNames.EXPERIMENT_INFO_CSV;

/**
 * Pins how the recording name in {@code Experiment Info.csv} is read when it carries an image
 * file extension, as files made by Create Experiment did: the name is the part without the
 * extension (that is what every output file uses), and the extension is kept, both to find
 * exactly that file and to write the row back as it was.
 *
 * <p>Only {@code .nd2}, {@code .tiff} and {@code .tif} count as an extension, in any case; a dot
 * elsewhere in a name, as in {@code 10.5nM}, does not.</p>
 */
@DisplayName("ExperimentInfo — the recording name with or without an image file extension")
class ExperimentInfoRecordingNameTest {

    private static ExperimentInfo named(String name) {
        ExperimentInfo info = new ExperimentInfo();
        info.setRecordingName(name);
        return info;
    }

    @Test
    @DisplayName("a name without extension is used as it is")
    void noExtension() {
        ExperimentInfo info = named("221012-Exp-1-A1-1");
        assertEquals("221012-Exp-1-A1-1", info.getRecordingName());
        assertNull(info.getImageFileExtension());
        assertEquals("221012-Exp-1-A1-1", info.getRecordingNameAsWritten());
    }

    @Test
    @DisplayName("a name with .nd2, .tiff or .tif: the name without it, the extension kept as written")
    void withExtension() {
        for (String extension : new String[]{".nd2", ".tiff", ".tif", ".ND2", ".TIF"}) {
            ExperimentInfo info = named("221012-Exp-1-A1-1" + extension);
            assertEquals("221012-Exp-1-A1-1", info.getRecordingName(), extension);
            assertEquals(extension, info.getImageFileExtension(), extension);
            assertEquals("221012-Exp-1-A1-1" + extension, info.getRecordingNameAsWritten(), extension);
        }
    }

    @Test
    @DisplayName("a dot that is not an image file extension is part of the name")
    void dotInName() {
        ExperimentInfo info = named("20261124-A1-SE-2,3SL-10.5nM-001");
        assertEquals("20261124-A1-SE-2,3SL-10.5nM-001", info.getRecordingName());
        assertNull(info.getImageFileExtension());
    }

    @Test
    @DisplayName("a row read from Experiment Info.csv follows the same rule")
    void fromRow() {
        ExperimentInfo info = new ExperimentInfo(Map.ofEntries(
                Map.entry("Experiment Name", "221012"), Map.entry("Recording Name", "221012-Exp-1-A1-1.nd2"),
                Map.entry("Condition Number", "1"), Map.entry("Replicate Number", "1"),
                Map.entry("Probe Name", "P"), Map.entry("Probe Type", "Simple"), Map.entry("Cell Type", "CHO"),
                Map.entry("Adjuvant", "No"), Map.entry("Concentration", "1"), Map.entry("Process Flag", "TRUE"),
                Map.entry("Threshold", "5")));
        assertEquals("221012-Exp-1-A1-1", info.getRecordingName());
        assertEquals(".nd2", info.getImageFileExtension());
    }

    @Test
    @DisplayName("reading and writing Experiment Info.csv keeps a name with extension as it was written")
    void roundTripKeepsTheExtension(@TempDir Path experimentDir) throws IOException {
        Files.write(experimentDir.resolve(EXPERIMENT_INFO_CSV), (
                "Experiment Name,Recording Name,Condition Number,Replicate Number,Probe Name,Probe Type,"
                        + "Cell Type,Adjuvant,Concentration,Process Flag,Threshold\n"
                        + "221012,221012-Exp-1-A1-1.nd2,1,1,P,Simple,CHO,No,1,TRUE,5\n"
                        + "221012,221012-Exp-1-A1-2,1,2,P,Simple,CHO,No,1,TRUE,5\n").getBytes(StandardCharsets.UTF_8));

        List<ExperimentInfo> infos = MainIOInterface.readExperimentInfo(experimentDir);
        assertEquals("221012-Exp-1-A1-1", infos.get(0).getRecordingName());

        MainIOInterface.writeSpecificExperimentInfoFile(experimentDir.resolve(EXPERIMENT_INFO_CSV), infos);
        String written = new String(Files.readAllBytes(experimentDir.resolve(EXPERIMENT_INFO_CSV)), StandardCharsets.UTF_8);
        assertTrue(written.contains("221012-Exp-1-A1-1.nd2,"), written);
        assertTrue(written.contains("221012-Exp-1-A1-2,"), written);
    }
}
