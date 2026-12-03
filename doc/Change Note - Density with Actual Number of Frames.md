# Change Note: Density with the recording's own number of frames

Date: 2026-12-03
Status: **implemented**. Part 2 of
`doc/Analysis - Recording Assumptions and TIFF Input 2026-12.md`.

## 1. Why

Density is the number of tracks per µm², per second of recording, per unit of concentration.
The "per second" used a fixed recording duration: 2000 frames × 0.05 s = 100 s, the same for
every recording (`PaintTiming.RECORDING_DURATION`).

The actual number of frames was already known. The plugin reads it from the image and writes it
to `Recordings.csv` as `Number of Frames`, and Generate Squares reads it back, but did not use it.
A recording that is longer or shorter than 2000 frames got a density that was wrong by the ratio
of the two lengths, without any message.

Of the 251 recordings measured for the analysis note, 2 do not have 2000 frames:

| Recording | Frames | Density until now |
|---|---|---|
| `230417-Exp-1-A1-1` | 2211 | about 10.5 % too high (it was processed in the test project) |
| `221012-Exp-2-A3-4` | 71 | about 28 × too low (an aborted recording; not in the test project) |

## 2. What was changed

- **Density uses the recording's own duration:** `Number of Frames` × `Frame Interval`
  (`RecordingConfig.recordingDuration`). That applies to both the square density and the
  recording density (`CalculateSquareAttributes`).
- **A number of frames other than the standard gives a warning,** in TrackMate when the image is
  loaded, and again in Generate Squares, which is often run on its own:

  > 230417-Exp-1-A1-1: 2211 frames, expected 2000 (Standard Number of Frames). Processed;
  > density uses 2211 frames.

- **An unknown number of frames** (0, or an empty cell in an older `Recordings.csv`) falls back to
  `Standard Number of Frames`, with a warning:

  > 221012-Exp-1-A1-1: number of frames unknown. Density uses 2000 frames (Standard Number of
  > Frames).

## 3. Effect on the scientific output

| Recordings | Effect |
|---|---|
| 2000 frames (the standard), settings unchanged | **None.** 2000 × 0.05 s is computed exactly as before |
| Another number of frames | Square and recording density × 2000 / frames; e.g. `230417-Exp-1-A1-1` −9.5 % |
| Number of frames unknown | None: the standard is used, as before, now with a warning |

Only densities change. Density ratio compares a square with the background of the same
recording, so the duration cancels out and it does not change; nor do Tau, R², variability or
the selection of squares.

Existing output files are not changed. The new densities appear when Generate Squares is run
again.

The golden master (`GenerateSquaresRegressionGateTest`) is unchanged: its three recordings have
2000 frames. It passes without re-blessing.

## 4. Tests

- `RecordingConfigTest`: the duration for 2000 frames is bit for bit the former one; 2211 and 71
  frames; 0 and an empty cell fall back to the standard; the two warnings.
- `DensityFramesTest`: a reference recording computed with 2000 and with 2211 frames. Every
  square density and the recording density are 2000/2211 of the 2000-frame value (within the
  rounding of the written decimals), with one warning. With the number of frames unknown, every
  density equals the 2000-frame one, with a warning.
