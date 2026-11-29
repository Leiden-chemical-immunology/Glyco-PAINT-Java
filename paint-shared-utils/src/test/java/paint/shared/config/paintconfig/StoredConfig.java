package paint.shared.config.paintconfig;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;

/**
 * For tests: reads a value as it is stored in a project's {@code Paint Configuration.json} on
 * disk, without going through a getter.
 * <p>
 * A getter needs a default, and returns that default when the key is missing. A test that
 * wants to prove a value is really in the file therefore reads the file itself. (Passing an
 * impossible default such as {@code -1} to a getter would do the same, but the configuration
 * check reports any default that differs from the defaults list.)
 */
public final class StoredConfig {

    private StoredConfig() {}

    /**
     * @return the stored value, or {@code null} if the section or key is not in the file
     */
    public static JsonElement read(Path projectDir, String section, String key) throws IOException {
        String text = new String(Files.readAllBytes(projectDir.resolve(PAINT_CONFIGURATION_JSON)),
                                 StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        return root.has(section) ? root.getAsJsonObject(section).get(key) : null;
    }
}
