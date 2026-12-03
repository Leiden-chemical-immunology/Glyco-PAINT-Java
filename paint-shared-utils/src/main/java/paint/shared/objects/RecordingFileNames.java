/*
 * Copyright (c) 2026 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.objects;

import java.util.Locale;

import static paint.shared.config.RecordingConfig.IMAGE_FILE_TYPES;

/**
 * Splits a recording name from an image file extension. Only {@code .nd2}, {@code .tiff} and
 * {@code .tif} count, in any case; a dot elsewhere in a name, as in {@code 10.5nM}, does not.
 */
public final class RecordingFileNames {

    private RecordingFileNames() {
    }

    /**
     * @return the image file extension at the end of the name, as written; {@code null} if none
     */
    public static String extensionOf(String name) {
        if (name == null) {
            return null;
        }
        final String lower = name.toLowerCase(Locale.ROOT);
        for (String extension : IMAGE_FILE_TYPES) {
            if (lower.endsWith(extension) && name.length() > extension.length()) {
                return name.substring(name.length() - extension.length());
            }
        }
        return null;
    }

    /**
     * @return the name without an image file extension at the end
     */
    public static String withoutExtension(String name) {
        final String extension = extensionOf(name);
        return extension == null ? name : name.substring(0, name.length() - extension.length());
    }
}
