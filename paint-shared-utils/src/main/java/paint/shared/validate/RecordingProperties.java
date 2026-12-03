/*
 * Copyright (c) 2026 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.validate;

/**
 * What a recording is, as read from its file: the values {@link RecordingCheck} compares with
 * the {@code Recording} section of the configuration.
 *
 * @param name           the recording, for messages
 * @param numberOfFrames number of frames (time points)
 * @param width          number of pixels across
 * @param height         number of pixels down
 * @param pixelSize      size of one pixel in µm; {@code null} if the file has none (not
 *                       calibrated, or not in a unit of length)
 * @param frameInterval  time between frames in s; {@code null} if the file has none
 */
public record RecordingProperties(String name,
                                  int numberOfFrames,
                                  int width,
                                  int height,
                                  Double pixelSize,
                                  Double frameInterval) {
}
