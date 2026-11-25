/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.config;

/**
 * Which edge tracks the Fiji plugin eliminates after tracking.
 * <p>
 * An <em>edge track</em> is present in the first or the last analysed frame of a recording.
 * Its real duration is unknown: it may have started before the recording began, or continued
 * after it ended. This is the value of the {@code Edge Track Exclusion} setting in the
 * {@code TrackMate} section of {@code Paint Configuration.json}.
 * See {@code doc/Change Note - Exclude Edge Tracks.md}.
 */
public enum EdgeTrackExclusion {

    /** No track is eliminated. The default. */
    NONE("None", "none eliminated"),

    /** Every track present in the first or the last frame is eliminated. */
    ALL("All", "all eliminated (present in first or last frame)"),

    /** As {@link #ALL}, but a track present in both the first and the last frame is kept. */
    ALL_EXCEPT_FULL_LENGTH("All Except Full Length",
                           "eliminated, except tracks present in both first and last frame");

    private final String label;
    private final String description;

    EdgeTrackExclusion(String label, String description) {
        this.label       = label;
        this.description = description;
    }

    /** The value as written in {@code Paint Configuration.json}. */
    public String label() {
        return label;
    }

    /** A short description for the log, to follow {@code "Edge tracks: "}. */
    public String description() {
        return description;
    }

    /**
     * Whether a track is eliminated under this mode.
     *
     * @param inFirstFrame the track has a spot in the first analysed frame
     * @param inLastFrame  the track has a spot in the last analysed frame
     * @return {@code true} if the track is to be eliminated
     */
    public boolean eliminates(boolean inFirstFrame, boolean inLastFrame) {
        switch (this) {
            case ALL:                    return inFirstFrame || inLastFrame;
            case ALL_EXCEPT_FULL_LENGTH: return inFirstFrame != inLastFrame;
            default:                     return false;
        }
    }

    /** The three labels, quoted and comma-separated, for a message about an invalid value. */
    public static String validLabels() {
        StringBuilder labels = new StringBuilder();
        for (EdgeTrackExclusion mode : values()) {
            if (labels.length() > 0) {
                labels.append(", ");
            }
            labels.append('\'').append(mode.label).append('\'');
        }
        return labels.toString();
    }

    /**
     * Finds the mode for a value read from the configuration file.
     *
     * @param label the configured value; leading and trailing blanks and case are ignored
     * @return the matching mode, or {@code null} if the value is not one of the three labels
     */
    public static EdgeTrackExclusion fromLabel(String label) {
        if (label != null) {
            for (EdgeTrackExclusion mode : values()) {
                if (mode.label.equalsIgnoreCase(label.trim())) {
                    return mode;
                }
            }
        }
        return null;
    }
}
