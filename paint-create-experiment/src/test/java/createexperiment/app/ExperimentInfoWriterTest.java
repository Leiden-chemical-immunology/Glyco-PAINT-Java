package createexperiment.app;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.io.MainIOInterface;
import paint.shared.objects.ExperimentInfo;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Pins the {@code Experiment Info.csv} that Create Experiment writes. It used to write the
 * recording name with its {@code .nd2} extension, so that TrackMate then looked for
 * {@code ….nd2.nd2}, and it left the Experiment Name empty: a file from Create Experiment never
 * worked without being corrected by hand.
 */
@DisplayName("ExperimentInfoWriter — the Experiment Info.csv made by Create Experiment")
class ExperimentInfoWriterTest {

    private static List<ExperimentInfo> export(Path projectDir, String... fileNames) throws IOException {
        Path experimentDir = projectDir.resolve("221012");
        List<File> recordings = new java.util.ArrayList<>();
        for (String name : fileNames) {
            recordings.add(new File("/images/221012/" + name));
        }
        ExperimentInfoWriter.exportExperimentInfo(experimentDir, recordings);
        return MainIOInterface.readExperimentInfo(experimentDir);
    }

    @Test
    @DisplayName("the recording name is written without its extension")
    void nameWithoutExtension(@TempDir Path projectDir) throws IOException {
        List<ExperimentInfo> infos = export(projectDir, "221012-Exp-1-A1-1.nd2");

        assertEquals("221012-Exp-1-A1-1", infos.get(0).getRecordingName());
        assertNull(infos.get(0).getImageFileExtension(), "nothing after the name in the file");
    }

    @Test
    @DisplayName("the Experiment Name is the name of the experiment folder")
    void experimentNameFilledIn(@TempDir Path projectDir) throws IOException {
        List<ExperimentInfo> infos = export(projectDir, "221012-Exp-1-A1-1.nd2");

        assertEquals("221012", infos.get(0).getExperimentName());
    }

    @Test
    @DisplayName("condition and replicate are read from .nd2, .tiff and .tif names alike")
    void conditionAndReplicate(@TempDir Path projectDir) throws IOException {
        List<ExperimentInfo> infos = export(projectDir,
                "221012-Exp-1-A1-2.nd2", "221012-Exp-3-B2-4.tiff", "221012-Exp-5-C1-6.tif", "something else.nd2");

        assertEquals(List.of(1, 3, 5, 0), infos.stream().map(ExperimentInfo::getConditionNumber).toList());
        assertEquals(List.of(2, 4, 6, 0), infos.stream().map(ExperimentInfo::getReplicateNumber).toList());
        assertEquals(List.of("221012-Exp-1-A1-2", "221012-Exp-3-B2-4", "221012-Exp-5-C1-6", "something else"),
                     infos.stream().map(ExperimentInfo::getRecordingName).toList());
    }
}
