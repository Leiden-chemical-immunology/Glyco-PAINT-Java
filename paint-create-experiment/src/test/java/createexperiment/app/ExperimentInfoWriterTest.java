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

    @Test
    @DisplayName("rows are sorted by condition, then replicate, then name; what cannot be read comes last")
    void sorted(@TempDir Path projectDir) throws IOException {
        // In the order a disk might return them (as seen for 230412).
        List<ExperimentInfo> infos = export(projectDir,
                "230412-Exp-2-A2-10.nd2", "230412-Exp-1-A1-5.nd2", "something else.nd2", "230412-Exp-5-A1-1a.nd2",
                "230412-Exp-2-A2-2.nd2", "230412-Exp-1-A1-1.nd2", "230412-Exp-5-A1-1.nd2", "another one.nd2");

        assertEquals(List.of("230412-Exp-1-A1-1", "230412-Exp-1-A1-5",
                             "230412-Exp-2-A2-2", "230412-Exp-2-A2-10",
                             "230412-Exp-5-A1-1", "230412-Exp-5-A1-1a",
                             "another one", "something else"),
                     infos.stream().map(ExperimentInfo::getRecordingName).toList());
    }

    @Test
    @DisplayName("a letter after the replicate number: the condition is still read, the replicate left 0")
    void letterAfterReplicate(@TempDir Path projectDir) throws IOException {
        List<ExperimentInfo> infos = export(projectDir, "230412-Exp-5-A1-1b.nd2");

        assertEquals(5, infos.get(0).getConditionNumber());
        assertEquals(0, infos.get(0).getReplicateNumber());
    }
}
