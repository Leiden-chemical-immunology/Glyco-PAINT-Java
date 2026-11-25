/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.config.paintconfig;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import paint.shared.config.EdgeTrackExclusion;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static paint.shared.constants.PaintStringConstants.*;

/**
 * Defines and applies the factory-default configuration.
 * <p>
 * Defines the factory-default configuration and applies it in two ways: • loadDefaults — seed
 * a brand-new store with the full default set. • backfillMissing — defensively add any default
 * key that is absent from an existing store (preserving existing values). It is also what
 * decides which keys exist: markUnused marks every other key or section in a file as not in
 * use, and PaintConfig reports a read or write of a key that is not in it.
 * </p>
 * <p>
 * Both paths share a single source of truth, {@link #buildDefaults()}, so a default value can
 * never disagree with itself. Debug toggles are not configuration keys; the log level is, as
 * {@code Log Level} in the General section.
 * </p>
 */
class DefaultConfigLoader {

    private DefaultConfigLoader() {}

    /**
     * Sections whose keys are not fixed, so they have no defaults and are not checked:
     * the saved experiment selection (its keys are experiment names) and the experiment last
     * selected in TrackMate single mode.
     */
    private static final String[] FREE_SECTIONS = {"Experiments", "Single TrackMate Mode"};

    /**
     * The defaults, for looking up only. Never handed out: {@link #loadDefaults} and
     * {@link #backfillMissing} put their own fresh copy into a store, which then changes it.
     */
    private static final JsonObject KNOWN = buildDefaults();

