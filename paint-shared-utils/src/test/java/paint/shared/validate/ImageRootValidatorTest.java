package paint.shared.validate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.RecordingConfig;
import paint.shared.config.paintconfig.PaintConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintFileNames.EXPERIMENT_INFO_CSV;

/**
 * Pins that the recordings are checked against the assumptions before a TrackMate run starts:
 * every recording to be processed is checked, every problem is reported, and one refused
 * recording stops the whole run. The header reader is a stand-in, so no image files are needed.
 */
@DisplayName("ImageRootValidator — checking the recordings before the run")
class ImageRootValidatorTest {

    private static final String HEADER = "Experiment Name,Recording Name,Condition Number,Replicate Number,"
            + "Probe Name,Probe Type,Cell Type,Adjuvant,Concentration,Process Flag,Threshold\n";

    private final List<String> read = new ArrayList<>();

    /** A project with experiment E: recordings E-1 and E-2 processed, E-3 not. */
    private static Path[] project(Path dir) throws IOException {
        Path projectRoot = Files.createDirectories(dir.resolve("project"));
        Path imagesRoot  = Files.createDirectories(dir.resolve("images"));
        Files.createDirectories(projectRoot.resolve("E"));
        Files.createDirectories(imagesRoot.resolve("E"));
        Files.write(projectRoot.resolve("E").resolve(EXPERIMENT_INFO_CSV), (HEADER
                + "E,E-1,1,1,P,Simple,CHO,No,1,TRUE,5\n"
                + "E,E-2,1,2,P,Simple,CHO,No,1,TRUE,5\n"
                + "E,E-3,1,3,P,Simple,CHO,No,1,FALSE,5\n").getBytes(StandardCharsets.UTF_8));
        for (String name : new String[]{"E-1", "E-2", "E-3"}) {
            Files.createFile(imagesRoot.resolve("E").resolve(name + ".nd2"));
        }
        PaintConfig.reinitialise(projectRoot);
        RecordingConfig.addMissingSettings();
        return new Path[]{projectRoot, imagesRoot};
    }

    /** E-2 has 71 frames; the others match. */
    private Function<Path, RecordingProperties> reader() {
        return file -> {
            String name = file.getFileName().toString().replace(".nd2", "");
            read.add(name);
            int frames = name.equals("E-2") ? 71 : 2000;
            return new RecordingProperties(name, frames, 512, 512, 0.160325, 0.05002);
        };
    }

    @Test
    @DisplayName("one refused recording: it is reported, with what to do, and the run is stopped")
    void refusedRecordingStopsTheRun(@TempDir Path dir) throws IOException {
        Path[] roots = project(dir);

        ValidationResult result = ImageRootValidator.validateImageRoot(roots[0], roots[1], List.of("E"), reader());

        assertFalse(result.isValid());
        assertEquals(List.of(
                "[E] E-2: 71 frames, minimum 1600 (80 % of Standard Number of Frames 2000). Refused.",
                "1 recording refused; run stopped. Fix the file, or set Process Flag to false for it in "
                        + "Experiment Info.csv, and start again."), result.getErrors());
    }

    @Test
    @DisplayName("a recording with Process Flag false is not checked")
    void notProcessedIsNotChecked(@TempDir Path dir) throws IOException {
        Path[] roots = project(dir);

        ImageRootValidator.validateImageRoot(roots[0], roots[1], List.of("E"), reader());

        assertEquals(List.of("E-1", "E-2"), read);
    }

    @Test
    @DisplayName("warnings alone do not stop the run")
    void warningsDoNotStop(@TempDir Path dir) throws IOException {
        Path[] roots = project(dir);
        Function<Path, RecordingProperties> longer = file -> new RecordingProperties(
                file.getFileName().toString(), 2211, 512, 512, 0.160325, null);

        ValidationResult result = ImageRootValidator.validateImageRoot(roots[0], roots[1], List.of("E"), longer);

        assertTrue(result.isValid(), String.valueOf(result.getErrors()));
    }

    @Test
    @DisplayName("a file whose header cannot be read is refused, and the others are still checked")
    void unreadableHeader(@TempDir Path dir) throws IOException {
        Path[] roots = project(dir);
        Function<Path, RecordingProperties> broken = file -> {
            read.add(file.getFileName().toString());
            if (file.getFileName().toString().startsWith("E-1")) {
                throw new IllegalStateException("not an ND2 file");
            }
            return new RecordingProperties("E-2", 2000, 512, 512, 0.160325, 0.05002);
        };

        ValidationResult result = ImageRootValidator.validateImageRoot(roots[0], roots[1], List.of("E"), broken);

        assertFalse(result.isValid());
        assertEquals(2, read.size(), "E-2 is still checked");
        assertTrue(result.getErrors().get(0).startsWith("[E] E-1: the file cannot be read (not an ND2 file). Refused."),
                   result.getErrors().get(0));
    }
}
