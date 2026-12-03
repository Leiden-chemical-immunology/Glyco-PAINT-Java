/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.config.paintconfig;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import paint.shared.utils.PaintLogger;

import paint.shared.validate.JsonValidator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;
import static paint.shared.constants.PaintStringConstants.GENERAL;
import static paint.shared.constants.PaintStringConstants.LOG_LEVEL;

/**
 * Thin façade over a JSON-backed config store. Keeps the original public/static API intact.
 * <p>
 * Provides a high-level API (façade) for accessing and managing the central "Paint
 * Configuration.json" file.
 * </p>
 * <p>
 * The {@code PaintConfig} class serves as the primary entry point for reading and writing
 * application settings. It organizes configuration into sections (e.g., "Generate Squares",
 * "TrackMate") and supports case-insensitive key lookups. It ensures that default values are
 * populated if a configuration file is missing and handles reinitialization when switching
 * projects.
 * </p>
 * <ul>
 *   <li>Singleton-based access to application-wide configuration.</li>
 *   <li>Section-based organization of settings.</li>
 *   <li>Automatic default value population via {@link DefaultConfigLoader}.</li>
 *   <li>Fault-tolerant loading with automatic backup of invalid files.</li>
 *   <li>Case-insensitive key retrieval.</li>
 * </ul>
 */
public class PaintConfig {

    // ============================================================================
    // Singleton + Shared Resources
    // ============================================================================

    private static volatile PaintConfig INSTANCE;
    /* package */ static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path        path;
    private final ConfigStore store;
    private final JsonCase    jsonCase;
    /** What {@link #reportOnce} has reported for this reading of the file. */
    private final Set<String> reported = ConcurrentHashMap.newKeySet();

    private PaintConfig(Path path) {
        this.path     = path;
        this.jsonCase = new JsonCase();
        this.store    = new ConfigStore(path, GSON);
    }

    // ---------------------------------------------------------------------
    // Initialisation
    // ---------------------------------------------------------------------

    /** Initialize for a given project root (creates file if missing). */
    public static void initialise(Path projectPath) {
        Path configPath = projectPath.resolve(PAINT_CONFIGURATION_JSON);
        if (INSTANCE == null) {
            synchronized (PaintConfig.class) {
                if (INSTANCE == null) {
                    INSTANCE = new PaintConfig(configPath);
                    INSTANCE.store.ensureLoaded(() -> DefaultConfigLoader.loadDefaults(INSTANCE.store));
                    // Defensive: an existing config file may pre-date a key or be
                    // missing one. Add any absent default (existing values are kept)
                    // and persist once, so the file is always complete.
                    // Keys that were replaced are converted first, so that the backfill
                    // does not add the new key with its default beside the old one.
                    // Then whatever else the file holds that is not in use is marked as such.
                    boolean      migrated   = DefaultConfigLoader.migrateLegacyKeys(INSTANCE.store);
                    List<String> marked     = DefaultConfigLoader.markUnused(INSTANCE.store);
                    boolean      backfilled = DefaultConfigLoader.backfillMissing(INSTANCE.store);
                    for (String message : marked) {
                        PaintLogger.warnf("%s: %s", PAINT_CONFIGURATION_JSON, message);
                    }
                    if (migrated || !marked.isEmpty() || backfilled) {
                        INSTANCE.store.save();
                    }
                }
            }
        } else {
            Path expected = projectPath.resolve(PAINT_CONFIGURATION_JSON);
            if (!INSTANCE.path.equals(expected)) {
                PaintLogger.warnf("PaintConfig already initialised at %s (attempted reinit with %s)\n",
                                  INSTANCE.path, expected);
            }
        }
    }

    /**
     * Checks whether the project's {@code Paint Configuration.json} can be read, without
     * loading it and without changing anything on disk.
     * <p>
     * Meant to be called before {@link #reinitialise(Path)} at the start of a run: loading an
     * unreadable file moves it aside and continues on default values, which a run must not
     * do unnoticed.
     *
     * @param projectPath the project root
     * @return {@code null} if the file is valid JSON, or does not exist (it is then created
     *         with defaults on loading); otherwise the failed validation, with what is wrong
     */
    public static JsonValidator.Result findProblem(Path projectPath) {
        Path configPath = projectPath.resolve(PAINT_CONFIGURATION_JSON);
        if (!Files.exists(configPath)) {
            return null;
        }
        JsonValidator.Result result = JsonValidator.validate(configPath);
        return result.valid ? null : result;
    }

