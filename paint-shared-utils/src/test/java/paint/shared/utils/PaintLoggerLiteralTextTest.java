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
 * Pins that text passed to {@code errorf}, {@code warnf}, {@code infof} or {@code debugf}
 * without values is logged as it is.
 *
 * <p>Many callers log a message they did not write themselves: a validation message, a file
 * path, an exception message. A {@code %} in such a text used to be read as a format code: the
 * refusal "(Pixel Size, tolerance 0.1 %)." failed with "Conversion = ')'" and the TrackMate run
 * reported that error instead of the refusals.</p>
 */
@DisplayName("PaintLogger — text without values is logged as it is")
class PaintLoggerLiteralTextTest {

    private final List<String> logged = new ArrayList<>();

    @AfterEach
    void detachSink() {
        PaintLogger.clearSink();
    }

    private void capture() {
        PaintLogger.setSink(new PaintLogger.Sink() {
            @Override public void log(String line, Color color) { logged.add(line); }
            @Override public void print(String text) { }
        });
    }

    @Test
    @DisplayName("a % in the text is not read as a format code, at every level")
    void percentIsLiteral() {
        PaintLogger.setLevel("DEBUG");
        capture();
        try {
            PaintLogger.errorf("REC: pixel size 0.2100 µm, expected 0.1603 µm (Pixel Size, tolerance 0.1 %). Refused.");
            PaintLogger.warnf("REC: 71 frames, minimum 1600 (80 % of Standard Number of Frames 2000). Refused.");
            PaintLogger.infof("Saved: /Users/x/100% done/Recordings.csv");
            PaintLogger.debugf("50%");
        } finally {
            PaintLogger.clearSink();
            PaintLogger.setLevel("INFO");
        }

        assertTrue(logged.get(0).endsWith("(Pixel Size, tolerance 0.1 %). Refused."), logged.get(0));
        assertTrue(logged.get(1).endsWith("(80 % of Standard Number of Frames 2000). Refused."), logged.get(1));
        assertTrue(logged.get(2).endsWith("/Users/x/100% done/Recordings.csv"), logged.get(2));
        assertTrue(logged.stream().anyMatch(line -> line.endsWith(" 50%")), String.valueOf(logged));
    }

    @Test
    @DisplayName("with values, the text is a format pattern as before")
    void withValuesItIsAPattern() {
        capture();

        // %s for the number: the test must not depend on the regional settings of the computer
        // (a Dutch Windows machine writes %.1f of 12.5 as "12,5").
        PaintLogger.infof("%d recordings, %s %%", 3, "12.5");

        assertTrue(logged.get(0).endsWith("3 recordings, 12.5 %"), logged.get(0));
        assertEquals(1, logged.size());
    }
}
