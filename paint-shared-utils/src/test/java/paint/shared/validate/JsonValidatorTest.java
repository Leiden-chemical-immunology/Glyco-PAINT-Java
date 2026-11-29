package paint.shared.validate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests {@link JsonValidator}, which is what stands between a hand-edited configuration file
 * and a confusing failure deep in the pipeline. It must reject malformed JSON with a useful
 * message, and never throw.
 */
class JsonValidatorTest {

    private static Path write(Path dir, String name, String content) throws IOException {
        Path file = dir.resolve(name);
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    @Test
    @DisplayName("well-formed JSON is accepted")
    void wellFormedJsonIsValid(@TempDir Path dir) throws IOException {
        Path file = write(dir, "good.json",
                "{ \"Generate Squares\": { \"Number of Squares in Recording\": 400 } }");

        JsonValidator.Result result = JsonValidator.validate(file);

        assertTrue(result.valid, "well-formed JSON should validate");
        assertNull(result.error, "a valid result carries no error");
    }

    @Test
    @DisplayName("a trailing comma is rejected — the classic hand-edit mistake")
    void trailingCommaIsRejected(@TempDir Path dir) throws IOException {
        Path file = write(dir, "trailing-comma.json",
                "{ \"a\": 1, \"b\": 2, }");

        JsonValidator.Result result = JsonValidator.validate(file);

        assertFalse(result.valid, "a trailing comma is not strict JSON and must be rejected");
        assertNotNull(result.error, "a rejection must explain itself");
    }

    @Test
    @DisplayName("an unterminated object is rejected")
    void unterminatedObjectIsRejected(@TempDir Path dir) throws IOException {
        Path file = write(dir, "unterminated.json", "{ \"a\": 1");

        JsonValidator.Result result = JsonValidator.validate(file);

        assertFalse(result.valid);
        assertNotNull(result.error);
    }

    @Test
    @DisplayName("an empty file is rejected rather than silently treated as empty config")
    void emptyFileIsRejected(@TempDir Path dir) throws IOException {
        Path file = write(dir, "empty.json", "");

        JsonValidator.Result result = JsonValidator.validate(file);

        assertFalse(result.valid, "an empty file is not a valid JSON object");
    }

    @Test
    @DisplayName("a missing file is reported, not thrown")
    void missingFileIsReported(@TempDir Path dir) {
        JsonValidator.Result result = JsonValidator.validate(dir.resolve("no-such-file.json"));

        assertFalse(result.valid, "a missing file must be invalid");
        assertNotNull(result.error, "a missing file must explain itself rather than throw");
    }

    @Test
    @DisplayName("a typing error gives the line where reading stopped, and its text")
    void typingErrorGivesLineAndText(@TempDir Path dir) throws IOException {
        // A comma is missing at the end of line 2, so reading stops on line 3.
        Path file = write(dir, "missing-comma.json",
                "{\n  \"a\": 1\n  \"b\": 2\n}\n");

        JsonValidator.Result result = JsonValidator.validate(file);

        assertFalse(result.valid);
        assertEquals(3, result.line, "the line where reading stopped");
        assertEquals("\"b\": 2", result.lineText.trim(), "the text of that line");
    }

    @Test
    @DisplayName("a failure that is not tied to a line gives no line")
    void failureWithoutLineGivesNoLine(@TempDir Path dir) throws IOException {
        Path file = write(dir, "empty.json", "");

        JsonValidator.Result result = JsonValidator.validate(file);

        assertFalse(result.valid);
        assertEquals(0, result.line);
        assertNull(result.lineText);
    }
}