    /**
     * Logs an error about a value in the configuration file, once per reading of the file.
     * <p>
     * A value is checked wherever it is used, and settings are built more than once in a run
     * (per experiment, for instance), so without this the same mistake would be reported each
     * time. The file is read again at the start of each run, which makes this once per run.
     *
     * @param message the complete message
     */
    public static void reportOnce(String message) {
        if (instance().reported.add(message)) {
            PaintLogger.errorf("%s", message);
        }
    }

    /**
     * Logs a warning, once per reading of the file; the counterpart of {@link #reportOnce} for
     * something that is not an error.
     *
     * @param message the complete message
     */
    public static void warnOnce(String message) {
        if (instance().reported.add(message)) {
            PaintLogger.warnf("%s", message);
        }
    }

    // ---------------------------------------------------------------------
    // Sections that are asked for, and optional keys
    // ---------------------------------------------------------------------

    /**
     * The keys of a section that have a default but are not in the file. For a section that is
     * not completed without the user agreeing (the {@code Recording} section).
     *
     * @param section the section
     * @return key to default value, in the order of the defaults list; empty if none is missing
     */
    public static Map<String, String> missingKeys(String section) {
        final Map<String, String> missing = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry
                : DefaultConfigLoader.missingKeys(instance().store, section).entrySet()) {
            missing.put(entry.getKey(), entry.getValue().getAsString());
        }
        return missing;
    }

    /**
     * Writes the keys of a section that are not in the file, with their defaults, and saves.
     * Values already in the file are kept. For a section that is asked for, once the user has
     * agreed.
     *
     * @param section the section
     */
    public static void addMissingKeys(String section) {
        if (DefaultConfigLoader.addMissingKeys(instance().store, section)) {
            instance().save();
        }
    }

    /**
     * Reads an optional key: a key without a default, which is only in the file when the user
     * put it there.
     *
     * @return the value, or {@code null} if the key is not in the file
     */
    public static String getOptionalString(String section, String key) {
        checkKey(section, key, null);
        JsonObject sec = instance().getSection(section);
        if (sec != null) {
            String real = instance().jsonCase.findKeyIgnoreCase(sec, key);
            if (real != null && sec.get(real).isJsonPrimitive()) {
                return sec.getAsJsonPrimitive(real).getAsString();
            }
        }
        return null;
    }

    /**
     * Whether a missing value is reported and its default kept in memory. Not for a section
     * that is asked for: its defaults must not reach the file through a later save, and a
     * missing value there is reported once for the whole section (see {@code RecordingConfig}).
     */
    private static boolean fillsInDefault(String section) {
        return !DefaultConfigLoader.isAskedSection(section);
    }

    /** The log level applied when {@code Log Level} is missing or not valid. */
    static final String DEFAULT_LOG_LEVEL = "INFO";

    private static final List<String> VALID_LOG_LEVELS = Arrays.asList("DEBUG", "INFO", "WARN", "ERROR");

    /**
     * Sets the logger to the {@code Log Level} of the {@code General} section of the loaded
     * configuration. Called when an application starts and each time a run starts, after the
     * configuration has been read, so that a changed value is in effect for that run.
     * <p>
     * Upper and lower case are accepted. A missing key gives {@code INFO}; so does a value
     * that is not valid, with an error message that lists the valid values.
     */
    public static void applyLogLevel() {
        String configured = getString(GENERAL, LOG_LEVEL, DEFAULT_LOG_LEVEL);
        String level      = configured == null ? "" : configured.trim().toUpperCase(Locale.ROOT);
        if (!VALID_LOG_LEVELS.contains(level)) {
            reportOnce(String.format("Invalid '%s' value '%s'. Valid values are '%s'. '%s' is applied.",
                                     LOG_LEVEL, configured, String.join("', '", VALID_LOG_LEVELS),
                                     DEFAULT_LOG_LEVEL));
            level = DEFAULT_LOG_LEVEL;
        }
        // Only when it changes: setLevel logs a line, which is not wanted at every run.
        if (!level.equals(PaintLogger.getLevelName())) {
            PaintLogger.setLevel(level);
        }
    }

    /** Force reinitialisation to a new project root. */
    public static void reinitialise(Path projectPath) {
        synchronized (PaintConfig.class) {
            INSTANCE = null;
            initialise(projectPath);
            PaintLogger.debugf("PaintConfig reinitialised at %s",
                               projectPath.resolve(PAINT_CONFIGURATION_JSON));
        }
    }

    /** Access singleton (lazy-inits to user-home if needed). */
    public static PaintConfig instance() {
        if (INSTANCE == null) {
            Path defaultPath = Path.of(System.getProperty("user.home"), PAINT_CONFIGURATION_JSON);
            initialise(defaultPath);
        }
        return INSTANCE;
    }

    // ---------------------------------------------------------------------
    // Persistence
    // ---------------------------------------------------------------------

    public void save() {
        store.save();
    }

    // ---------------------------------------------------------------------
    // Sweep defaults file (same behavior, new home calls writer)
    // ---------------------------------------------------------------------

    public void setSweepDefaults(Path projectPath) {
        SweepConfigWriter.writeDefaultSweepJson(projectPath);
    }

    // ---------------------------------------------------------------------
    // Key check
    // ---------------------------------------------------------------------

    /** The keys read or written since the last {@link #resetKeyTracking()}, as {@code Section/Key}. */
    private static final Set<String> KEYS_USED    = ConcurrentHashMap.newKeySet();
    /** What {@link #checkKey} found wrong since the last {@link #resetKeyTracking()}; each once. */
    private static final Set<String> KEY_PROBLEMS = ConcurrentHashMap.newKeySet();

    /**
     * Ties every read and write to the defaults list in {@link DefaultConfigLoader}, which is
     * what decides which keys exist. Called by every getter and setter.
     * <ul>
     *   <li>A key that is not in the list is reported: the list must be complete, because it
     *       also decides which keys in a file are in use.</li>
     *   <li>A default passed by the caller that differs from the one in the list is reported:
     *       a default exists in both places and they must not drift apart.</li>
     *   <li>The key is noted as used, so that a test can verify that every key in the list
     *       is in fact used.</li>
     * </ul>
     * Sections with free keys are not checked. Each problem is logged once.
     *
     * @param callerDefault the default the caller passed, or {@code null} for a write
     */
    private static void checkKey(String section, String key, Object callerDefault) {
        if (DefaultConfigLoader.isFreeSection(section)) {
            return;
        }
        final JsonElement listed = DefaultConfigLoader.defaultFor(section, key);
        String problem = null;
        if (listed == null && DefaultConfigLoader.isOptionalKey(section, key)) {
            KEYS_USED.add(section + "/" + key);
        } else if (listed == null) {
            problem = String.format("'%s' in section '%s' is not a configuration key: "
                                            + "it is not in the defaults list.", key, section);
        } else {
            KEYS_USED.add(section + "/" + key);
            if (callerDefault != null && !sameValue(listed, callerDefault)) {
                problem = String.format("'%s' in section '%s' is read with default %s, "
                                                + "but the defaults list has %s.",
                                        key, section, callerDefault, listed);
            }
        }
        if (problem != null && KEY_PROBLEMS.add(problem)) {
            PaintLogger.errorf("Configuration: %s", problem);
        }
    }

    /** Whether a default from the list equals the default a caller passed. */
    private static boolean sameValue(JsonElement listed, Object callerDefault) {
        if (!listed.isJsonPrimitive()) {
            return false;
        }
        final JsonPrimitive value = listed.getAsJsonPrimitive();
        if (callerDefault instanceof Number) {
            return value.isNumber() && value.getAsDouble() == ((Number) callerDefault).doubleValue();
        }
        if (callerDefault instanceof Boolean) {
            return value.isBoolean() && value.getAsBoolean() == (Boolean) callerDefault;
        }
        return value.isString() && value.getAsString().equals(callerDefault.toString());
    }

    /** For tests: forget the keys used and the problems found so far. */
    static void resetKeyTracking() {
        KEYS_USED.clear();
        KEY_PROBLEMS.clear();
    }

    /** For tests: the keys read or written since the last reset, as {@code Section/Key}. */
    static Set<String> keysUsed() {
        return new TreeSet<>(KEYS_USED);
    }

    /** For tests: the problems found since the last reset. */
    static Set<String> keyProblems() {
        return new TreeSet<>(KEY_PROBLEMS);
    }

    // ---------------------------------------------------------------------
    // Instance API
    // ---------------------------------------------------------------------

    public String getStringValue(String section, String key, String def) {
        checkKey(section, key, def);
        JsonObject sec = getSection(section);
        if (sec != null) {
            String real = jsonCase.findKeyIgnoreCase(sec, key);
            if (real != null && sec.get(real).isJsonPrimitive()) {
                return sec.getAsJsonPrimitive(real).getAsString();
            }
        }
        if (fillsInDefault(section)) {
            PaintLogger.warnf("No value for '%s' found, default '%s' applied", key, def);
            // A read must not touch disk (A4): cache the default in memory only.
            setStringValue(section, key, def, false);
        }
        return def;
    }

    public int getIntValue(String section, String key, int def) {
        checkKey(section, key, def);
        JsonObject sec = getSection(section);
        if (sec != null) {
            String real = jsonCase.findKeyIgnoreCase(sec, key);
            if (real != null && sec.get(real).isJsonPrimitive()) {
                try {
                    return sec.getAsJsonPrimitive(real).getAsInt();
                } catch (Exception ignored) {
                    PaintLogger.warnf("Invalid '%s', default %d applied", real, def);
                    if (!fillsInDefault(section)) {
                        return def;
                    }
                    setIntValue(section, key, def, false);
                }
            }
        }
        if (fillsInDefault(section)) {
            PaintLogger.warnf("No value for '%s', default %d applied", key, def);
            // A read must not touch disk (A4): cache the default in memory only.
            setIntValue(section, key, def, false);
        }
        return def;
    }

    public double getDoubleValue(String section, String key, double def) {
        checkKey(section, key, def);
        JsonObject sec = getSection(section);
        if (sec != null) {
            String real = jsonCase.findKeyIgnoreCase(sec, key);
            if (real != null && sec.get(real).isJsonPrimitive()) {
                try {
                    return sec.getAsJsonPrimitive(real).getAsDouble();
                } catch (Exception ignored) {
                    PaintLogger.warnf("Invalid '%s', default %.2f applied", real, def);
                    if (!fillsInDefault(section)) {
                        return def;
                    }
                    setDoubleValue(section, key, def, false);
                }
            }
        }
        if (fillsInDefault(section)) {
            PaintLogger.warnf("No value for '%s', default %.2f applied", key, def);
            // A read must not touch disk (A4): cache the default in memory only.
            setDoubleValue(section, key, def, false);
        }
        return def;
    }

    public boolean getBooleanValue(String section, String key, boolean def) {
        checkKey(section, key, def);
        JsonObject sec = getSection(section);
        if (sec != null) {
            String real = jsonCase.findKeyIgnoreCase(sec, key);
            if (real != null && sec.get(real).isJsonPrimitive()) {
                try {
                    return sec.getAsJsonPrimitive(real).getAsBoolean();
                } catch (Exception ignored) { /* fallthrough */ }
            }
        }
        PaintLogger.warnf("No value for '%s', default %b applied", key, def);
        // A read must not touch disk (A4): cache the default in memory only.
        setBooleanValue(section, key, def, false);
        return def;
    }

    public boolean getBooleanValueNoWarning(String section, String key, boolean def) {
        checkKey(section, key, def);
        JsonObject sec = getSection(section);
        if (sec != null) {
            String real = jsonCase.findKeyIgnoreCase(sec, key);
            if (real != null && sec.get(real).isJsonPrimitive()) {
                try {
                    return sec.getAsJsonPrimitive(real).getAsBoolean();
                } catch (Exception ignored) { /* fallthrough */ }
            }
        }
        // A read must not touch disk (A4): cache the default in memory only.
        setBooleanValue(section, key, def, false);
        return def;
    }

    public void setStringValue(String section, String key, String value, boolean autoSave) {
        checkKey(section, key, null);
        JsonObject sec = store.getOrCreateSection(section);
        sec.addProperty(key, value);
        if (autoSave) {
            save();
        }
    }

    public void setIntValue(String section, String key, int value, boolean autoSave) {
        checkKey(section, key, null);
        JsonObject sec = store.getOrCreateSection(section);
        sec.addProperty(key, value);
        if (autoSave) {
            save();
        }
    }

    public void setDoubleValue(String section, String key, double value, boolean autoSave) {
        checkKey(section, key, null);
        JsonObject sec = store.getOrCreateSection(section);
        sec.addProperty(key, value);
        if (autoSave) {
            save();
        }
    }

    public void setBooleanValue(String section, String key, boolean value, boolean autoSave) {
        checkKey(section, key, null);
        JsonObject sec = store.getOrCreateSection(section);
        sec.addProperty(key, value);
        if (autoSave) {
            save();
        }
    }

    @Override public String toString() {
        return GSON.toJson(store.root());
    }

    public void removeValue(String section, String key, boolean autoSave) {
        JsonObject sec = getSection(section);
        if (sec != null) {
            String real = jsonCase.findKeyIgnoreCase(sec, key);
            if (real != null) {
                sec.remove(real);
                if (autoSave) save();
            }
        }
    }

    public void removeSectionValue(String section, boolean autoSave) {
        store.removeSection(section);
        if (autoSave) {
            save();
        }
    }

    public static void remove (String s, String k) {
        instance().removeValue (s, k, true);
    }

    public static void removeSection(String s) {
        instance().removeSectionValue(s, true);
    }

    // ---------------------------------------------------------------------
    // Static API (shortcuts) — unchanged
    // ---------------------------------------------------------------------

    /**
     * Retrieves a string value from the configuration.
     *
     * @param s the configuration section
     * @param k the key within the section
     * @param d the default value if not found
     * @return the configuration value or default
     */
    public static String getString(String s, String k, String d) {
        return instance().getStringValue(s, k, d);
    }

    /**
     * Retrieves an integer value from the configuration.
     *
     * @param s the configuration section
     * @param k the key within the section
     * @param d the default value if not found
     * @return the configuration value or default
     */
    public static int getInt(String s, String k, int d) {
        return instance().getIntValue(s, k, d);
    }

    /**
     * Retrieves a double value from the configuration.
     *
     * @param s the configuration section
     * @param k the key within the section
     * @param d the default value if not found
     * @return the configuration value or default
     */
    public static double getDouble(String s, String k, double d) {
        return instance().getDoubleValue(s, k, d);
    }

    /**
     * Retrieves a boolean value from the configuration.
     *
     * @param s the configuration section
     * @param k the key within the section
     * @param d the default value if not found
     * @return the configuration value or default
     */
    public static boolean getBoolean(String s, String k, boolean d) {
        return instance().getBooleanValue(s, k, d);
    }

    /**
     * Sets a string value in the configuration and saves it.
     *
     * @param s section
     * @param k key
     * @param v value
     */
    public static void setString(String s, String k, String v) {
        instance().setStringValue(s, k, v, true);
    }

    /**
     * Sets an integer value in the configuration and saves it.
     *
     * @param s section
     * @param k key
     * @param v value
     */
    public static void setInt(String s, String k, int v) {
        instance().setIntValue(s, k, v, true);
    }

    /**
     * Sets a double value in the configuration and saves it.
     *
     * @param s section
     * @param k key
     * @param v value
     */
    public static void setDouble(String s, String k, double v) {
        instance().setDoubleValue(s, k, v, true);
    }

    /**
     * Sets a boolean value in the configuration and saves it.
     *
     * @param s section
     * @param k key
     * @param v value
     */
    public static void setBoolean(String s, String k, boolean v) {
        instance().setBooleanValue(s, k, v, true);
    }

    // ---------------------------------------------------------------------
    // Internals
    // ---------------------------------------------------------------------

    public JsonObject getSection(String section) {
        return store.getSection(section);
    }
}