    /** Whether the section's keys are free, i.e. it is one of {@link #FREE_SECTIONS}. */
    static boolean isFreeSection(String section) {
        for (String free : FREE_SECTIONS) {
            if (free.equalsIgnoreCase(section)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The default of a configuration key; section and key are matched case-insensitively.
     *
     * @return the default, or {@code null} if this is not a key of the configuration
     */
    static JsonElement defaultFor(String section, String key) {
        JsonObject knownSection = findSectionIgnoreCase(KNOWN, section);
        if (knownSection == null) {
            return null;
        }
        for (Map.Entry<String, JsonElement> entry : knownSection.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** Every key of the configuration, as {@code Section/Key}. */
    static Set<String> knownKeys() {
        Set<String> keys = new TreeSet<>();
        for (Map.Entry<String, JsonElement> section : KNOWN.entrySet()) {
            for (String key : section.getValue().getAsJsonObject().keySet()) {
                keys.add(section.getKey() + "/" + key);
            }
        }
        return keys;
    }

    /** The single source of truth for all seeded configuration defaults. */
    private static JsonObject buildDefaults() {
        JsonObject root = new JsonObject();

        // Generate Squares
        JsonObject generateSquares = new JsonObject();
        generateSquares.addProperty(MIN_TRACKS_TO_CALCULATE,        5);
        generateSquares.addProperty(MIN_TRACKS_TO_CALCULATE_TAU,    20);
        generateSquares.addProperty(MIN_REQUIRED_R_SQUARED,         0.1);
        generateSquares.addProperty(MAX_ALLOWABLE_VARIABILITY,      10.0);
        generateSquares.addProperty(MIN_REQUIRED_DENSITY_RATIO,     2.0);
        generateSquares.addProperty(NEIGHBOUR_MODE,                 "Free");
        generateSquares.addProperty(NUMBER_OF_SQUARES_IN_RECORDING, 400);
        generateSquares.addProperty(TAU_FITTING_PLOTS,              false);
        generateSquares.addProperty(BACKGROUND_PLOTS,               false);
        root.add(GENERATE_SQUARES, generateSquares);

        // TrackMate
        JsonObject trackMate = new JsonObject();
        trackMate.addProperty(MAX_FRAME_GAP,            3);
        trackMate.addProperty(ALTERNATIVE_LINKING_COST_FACTOR, 1.05);
        trackMate.addProperty(DO_SUBPIXEL_LOCALIZATION, false);
        trackMate.addProperty(MIN_NR_SPOTS_IN_TRACK,    3);
        trackMate.addProperty(LINKING_MAX_DISTANCE,     0.6);
        trackMate.addProperty(MAX_NR_SPOTS_IN_IMAGE,    2000000);
        trackMate.addProperty(MAX_NR_SECONDS_PER_IMAGE, 2000);
        trackMate.addProperty(GAP_CLOSING_MAX_DISTANCE, 1.2);
        trackMate.addProperty(TARGET_CHANNEL,           1);
        trackMate.addProperty(SPLITTING_MAX_DISTANCE,   15.0);
        trackMate.addProperty(TRACK_COLOURING,          "TRACK_DURATION");
        trackMate.addProperty(RADIUS,                   0.5);
        trackMate.addProperty(ALLOW_GAP_CLOSING,        true);
        trackMate.addProperty(DO_MEDIAN_FILTERING,      false);
        trackMate.addProperty(ALLOW_TRACK_SPLITTING,    false);
        trackMate.addProperty(ALLOW_TRACK_MERGING,      false);
        trackMate.addProperty(MERGING_MAX_DISTANCE,     15.0);
        trackMate.addProperty(RUN_GENERATE_SQUARES_AFTER, false);
        trackMate.addProperty(DETERMINISTIC_TRACKING,   false);
        trackMate.addProperty(EDGE_TRACK_EXCLUSION,     EdgeTrackExclusion.NONE.label());
        root.add(TRACKMATE, trackMate);

        // General
        JsonObject general = new JsonObject();
        general.addProperty(LOG_LEVEL, PaintConfig.DEFAULT_LOG_LEVEL);
        root.add(GENERAL, general);

        return root;
    }

    /** Seed a brand-new store with the complete default set. */
    static void loadDefaults(ConfigStore store) {
        JsonObject root = store.root();
        for (Map.Entry<String, JsonElement> section : buildDefaults().entrySet()) {
            root.add(section.getKey(), section.getValue());
        }
    }

    /**
     * Defensively adds any default key that is missing from the store, while
     * preserving every existing value. Section and key names are matched
     * case-insensitively, consistent with the store's case-insensitive lookup,
     * so no duplicate-cased keys are ever introduced.
     *
     * @param store the configuration store to complete
     * @return true if anything was added (the caller should then persist)
     */
    static boolean backfillMissing(ConfigStore store) {
        JsonObject root = store.root();
        boolean changed = false;

        for (Map.Entry<String, JsonElement> secEntry : buildDefaults().entrySet()) {
            String     sectionName = secEntry.getKey();
            JsonObject defSection  = secEntry.getValue().getAsJsonObject();

            JsonObject rootSection = findSectionIgnoreCase(root, sectionName);
            if (rootSection == null) {
                root.add(sectionName, defSection);
                changed = true;
                continue;
            }
            for (Map.Entry<String, JsonElement> keyEntry : defSection.entrySet()) {
                if (!hasKeyIgnoreCase(rootSection, keyEntry.getKey())) {
                    rootSection.add(keyEntry.getKey(), keyEntry.getValue());
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** The boolean key that {@code Edge Track Exclusion} replaced. */
    private static final String LEGACY_EXCLUDE_EDGE_TRACKS = "Exclude Edge Tracks";

    /**
     * Converts the former boolean {@code Exclude Edge Tracks} to {@code Edge Track Exclusion}:
     * {@code true} becomes {@code "All"}, {@code false} becomes {@code "None"}. The old key is
     * removed. An {@code Edge Track Exclusion} that is already present is left as it is.
     *
     * @param store the configuration store to convert
     * @return true if anything was changed (the caller should then persist)
     */
    static boolean migrateLegacyKeys(ConfigStore store) {
        JsonObject trackMate = findSectionIgnoreCase(store.root(), TRACKMATE);
        if (trackMate == null) {
            return false;
        }
        String legacyKey = null;
        for (String k : trackMate.keySet()) {
            if (k.equalsIgnoreCase(LEGACY_EXCLUDE_EDGE_TRACKS)) {
                legacyKey = k;
            }
        }
        if (legacyKey == null) {
            return false;
        }
        JsonElement legacyValue = trackMate.remove(legacyKey);
        if (!hasKeyIgnoreCase(trackMate, EDGE_TRACK_EXCLUSION)
                && legacyValue.isJsonPrimitive() && legacyValue.getAsJsonPrimitive().isBoolean()) {
            EdgeTrackExclusion mode = legacyValue.getAsBoolean() ? EdgeTrackExclusion.ALL : EdgeTrackExclusion.NONE;
            trackMate.addProperty(EDGE_TRACK_EXCLUSION, mode.label());
        }
        return true;
    }

    /** Appended to the name of a key or section in a file that is not in use. */
    static final String NOT_IN_USE = "-not-in-use";

    /**
     * Marks the keys and sections in a file that are not in use, by appending
     * {@link #NOT_IN_USE} to their names. Nothing is deleted: values and the contents of a
     * marked section are kept, and so is the order in the file.
     * <p>
     * In use are the keys of the defaults list and the sections with free keys. A name that
     * is already marked is left alone, so each key or section is reported only once. Must run
     * after {@link #migrateLegacyKeys}, so that a replaced key is converted rather than marked.
     *
     * @param store the configuration store to mark
     * @return a message for each key or section that was marked; empty if none was (if not
     *         empty, the caller should persist)
     */
    static List<String> markUnused(ConfigStore store) {
        final List<String> marked = new ArrayList<>();
        final JsonObject   root   = store.root();

        final Map<String, String> sectionRenames = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> sectionEntry : root.entrySet()) {
            final String sectionName = sectionEntry.getKey();
            if (isMarked(sectionName) || isFreeSection(sectionName)) {
                continue;
            }
            if (findSectionIgnoreCase(KNOWN, sectionName) == null || !sectionEntry.getValue().isJsonObject()) {
                sectionRenames.put(sectionName, sectionName + NOT_IN_USE);
                continue;
            }
            final JsonObject          section    = sectionEntry.getValue().getAsJsonObject();
            final Map<String, String> keyRenames = new LinkedHashMap<>();
            for (String key : section.keySet()) {
                if (!isMarked(key) && defaultFor(sectionName, key) == null) {
                    keyRenames.put(key, key + NOT_IN_USE);
                }
            }
            for (Map.Entry<String, String> renamed : rename(section, keyRenames).entrySet()) {
                marked.add(String.format("'%s' in section '%s' is not used; renamed to '%s'.",
                                         renamed.getKey(), sectionName, renamed.getValue()));
            }
        }
        for (Map.Entry<String, String> renamed : rename(root, sectionRenames).entrySet()) {
            marked.add(String.format("section '%s' is not used; renamed to '%s'.",
                                     renamed.getKey(), renamed.getValue()));
        }
        return marked;
    }

    private static boolean isMarked(String name) {
        return name.toLowerCase(Locale.ROOT).endsWith(NOT_IN_USE);
    }

    /**
     * Renames members of a JSON object, keeping their values and their order.
     *
     * @param object  the object to change
     * @param renames old name to new name; if a new name is already taken, a number is added
     * @return old name to the new name actually given
     */
    private static Map<String, String> rename(JsonObject object, Map<String, String> renames) {
        final Map<String, String> given = new LinkedHashMap<>();
        if (renames.isEmpty()) {
            return given;
        }
        final Map<String, JsonElement> members = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> member : object.entrySet()) {
            members.put(member.getKey(), member.getValue());
        }
        for (String name : members.keySet()) {
            object.remove(name);
        }
        for (Map.Entry<String, JsonElement> member : members.entrySet()) {
            String name = member.getKey();
            if (renames.containsKey(name)) {
                String newName = renames.get(name);
                for (int n = 2; members.containsKey(newName) || object.has(newName); n++) {
                    newName = renames.get(name) + "-" + n;
                }
                given.put(name, newName);
                name = newName;
            }
            object.add(name, member.getValue());
        }
        return given;
    }

    private static JsonObject findSectionIgnoreCase(JsonObject root, String name) {
        for (String k : root.keySet()) {
            if (k.equalsIgnoreCase(name) && root.get(k).isJsonObject()) {
                return root.getAsJsonObject(k);
            }
        }
        return null;
    }

    private static boolean hasKeyIgnoreCase(JsonObject section, String key) {
        for (String k : section.keySet()) {
            if (k.equalsIgnoreCase(key)) {
                return true;
            }
        }
        return false;
    }
}
