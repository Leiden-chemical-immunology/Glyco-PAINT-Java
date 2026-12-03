package paint.ui.dialogs;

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
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;

/**
 * Pins what happens at the start of a run with the project's {@code Recording} section: when it
 * is missing or incomplete (also in a new project) the user is asked, and Yes and No decide what
 * happens to the file and the run; when a value is not valid the run is refused until the file
 * is corrected. The dialogs are replaced by stand-ins, so the test runs headless.
 */
@DisplayName("RecordingSettingsCheck — asking before the Recording settings are added")
class RecordingSettingsCheckTest {

    private static final Predicate<String> NEVER_RETRY = message -> false;

    private final List<String> asked = new ArrayList<>();

    private static Path writeConfig(Path projectDir, String json) throws IOException {
        Path file = projectDir.resolve(PAINT_CONFIGURATION_JSON);
        Files.write(file, json.getBytes(StandardCharsets.UTF_8));
        PaintConfig.reinitialise(projectDir);
        return file;
    }

    private static String text(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("a missing section: the user is asked, with what would be assumed")
    void missingSectionIsAsked(@TempDir Path projectDir) throws IOException {
        writeConfig(projectDir, "{ \"General\": { \"Log Level\": \"INFO\" } }");

        RecordingSettingsCheck.confirm(projectDir, message -> { asked.add(message); return false; }, NEVER_RETRY);

        assertEquals(1, asked.size());
        assertTrue(asked.get(0).contains("has no Recording section"));
        assertTrue(asked.get(0).matches("(?s).*Pixel Size +0\\.1603251 µm.*"));
        assertTrue(asked.get(0).contains("Glyco-PAINT assumes your recordings were made with"));
        assertTrue(asked.get(0).endsWith("Is this correct? Yes adds these values to Paint Configuration.json."));
    }

    @Test
    @DisplayName("Yes: the missing settings are written and the run continues")
    void yesWritesAndContinues(@TempDir Path projectDir) throws IOException {
        Path file = writeConfig(projectDir, "{ \"Recording\": { \"Pixel Size\": 0.16028 } }");

        boolean goOn = RecordingSettingsCheck.confirm(projectDir, message -> true, NEVER_RETRY);

        assertTrue(goOn);
        String written = text(file);
        assertTrue(written.contains("\"Standard Number of Frames\": 2000"));
        assertTrue(written.contains("\"Default Image File Type\": \".nd2\""));
        assertTrue(written.contains("\"Pixel Size\": 0.16028"), "an existing value is kept");
    }

    @Test
    @DisplayName("No: the run stops and nothing is written")
    void noStopsAndWritesNothing(@TempDir Path projectDir) throws IOException {
        Path file = writeConfig(projectDir, "{ \"General\": { \"Log Level\": \"INFO\" } }");
        byte[] before = Files.readAllBytes(file);

        boolean goOn = RecordingSettingsCheck.confirm(projectDir, message -> false, NEVER_RETRY);

        assertFalse(goOn);
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @Test
    @DisplayName("a complete section: nothing is asked and the run continues")
    void completeSectionIsNotAsked(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        RecordingConfig.addMissingSettings();

        boolean goOn = RecordingSettingsCheck.confirm(projectDir, message -> { asked.add(message); return false; },
                                                      NEVER_RETRY);

        assertTrue(goOn);
        assertTrue(asked.isEmpty());
    }

    @Test
    @DisplayName("a new project is asked too")
    void newProjectIsAsked(@TempDir Path projectDir) {
        PaintConfig.reinitialise(projectDir);

        boolean goOn = RecordingSettingsCheck.confirm(projectDir, message -> { asked.add(message); return true; },
                                                      NEVER_RETRY);

        assertTrue(goOn);
        assertEquals(1, asked.size());
        assertTrue(RecordingConfig.missingSettings().isEmpty(), "Yes completed the section");
    }

    @Test
    @DisplayName("a value that is not valid: the problem is shown, Cancel refuses the run and writes nothing")
    void invalidValueRefusesTheRun(@TempDir Path projectDir) throws IOException {
        Path file = writeConfig(projectDir, "{ \"Recording\": { \"Pixel Size\": 0 } }");
        byte[] before = Files.readAllBytes(file);
        List<String> shown = new ArrayList<>();

        boolean goOn = RecordingSettingsCheck.confirm(projectDir, message -> { asked.add(message); return true; },
                                                      message -> { shown.add(message); return false; });

        assertFalse(goOn);
        assertEquals(1, shown.size());
        assertTrue(shown.get(0).contains("Pixel Size is 0; it must be a number more than 0."));
        assertTrue(shown.get(0).contains("Until it is corrected, nothing is started."));
        assertTrue(asked.isEmpty(), "nothing is added while a value is not valid");
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @Test
    @DisplayName("a value that is not valid: after correcting the file, Try Again reads it again and the run goes on")
    void tryAgainAfterCorrecting(@TempDir Path projectDir) throws IOException {
        Path file = writeConfig(projectDir, "{ \"Recording\": { \"Pixel Size\": 0 } }");
        String corrected = "{ \"Recording\": { \"Standard Number of Frames\": 2000, \"Frame Interval\": 0.05,"
                + " \"Pixel Size\": 0.1603251, \"Image Width\": 512, \"Image Height\": 512,"
                + " \"Default Image File Type\": \".nd2\" } }";

        boolean goOn = RecordingSettingsCheck.confirm(projectDir, message -> { asked.add(message); return false; },
                message -> {
                    try {
                        Files.write(file, corrected.getBytes(StandardCharsets.UTF_8));   // the user corrects the file
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                    return true;                                                         // and chooses Try Again
                });

        assertTrue(goOn);
        assertTrue(asked.isEmpty());
        assertEquals(0.1603251, new RecordingConfig().getPixelSize(), 0, "the corrected file is in use");
    }

    @Test
    @DisplayName("in the dialog, the settings become a table: name and value in their own columns")
    void dialogShowsSettingsAsTable() {
        String html = RecordingSettingsCheck.asHtml(
                "Glyco-PAINT assumes:\nFrame Interval   0.05 s\nPixel Size       0.1603251 µm\n\nIs this correct?");

        assertTrue(html.contains("<tr><td>Frame Interval</td><td style='padding-left:12px'>0.05 s</td></tr>"), html);
        assertTrue(html.contains("<tr><td>Pixel Size</td><td style='padding-left:12px'>0.1603251 µm</td></tr>"), html);
        assertTrue(html.startsWith("<html>Glyco-PAINT assumes:<br><table"), html);
        assertTrue(html.endsWith("</table><br>Is this correct?<br></html>"), html);
    }
}
