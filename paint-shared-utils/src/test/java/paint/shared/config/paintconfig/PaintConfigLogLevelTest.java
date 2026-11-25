package paint.shared.config.paintconfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.utils.PaintLogger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;

/**
 * Pins how the log level is taken from {@code Log Level} in the {@code General} section of
 * {@code Paint Configuration.json}: the default, the valid values and an invalid value.
 *
 * <p>Runs against an isolated {@code @TempDir}, so no real user configuration is touched.</p>
 */
@DisplayName("PaintConfig — Log Level")
class PaintConfigLogLevelTest {

    @AfterEach
    void restoreLogLevel() {
        PaintLogger.setLevel("INFO");
    }

    private static String levelFor(Path projectDir, String json) throws IOException {
        Files.write(projectDir.resolve(PAINT_CONFIGURATION_JSON), json.getBytes(StandardCharsets.UTF_8));
        PaintConfig.reinitialise(projectDir);
        PaintConfig.applyLogLevel();
        return PaintLogger.getLevelName();
    }

    @Test
    @DisplayName("a missing key gives INFO, and INFO is written to the file")
    void missingKeyGivesInfo(@TempDir Path projectDir) throws IOException {
        assertEquals("INFO", levelFor(projectDir, "{ }"));
        String file = new String(Files.readAllBytes(projectDir.resolve(PAINT_CONFIGURATION_JSON)),
                                 StandardCharsets.UTF_8);
        assertTrue(file.contains("\"Log Level\": \"INFO\""));
    }

    @Test
    @DisplayName("the valid values are applied, in upper or lower case")
    void validValuesAreApplied(@TempDir Path projectDir) throws IOException {
        assertEquals("DEBUG", levelFor(projectDir, "{ \"General\": { \"Log Level\": \"DEBUG\" } }"));
        assertEquals("WARN",  levelFor(projectDir, "{ \"General\": { \"Log Level\": \"warn\" } }"));
        assertEquals("ERROR", levelFor(projectDir, "{ \"General\": { \"Log Level\": \"Error\" } }"));
        assertEquals("INFO",  levelFor(projectDir, "{ \"General\": { \"Log Level\": \"info\" } }"));
    }

    @Test
    @DisplayName("an invalid value gives INFO")
    void invalidValueGivesInfo(@TempDir Path projectDir) throws IOException {
        assertEquals("DEBUG", levelFor(projectDir, "{ \"General\": { \"Log Level\": \"DEBUG\" } }"));
        assertEquals("INFO",  levelFor(projectDir, "{ \"General\": { \"Log Level\": \"Chatty\" } }"));
    }
}
