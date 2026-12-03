/*
 * Copyright (c) 2026 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.fiji.trackmate;

import ij.ImagePlus;
import ij.measure.Calibration;
import loci.formats.ImageReader;
import loci.formats.MetadataTools;
import loci.formats.meta.IMetadata;
import ome.units.UNITS;
import ome.units.quantity.Length;
import ome.units.quantity.Time;
import paint.shared.validate.RecordingProperties;

import java.nio.file.Path;
import java.util.Locale;

/**
 * Reads the properties of a recording that {@code RecordingCheck} compares with the
 * configuration: number of frames, image size, pixel size and frame interval.
 * <p>
 * Two ways, giving the same values:
 * <ul>
 *   <li>{@link #fromFile} reads only the header of the file, with Bio-Formats: quick enough to
 *       check every recording before a run starts (about 0.3 s for an ND2).</li>
 *   <li>{@link #fromImage} reads the calibration of an image Fiji has opened, which is what
 *       TrackMate then works with.</li>
 * </ul>
 * The frame interval is the one stored in the file if there is one, otherwise the average over
 * the time stamps of the frames, as Fiji does. ND2 files from NIS-Elements store no interval, only
 * time stamps.
 */
public final class RecordingHeaderReader {

    private RecordingHeaderReader() {
    }

    /**
     * Reads the header of a recording file.
     *
     * @param file the ND2 or TIFF file
     * @return the properties; the name is the file name without extension
     * @throws IllegalStateException if the file cannot be read
     */
    public static RecordingProperties fromFile(Path file) {
        final String fileName = file.getFileName().toString();
        final String name     = fileName.contains(".") ? fileName.substring(0, fileName.lastIndexOf('.')) : fileName;
        try (ImageReader reader = new ImageReader()) {
            final IMetadata meta = MetadataTools.createOMEXMLMetadata();
            reader.setMetadataStore(meta);
            reader.setId(file.toString());

            final Length physicalSize = meta.getPixelsPhysicalSizeX(0);
            final Number pixelSize    = physicalSize == null ? null : physicalSize.value(UNITS.MICROMETER);

            return new RecordingProperties(name, reader.getSizeT(), reader.getSizeX(), reader.getSizeY(),
                                           positiveOrNull(pixelSize), frameInterval(meta));
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), e);
        }
    }

    /** The stored interval, or the average over the time stamps; {@code null} if neither is there. */
    private static Double frameInterval(IMetadata meta) {
        final Time increment = meta.getPixelsTimeIncrement(0);
        if (increment != null && increment.value(UNITS.SECOND) != null) {
            return positiveOrNull(increment.value(UNITS.SECOND));
        }
        Double first = null;
        Double last  = null;
        int    count = 0;
        for (int plane = 0; plane < meta.getPlaneCount(0); plane++) {
            final Time deltaT = meta.getPlaneDeltaT(0, plane);
            if (deltaT == null || deltaT.value(UNITS.SECOND) == null) {
                continue;
            }
            final double t = deltaT.value(UNITS.SECOND).doubleValue();
            if (first == null) {
                first = t;
            }
            last = t;
            count++;
        }
        return count > 1 ? positiveOrNull((last - first) / (count - 1)) : null;
    }

    /**
     * Reads the calibration of an opened recording.
     *
     * @param name the recording, for messages
     * @param imp  the opened image
     */
    public static RecordingProperties fromImage(String name, ImagePlus imp) {
        final Calibration cal = imp.getCalibration();
        final Double pixelSize = cal.scaled() ? toMicrons(cal.pixelWidth, cal.getUnit()) : null;
        final Double interval  = cal.frameInterval > 0 ? toSeconds(cal.frameInterval, cal.getTimeUnit()) : null;
        return new RecordingProperties(name, imp.getNFrames(), imp.getWidth(), imp.getHeight(), pixelSize, interval);
    }

    private static Double toMicrons(double value, String unit) {
        final String u = unit == null ? "" : unit.trim().toLowerCase(Locale.ROOT);
        switch (u) {
            case "micron": case "microns": case "µm": case "um": case "μm":
                return positiveOrNull(value);
            case "nm": case "nanometer": case "nanometers":
                return positiveOrNull(value / 1000.0);
            case "mm": case "millimeter": case "millimeters":
                return positiveOrNull(value * 1000.0);
            default:
                return null;        // "pixel", or no unit of length: not calibrated
        }
    }

    private static Double toSeconds(double value, String unit) {
        final String u = unit == null ? "" : unit.trim().toLowerCase(Locale.ROOT);
        switch (u) {
            case "ms": case "msec": case "millisecond": case "milliseconds":
                return positiveOrNull(value / 1000.0);
            case "min": case "minute": case "minutes":
                return positiveOrNull(value * 60.0);
            case "s": case "sec": case "second": case "seconds": case "":
                return positiveOrNull(value);
            default:
                return null;
        }
    }

    private static Double positiveOrNull(Number value) {
        return value == null || value.doubleValue() <= 0 ? null : value.doubleValue();
    }
}
