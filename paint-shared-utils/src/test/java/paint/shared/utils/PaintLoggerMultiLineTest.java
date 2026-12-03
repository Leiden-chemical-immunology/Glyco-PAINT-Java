package paint.shared.utils;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins how a message of several lines is laid out: the first line gets the time and level, the
 * following lines start under the text of the first, so the message reads as one block. They
 * used to start at the left margin, under the time.
 */
@DisplayName("PaintLogger — a message of several lines reads as one block")
class PaintLoggerMultiLineTest {

    private final List<String> logged = new ArrayList<>();

    @AfterEach
    void detachSink() {
        PaintLogger.clearSink();
    }

    @Test
    @DisplayName("continuation lines start exactly under the text of the first line")
    void continuationLinesAreAligned() {
        PaintLogger.setSink(new PaintLogger.Sink() {
            @Override public void log(String line, Color color) { logged.add(line); }
            @Override public void print(String text) { }
        });

        PaintLogger.errorf("The section has a value that is not valid:%n%s%nNothing is started.", "Pixel Size is 0.");

        assertEquals(1, logged.size(), "one message");
        String[] lines = logged.get(0).split("\n");
        assertEquals(3, lines.length);

        String first  = lines[0];
        int    indent = first.indexOf("The section");
        assertTrue(first.matches("\\d\\d:\\d\\d:\\d\\d \\[ERROR] The section has a value that is not valid:"), first);
        assertEquals(" ".repeat(indent) + "Pixel Size is 0.", lines[1]);
        assertEquals(" ".repeat(indent) + "Nothing is started.", lines[2]);
    }

    @Test
    @DisplayName("a message of one line is unchanged")
    void singleLineIsUnchanged() {
        PaintLogger.setSink(new PaintLogger.Sink() {
            @Override public void log(String line, Color color) { logged.add(line); }
            @Override public void print(String text) { }
        });

        PaintLogger.infof("Just one line");

        assertTrue(logged.get(0).matches("\\d\\d:\\d\\d:\\d\\d \\[INFO ] Just one line"), logged.get(0));
    }
}
