package paint.fiji.trackmate;

import ij.IJ;
import ij.ImagePlus;
import ij.measure.Calibration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import paint.shared.validate.RecordingProperties;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Pins how the properties of a recording are read: from the file header before a run (quick, no
 * pixels read), and from the opened image as a safety net. Both must give the values TrackMate
 * works with: pixel size in µm, frame interval in s, and nothing where the file has none.
 */
@DisplayName("RecordingHeaderReader — frames, size, pixel size and frame interval of a recording")
class RecordingHeaderReaderTest {

    @Test
    @DisplayName("from the file header: the calibrated crop of 221012-Exp-1-A1-1")
    void fromFile() throws Exception {
        Path crop = Path.of(getClass().getResource("/trackmate-reference/221012-Exp-1-A1-1-crop.tif").toURI());

        RecordingProperties properties = RecordingHeaderReader.fromFile(crop);

        assertEquals("221012-Exp-1-A1-1-crop", properties.name());
        assertEquals(500, properties.numberOfFrames());
        assertEquals(64,  properties.width());
        assertEquals(64,  properties.height());
        assertEquals(0.160325, properties.pixelSize(),     1e-6);
        assertEquals(0.05002,  properties.frameInterval(), 1e-5);
    }

    private static ImagePlus image(int frames) {
        return IJ.createImage("REC", "16-bit black", 32, 24, 1, 1, frames);
    }

    @Test
    @DisplayName("from the opened image: calibrated in µm and s")
    void fromCalibratedImage() {
        ImagePlus   imp = image(10);
        Calibration cal = imp.getCalibration();
        cal.pixelWidth    = 0.160325;
        cal.pixelHeight   = 0.160325;
        cal.setUnit("micron");
        cal.frameInterval = 0.05002;
        cal.setTimeUnit("sec");

        RecordingProperties properties = RecordingHeaderReader.fromImage("REC", imp);

        assertEquals(10, properties.numberOfFrames());
        assertEquals(32, properties.width());
        assertEquals(24, properties.height());
        assertEquals(0.160325, properties.pixelSize(),     1e-12);
        assertEquals(0.05002,  properties.frameInterval(), 1e-12);
    }

    @Test
    @DisplayName("from the opened image: other units are converted to µm and s")
    void otherUnitsAreConverted() {
        ImagePlus   imp = image(10);
        Calibration cal = imp.getCalibration();
        cal.pixelWidth    = 160.325;
        cal.setUnit("nm");
        cal.frameInterval = 50.02;
        cal.setTimeUnit("ms");

        RecordingProperties properties = RecordingHeaderReader.fromImage("REC", imp);

        assertEquals(0.160325, properties.pixelSize(),     1e-12);
        assertEquals(0.05002,  properties.frameInterval(), 1e-12);
    }

    @Test
    @DisplayName("from the opened image: not calibrated gives no pixel size and no frame interval")
    void notCalibrated() {
        ImagePlus imp = image(10);      // 1 pixel per pixel, no frame interval

        RecordingProperties properties = RecordingHeaderReader.fromImage("REC", imp);

        assertNull(properties.pixelSize());
        assertNull(properties.frameInterval());
    }
}
