# User Note: Edge Track Exclusion

Date: 2026-11-25

## What it is about

A track that is already present in the first frame of a recording may have started before the
recording began. A track that is still present in the last frame may continue after the
recording ended. For these *edge tracks* the measured duration is only a lower bound.

You can now choose what the Fiji plugin (TrackMate) does with them.

## The setting

In `Paint Configuration.json`, in the `"TrackMate"` section:

```json
"Edge Track Exclusion": "None"
```

| Value | What happens |
|---|---|
| `"None"` | No tracks are eliminated. This is the default. |
| `"All"` | Tracks present in the first or the last frame are eliminated. |
| `"All Except Full Length"` | As `"All"`, but tracks present in both the first and the last frame are kept. |

Eliminated tracks are not written to the tracks file, and are not counted or drawn.

If the value is not one of these three, an error is shown in the log with the valid values,
and `"None"` is used.

## What you see in the log

At the start of each experiment, the option in use and the tracking mode:

```
Edge tracks: eliminated, except tracks present in both first and last frame.
Tracking: multithreaded (not deterministic).
```

For each recording, the number of edge tracks found and how many were eliminated:

```
TrackMate - track detection: ..... (14585 tracks detected)
TrackMate - edge tracks:     156 at start only, 110 at end only, 2 full length, 266 dismissed
```

The three counts do not overlap, and they are the same whichever option is set. Only the
number dismissed depends on the option.

## What you need to do

- **Nothing, if you do not want edge tracks eliminated.** The setting is added to your
  configuration file automatically, with `"None"`.
- **Check the value if your project was used with a recent test version.** An earlier
  on/off version of this setting (`"Exclude Edge Tracks": true`) is converted automatically
  to `"All"`. Change it if that is not what you want.
- **Run TrackMate again** on an experiment after changing the setting. Existing results do
  not change until you do.
