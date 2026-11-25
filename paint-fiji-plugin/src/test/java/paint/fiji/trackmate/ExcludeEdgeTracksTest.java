/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.fiji.trackmate;

import fiji.plugin.trackmate.Model;
import fiji.plugin.trackmate.Spot;
import org.junit.jupiter.api.Test;
import paint.shared.config.EdgeTrackExclusion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests {@link RunTrackMateOnRecording#excludeEdgeTracks(Model, int, int, EdgeTrackExclusion)}
 * on a small model built by hand, with frames 0..9, for each of the three modes.
 */
class ExcludeEdgeTracksTest {

    private static final int FIRST_FRAME = 0;
    private static final int LAST_FRAME  = 9;

    /** Builds a track of linked spots, one per frame from {@code from} to {@code to}. */
    private static Spot addTrack(Model model, double x, int from, int to) {
        Spot first    = null;
        Spot previous = null;
        for (int frame = from; frame <= to; frame++) {
            Spot spot = new Spot(x, 0.0, 0.0, 0.5, 1.0);
            spot.putFeature(Spot.FRAME, (double) frame);
            model.addSpotTo(spot, frame);
            if (previous != null) {
                model.addEdge(previous, spot, 1.0);
            }
            if (first == null) {
                first = spot;
            }
            previous = spot;
        }
        return first;
    }

    private static Integer trackIdOf(Model model, Spot spot) {
        return model.getTrackModel().trackIDOf(spot);
    }

    /** Five tracks: two touching one edge, one spanning the whole recording, two inside. */
    private static final class Tracks {
        final Model model = new Model();
        final Spot  startsAtFirst;
        final Spot  endsAtLast;
        final Spot  spansAll;
        final Spot  inside;
        final Spot  shortInside;

        Tracks() {
            model.beginUpdate();
            startsAtFirst = addTrack(model, 1.0, 0, 4);   // in frame 0
            endsAtLast    = addTrack(model, 2.0, 5, 9);   // in frame 9
            spansAll      = addTrack(model, 3.0, 0, 9);   // in both
            inside        = addTrack(model, 4.0, 1, 8);   // neither
            shortInside   = addTrack(model, 5.0, 3, 4);   // neither
            model.endUpdate();
        }

        boolean isVisible(Spot firstSpotOfTrack) {
            return model.getTrackModel().trackIDs(true).contains(trackIdOf(model, firstSpotOfTrack));
        }
    }

    @Test
    void allHidesEveryTrackTouchingFirstOrLastFrame() {
        Tracks tracks = new Tracks();
        assertEquals(5, tracks.model.getTrackModel().nTracks(true));

        RunTrackMateOnRecording.EdgeTrackCounts counts = RunTrackMateOnRecording.excludeEdgeTracks(
                tracks.model, FIRST_FRAME, LAST_FRAME, EdgeTrackExclusion.ALL);

        assertEquals(3, counts.dismissed());
        assertEquals(1, counts.atStartOnly());
        assertEquals(1, counts.atEndOnly());
        assertEquals(1, counts.fullLength());
        assertEquals(2, tracks.model.getTrackModel().nTracks(true));
        assertFalse(tracks.isVisible(tracks.startsAtFirst));
        assertFalse(tracks.isVisible(tracks.endsAtLast));
        assertFalse(tracks.isVisible(tracks.spansAll));
        assertTrue(tracks.isVisible(tracks.inside));
        assertTrue(tracks.isVisible(tracks.shortInside));
    }

    @Test
    void allExceptFullLengthKeepsTheTrackPresentInBothFirstAndLastFrame() {
        Tracks tracks = new Tracks();

        RunTrackMateOnRecording.EdgeTrackCounts counts = RunTrackMateOnRecording.excludeEdgeTracks(
                tracks.model, FIRST_FRAME, LAST_FRAME, EdgeTrackExclusion.ALL_EXCEPT_FULL_LENGTH);

        assertEquals(2, counts.dismissed());
        assertEquals(1, counts.atStartOnly());
        assertEquals(1, counts.atEndOnly());
        assertEquals(1, counts.fullLength());
        assertEquals(3, tracks.model.getTrackModel().nTracks(true));
        assertFalse(tracks.isVisible(tracks.startsAtFirst));
        assertFalse(tracks.isVisible(tracks.endsAtLast));
        assertTrue(tracks.isVisible(tracks.spansAll));
        assertTrue(tracks.isVisible(tracks.inside));
        assertTrue(tracks.isVisible(tracks.shortInside));
    }

    @Test
    void noneHidesNothing() {
        Tracks tracks = new Tracks();

        RunTrackMateOnRecording.EdgeTrackCounts counts = RunTrackMateOnRecording.excludeEdgeTracks(
                tracks.model, FIRST_FRAME, LAST_FRAME, EdgeTrackExclusion.NONE);

        assertEquals(0, counts.dismissed());
        assertEquals(1, counts.atStartOnly());
        assertEquals(1, counts.atEndOnly());
        assertEquals(1, counts.fullLength());
        assertEquals(5, tracks.model.getTrackModel().nTracks(true));
    }

    @Test
    void ignoresTracksAlreadyHidden() {
        Model model = new Model();
        model.beginUpdate();
        Spot edge = addTrack(model, 1.0, 0, 3);
        addTrack(model, 2.0, 2, 5);
        model.endUpdate();

        // Simulate a track that TrackMate's own filters already rejected.
        model.beginUpdate();
        model.setTrackVisibility(trackIdOf(model, edge), false);
        model.endUpdate();

        RunTrackMateOnRecording.EdgeTrackCounts counts = RunTrackMateOnRecording.excludeEdgeTracks(
                model, FIRST_FRAME, LAST_FRAME, EdgeTrackExclusion.ALL);

        assertEquals(0, counts.dismissed());
        assertEquals(1, model.getTrackModel().nTracks(true));
    }

    @Test
    void nothingToHideWhenNoTrackTouchesTheEdges() {
        Model model = new Model();
        model.beginUpdate();
        addTrack(model, 1.0, 1, 8);
        addTrack(model, 2.0, 2, 3);
        model.endUpdate();

        assertEquals(new RunTrackMateOnRecording.EdgeTrackCounts(0, 0, 0, 0),
                RunTrackMateOnRecording.excludeEdgeTracks(model, FIRST_FRAME, LAST_FRAME, EdgeTrackExclusion.ALL));
        assertEquals(2, model.getTrackModel().nTracks(true));
    }
}
