# Analysis — Recording Assumptions and TIFF Input

Date: 2026-12-02. Status: **implemented** (2026-12-03), in the order of section 6: commits
`207e08f7` (part 1), `b76133db` (part 2), `a6277be8` (part 3), `8802bdeb` (part 5), `0e69cf9c`
(part 4). Where the implementation differs from this proposal, see *Implementation notes* at
the end.

Every statement about this repository below was checked against the code on this date. The ND2
values in section 2.3 were read from the files with Bio-Formats 8.3.0 (the version the build uses).

---

## 1. Summary

Glyco-PAINT only accepts ND2 recordings, and its calculations rest on fixed values for the
recording (frame interval, number of frames, pixel size, image size) that are never checked
against the file. This proposal:

1. **Makes the assumptions explicit**: frame interval and standard number of frames move to
   a new `Recording` section of `Paint Configuration.json`, and every run logs the values it
   assumes.
2. **Computes density with the actual number of frames** of each recording, and warns when that
   differs from the standard.
3. **Checks each recording against the assumptions** when it is loaded, and refuses a recording
   that does not match (check A).
4. **Accepts TIFF as well as ND2**, with both TIFF extensions, **`.tiff` and `.tif`**: in a new
   `Recording` section of the JSON,
   `"Default Image File Type": ".nd2"` (default) and, for projects that use TIFF, `"Override Image File Type": ".tiff"`.
   If an Override Image File Type file is present it is used, otherwise the Default Image File Type file; with no file types,
   only `.nd2`. The file read is logged, a warning if both exist, and a refusal if a TIFF has no
   calibration.
5. **Fixes an existing bug** in Create Experiment: the recording name is stored with its `.nd2`
   extension, and the plugin then looks for `….nd2.nd2`. New files get the name without
   extension; a name that does carry an extension (old files) is honoured as given.

For recordings that match the assumptions (2000 frames, 0.05 s) the scientific output does not
change. The golden master should stay green without re-blessing.

---

## 2. Findings

### 2.1 ND2 is hard-coded everywhere

| Step | Where | What |
|---|---|---|
| Create Experiment | `CreateExperimentUI.java:52-54` | Preset filters only match `.nd2` |
| Create Experiment | `ExperimentInfoWriter.java:45` | Condition/replicate parsed from `.nd2` names only |
| Validation | `ImageRootValidator.java:89` | Looks for `<recording>.nd2` |
| TrackMate | `RunTrackMateOnRecording.java:92` | Opens `<recording>.nd2` |
| TrackMate | `RunTrackMateOnRecording.java:146` | Brightfield: `-BF.nd2`, `-BF1.nd2`, `-BF2.nd2` |
| Viewer | `RecordingPlaybackController.java:95` | Plays `<recording>.nd2` |

TrackMate itself is not the obstacle: it works on any image Fiji opens. The TrackMate regression
gate already tracks a TIFF (`221012-Exp-1-A1-1-crop.tif`). The image loaders would also cope:
`IJ.openImage` reads TIFF natively, and the Viewer's `TiffMoviePlayer` falls back to Bio-Formats.

An earlier configuration had `"Image File Extension": ".nd2"`. It was only ever written as a
default (`PaintConfig.java`, from 372b5e4a), never read, and was removed in October 2025
(3cd4e507, 269ef043).

### 2.2 Two sources of units

TrackMate takes its units **from the image file** (pixel size, frame interval). The rest of the
pipeline uses **fixed constants**:

| Value | Constant | Used in |
|---|---|---|
| Frame interval 0.05 s | `PaintTiming.TIME_INTERVAL` | Diffusion coefficient: `TrackDataExporter.java:85` → `TrackAttributeCalculations.java:119` |
| Recording duration 2000 × 0.05 s | `PaintTiming.RECORDING_DURATION` | Density: `CalculateSquareAttributes.java:183` (square), `:256` (recording) |
| Image 512 × 0.1603251 µm | `PaintGeometry.IMAGE_WIDTH/HEIGHT` | Square grid: `GenerateSquaresProcessor.java:110, 194`; square area: `Square.java:130`, `CalculateSquareAttributes.java:282` |
| 512 × 512 pixels | `PaintGeometry.NUMBER_PIXELS_*` | Viewer display |

As long as every recording matches the constants, both sources agree. When one does not, the
result is wrong without any message:

- different pixel size → tracks (µm from the file) land in the wrong squares or outside the grid;
- different number of frames → density off by that factor;
- different frame interval → diffusion coefficient inconsistent with track duration.

The actual number of frames is already known: the plugin reads it (`imp.getNFrames()`,
`RunTrackMateOnRecording.java:241`) and writes it to `Recordings.csv` as `Number of Frames`;
Generate Squares reads it back into `Recording.getNumberOfFrames()` but does not use it.

### 2.3 What the ND2 files actually contain

8 experiments, 251 recordings (brightfield files not counted), October 2022 – July 2025:

| Experiment | Recordings | Size | Frames | Pixel size (µm) | Frame interval (s) |
|---|---|---|---|---|---|
| 221012 | 11 | 512² | 2000, **one 71** | 0.160325 | 0.050020 |
| 221122 | 24 | 512² | 2000 | 0.160325 | 0.050007 |
| 230417 | 16 | 512² | 2000, **one 2211** | 0.160325 | 0.050007 |
| 230516 | 31 | 512² | 2000 | 0.160325 | 0.050007 |
| 240116 | 51 | 512² | 2000 | 0.160280 | 0.050007 |
| 241112 | 12 | 512² | 2000 | 0.160280 | 0.050007 |
| 250313 | 78 | 512² | 2000 | 0.160280 | 0.050007 ¹ |
| 250717 | 39 | 512² | 2000 | 0.160280 | 0.050007 ¹ |

¹ Three recordings (250313-Exp-23-B1-2, 250313-Exp-24-B2-3, 250717-Exp-11-A3-2) have one
broken timestamp (a gap of 0.0001 s); their average interval is 0.0495–0.04998 s.

Observations:

- **Pixel size** changed in 2024 (0.160325 → 0.160280 µm, −0.03 %), probably a recalibration.
  Both are within 0.03 % of the constant.
- **Image size** is 512 × 512 everywhere.
- **Number of frames** differs in 2 of 251 recordings:
  - `221012-Exp-2-A3-4`: 71 frames (an aborted recording). Its density would be about 28× too
    low. It is not in the 221012 test project.
  - `230417-Exp-1-A1-1`: 2211 frames. It **was** processed in the test project
    (`Recordings.csv`: `Number of Frames = 2211`); its density is about 10.5 % too high.
- **Frame interval**: no ND2 stores a set interval. NIS-Elements records `dPeriod = 0` ("as fast
  as possible") and an exposure of 50 ms. The actual interval follows from the timestamps per
  frame: 0.05002 s (221012) or 0.050007 s (later). NIS-Elements' own `dAvgPeriodDiff`
  (50.0203 ms for 221012) agrees. **The 0.05 in the code is the exposure time.**
- TrackMate uses the measured interval: in 221012 a 2000-frame track lasts 99.991 s, not
  99.95 s. The diffusion coefficient uses 0.05. The two differ by at most 0.04 %.

### 2.4 Calibration in TIFF files

| Kind | Pixel size | Frame interval |
|---|---|---|
| ImageJ-TIFF (saved from Fiji) | yes (`unit=micron`) | yes (`finterval`), if Fiji knew it |
| OME-TIFF | yes (`PhysicalSizeX`) | yes (`TimeIncrement` and/or per-frame `DeltaT`) |
| Plain TIFF | often not | often not |

Without calibration Fiji takes 1 pixel = 1 unit and 1 frame = 1 unit. TrackMate's `RADIUS` (0.5)
and `LINKING_MAX_DISTANCE` (0.6) are in µm, so they would silently become 0.5 and 0.6 *pixel*.

### 2.5 Existing bug: recording name with extension

`ExperimentInfoWriter.exportExperimentInfo` sets the recording name to the full file name.
Running it on `221012-Exp-1-A1-1.nd2` gives:

```
Experiment Name,Recording Name,...
,221012-Exp-1-A1-1.nd2,1,1,...
```

The validator, the plugin and the Viewer then append `.nd2` again and look for
`221012-Exp-1-A1-1.nd2.nd2`. (The Experiment Name is also empty.) There are no tests for
Create Experiment. This has been so since the first Java version; the `Experiment Info.csv`
files in the test project all have names without extension and a filled-in Experiment Name, so
they were not made by the Java Create Experiment, or were corrected by hand (part 5).

---

## 3. Proposal

### Part 1 — Make the assumptions explicit

- A new section `Recording` in `Paint Configuration.json` holds what a recording is
  expected to be. `TrackMate` keeps only TrackMate's own settings. A new or existing project gets:

  ```json
  "Recording": {
    "Standard Number of Frames": 2000,
    "Frame Interval": 0.05,
    "Pixel Size": 0.1603251,
    "Image Width": 512,
    "Image Height": 512,
    "Default Image File Type": ".nd2"
  }
  ```

  | Key | Unit | Meaning | Replaces |
  |---|---|---|---|
  | `Standard Number of Frames` | frames | Expected length of a recording | `PaintTiming.FRAMES` |
  | `Frame Interval` | s | Time between frames (the exposure time) | `PaintTiming.TIME_INTERVAL` |
  | `Pixel Size` | µm | Size of one pixel on the sample | `PaintGeometry.PIXEL_WIDTH/HEIGHT` |
  | `Image Width`, `Image Height` | pixels | Number of pixels across and down | `PaintGeometry.NUMBER_PIXELS_WIDTH/HEIGHT` |

  (`Default Image File Type` and `Override Image File Type`: see part 4.) Defaults in `DefaultConfigLoader` (the single
  source of defaults). Unlike the other sections, the `Recording` section is **not** filled in
  silently: the user is asked first (see *Old projects* below). `Override Image File Type` has **no** default
  and is never added.
- **Needed change to the config mechanism.** Today every key must have a default:
  `DefaultConfigLoader.markUnused` renames any key without one to `… (not in use)` when the file
  is opened (`DefaultConfigLoader.java:252`), and `PaintConfig` ties every read to the defaults
  list. A `Override Image File Type` added by the user would therefore be renamed and ignored. The mechanism is
  extended with *optional keys*: known (not marked, can be read) but not backfilled.
  `Override Image File Type` is the first.
- The code uses these values instead of the constants in `PaintTiming` and `PaintGeometry`. The
  image size in µm (`IMAGE_WIDTH/HEIGHT`, used for the square grid and the square area) becomes
  `Image Width × Pixel Size` and `Image Height × Pixel Size`; the recording duration becomes
  number of frames × `Frame Interval` (part 2). The constants are removed (the `TODO These should
  be JSON parameters` in `PaintTiming` is then done).
- The defaults are exactly the current constants, so with unchanged settings the output does not
  change.
- A wrong value in the JSON (e.g. a mistyped pixel size) would shift every square. Check A
  (part 3) guards against this: it compares each file with the JSON values, so a wrong value
  leads to refused recordings with a clear message, not to silently wrong results.
- At the start of each TrackMate and Generate Squares run, one log line:

  > Assumed: frame interval 0.05 s, standard 2000 frames, pixel size 0.1603251 µm, 512 × 512 pixels

- Safe: the new keys are in their own section, so they reach neither TrackMate's settings
  (`TrackMateConfig` reads its keys by name, `TrackMateConfig.java:75-93`) nor the sweep (which
  only uses the keys listed in `"TrackMate Sweep"`).

### Part 2 — Density with the actual number of frames

- Recording duration = `Number of Frames` of the recording × `Frame Interval`. Both density calls
  (`CalculateSquareAttributes.java:183` and `:256`) use it instead of `RECORDING_DURATION`.
- If `Number of Frames` ≠ `Standard Number of Frames`, warn — in the plugin when the image is
  loaded, and again in Generate Squares (which is often re-run without TrackMate):

  > 230417-Exp-1-A1-1: 2211 frames, expected 2000 (Standard Number of Frames). Processed;
  > density uses 2211 frames.

- If `Number of Frames` is missing or 0, Generate Squares uses the standard and warns:

  > 221012-Exp-1-A1-1: number of frames unknown. Density uses 2000 frames (Standard Number of
  > Frames).

### Part 3 — Check each recording against the assumptions (check A)

**Principle**: refuse what we cannot correct for; warn about what we can correct for.

**When**: in `ImageRootValidator`, which `RunTrackMateOnProject`
runs as phase 1 (`RunTrackMateOnProject.java:67`), before any TrackMate run starts. It reads only
the image headers, which is quick (12 ND2 files from the external drive in 2.8 s, Java start-up
included). The same check — the same function, not a copy — runs again in the plugin right after
the image is opened, as a safety net where the validator does not run (single mode) or a file
changed in the meantime. It does not run inside `RunTrackMateOnRecording.track`, which the
TrackMate gate calls directly with its 64 × 64, 500-frame crop.

The checks (ND2 or TIFF):

| Check | Tolerance | Can we correct for it? | If it fails |
|---|---|---|---|
| Number of frames vs `Standard Number of Frames` | — | Yes: density uses the actual number (part 2) | **warn** |
| Number of frames below 80 % of `Standard Number of Frames` | — | No: too short for a reliable Tau | **refuse** |
| Frame interval present | — | Yes: `Frame Interval` is used | **warn** |
| Image size vs `Image Width` × `Image Height` | exact | No: the square grid assumes the full image | **refuse** |
| Pixel size vs `Pixel Size` | 0.1 % | No: tracks would land in the wrong squares | **refuse** |
| Frame interval vs `Frame Interval` | 1 % | No: TrackMate uses the file's value, the diffusion coefficient the JSON value | **refuse** |
| Pixel size present, in µm | — | No (see below) | **refuse** |

The 80 % is a constant in the code, not a setting; the message names it. With the
standard of 2000, a recording with fewer than 1600 frames is refused (e.g. the 71-frame
221012-Exp-2-A3-4):

> 221012-Exp-2-A3-4: 71 frames, minimum 1600 (80 % of Standard Number of Frames 2000).
> Refused.

A missing pixel size could technically be filled in from `Pixel Size` before TrackMate runs, but
that is an assumption, not a correction: whether the TIFF really has 0.1603 µm pixels cannot be
checked (it may have been scaled). The user fixes it in Fiji (Image › Properties) and saves again.

Each message names the recording, what was expected (and which key in the `Recording` section
sets it), what was found, and what happens. The messages (the values in the examples are
illustrations, except the 2211 frames, which is the real 230417-Exp-1-A1-1):

| Check | Level | Message |
|---|---|---|
| Number of frames | warning | *230417-Exp-1-A1-1: 2211 frames, expected 2000 (Standard Number of Frames). Processed; density uses 2211 frames.* |
| Frame interval present | warning | *221012-Exp-1-A1-1: no frame interval in the file. Processed with 0.05 s (Frame Interval).* |
| Pixel size present | error | *221012-Exp-1-A1-1: no pixel size in the file (image not calibrated). Refused.* |
| Pixel size | error | *240116-Exp-3-B2-1: pixel size 0.2100 µm, expected 0.1603 µm (Pixel Size, tolerance 0.1 %). Refused.* |
| Image size | error | *240116-Exp-3-B2-1: image 256 × 256 pixels, expected 512 × 512 (Image Width × Image Height). Refused.* |
| Frame interval | error | *240116-Exp-3-B2-1: frame interval 0.1000 s, expected 0.0500 s (Frame Interval, tolerance 1 %). Refused.* |

If a recording fails more than one check, all failures are reported, not only the first.

**"Refuse" means: the whole run is aborted before anything starts**, the same as for
a missing file today (`RunTrackMateOnProject.java:68-72`). The validator first checks all
recordings with `Process Flag = true` in the selected experiments and reports every problem, then
stops:

> 1 recording refused; run stopped. Fix the file, or set Process Flag to false for it in
> Experiment Info.csv, and start again.

Nothing is half-done, and a recording is only left out when the user says so (`Process Flag`).
Warnings never stop the run. In the plugin's safety net (single mode), a refused recording is
not processed.

Of the 251 recordings in section 2.3, 250 pass (including the three with a broken timestamp);
only the 71-frame 221012-Exp-2-A3-4 is refused.

With the default `Pixel Size` (0.1603251 µm), both the pre-2024 (0.160325) and the 2024+
(0.160280, −0.03 %) recordings pass the 0.1 % check.

### Part 4 — Accept TIFF

- The file types are set in the `Recording` section of `Paint Configuration.json`. Every project
  has `"Default Image File Type": ".nd2"` (default, added automatically). A project that uses TIFF adds
  `"Override Image File Type": ".tiff"` itself:

  ```json
  "Recording": {
    "Standard Number of Frames": 2000,
    "Frame Interval": 0.05,
    "Pixel Size": 0.1603251,
    "Image Width": 512,
    "Image Height": 512,
    "Default Image File Type": ".nd2",
    "Override Image File Type": ".tiff"
  }
  ```

- **TIFF files may end in `.tiff` or `.tif`; both are accepted.** They are the same format, and
  both extensions are common (Fiji saves `.tif`). Both values are valid:

  ```json
  "Override Image File Type": ".tiff"
  "Override Image File Type": ".tif"
  ```

  Specifying one gives the other automatically: either value accepts files ending in `.tiff`
  and files ending in `.tif`. If both
  `X.tiff` and `X.tif` exist, `X.tiff` is read and a warning names the ignored `X.tif`.

  If there are no file types, only `.nd2` is used. An invalid value is reported once
  (`PaintConfig.reportOnce`) and the default applies.
- **Lookup**: if an Override Image File Type file is present for a given name, it is used; otherwise the
  Default Image File Type file. Projects without `Override Image File Type` behave as today.

  | JSON contains | `.nd2` present | `.tiff`/`.tif` present | Read | Log |
  |---|---|---|---|---|
  | no file types | yes | – | `.nd2` | *read X.nd2* |
  | no file types | yes | yes | `.nd2` | *read X.nd2* (TIFF is not looked at) |
  | only Default Image File Type `.nd2` | yes | – | `.nd2` | *read X.nd2* |
  | only Default Image File Type `.nd2` | yes | yes | `.nd2` | *read X.nd2* (TIFF is not looked at) |
  | Default Image File Type `.nd2` + Override Image File Type `.tiff` | yes | – | `.nd2` | *read X.nd2* |
  | Default Image File Type `.nd2` + Override Image File Type `.tiff` | – | yes | `.tiff` | *read X.tiff* |
  | Default Image File Type `.nd2` + Override Image File Type `.tiff` | – | only `X.tif` | `.tif` | *read X.tif* |
  | Default Image File Type `.nd2` + Override Image File Type `.tiff` | – | `X.tiff` and `X.tif` | `.tiff` | *read X.tiff* + **warning**: *both .tiff and .tif found; read .tiff, ignored .tif* |
  | Default Image File Type `.nd2` + Override Image File Type `.tiff` | yes | yes | `.tiff` | *read X.tiff* + **warning**: *both .tiff and .nd2 found; read .tiff, ignored .nd2* |
  | anything | neither | | – | **error**: file not found, recording skipped |

- **Same rule for recording and brightfield.** For brightfield, the suffixes `-BF`, `-BF1`,
  `-BF2` are tried for Override Image File Type first, then for Default Image File Type.
- **Report which file was read**: one log line per recording and per brightfield.

- One shared helper in `paint-shared-utils` implements this. The validator, the plugin and the
  Viewer all use it, so they agree on which file belongs to a recording.
- Create Experiment: preset filters and name parsing accept `.nd2`, `.tiff` and `.tif`.
- Calibration of a TIFF is guarded by part 3: a TIFF without pixel size is refused. This applies
  equally to `.tiff` and `.tif` files.

### Part 5 — Recording name and extension

**Rule: what `Experiment Info.csv` states explicitly wins; otherwise the JSON decides.**

- **New files**: `ExperimentInfoWriter` stores the recording name **without** extension
  (`221012-Exp-1-A1-1`). The extension belongs to the file, not to the recording; which
  extensions are possible is set by `Default Image File Type` and `Override Image File Type` in the `Recording` section.
- **Recording Name without extension**: the normal lookup of part 4 (`Override Image File Type` if present,
  otherwise `Default Image File Type`).
- **Recording Name with an extension** (old files, e.g. `221012-Exp-1-A1-1.nd2`): exactly that
  file is read — no lookup, no `Override Image File Type` preference. If it is missing: error, as for any
  missing file. Old files are honoured, and the existing bug (looking for `….nd2.nd2`) is gone.
- **What counts as an extension**: only the known image extensions `.nd2`, `.tiff` and `.tif`
  (case-insensitive), not anything after a dot. A name such as `…-10.5nM-001` has no extension.
- **Brightfield** with an explicit extension uses the same extension: `X.nd2` →
  `X-BF.nd2`, `X-BF1.nd2`, `X-BF2.nd2`.
- **Log** says why the file was chosen:

  > 221012-Exp-1-A1-1: read 221012-Exp-1-A1-1.nd2 (extension given in Experiment Info.csv)

- **The extension is only used to find the file**. Everywhere else — the tracks file
  name (`<name>-tracks.csv`), `Tracks.csv`, `Recordings.csv`, `Squares.csv`, the Viewer — the
  name without extension is used (`221012-Exp-1-A1-1`), so old and new projects give the same
  output. All `Experiment Info.csv` files in the test project already have names without
  extension, so their output does not change.
- **Experiment Name**: Create Experiment fills it in with the name it already uses
  for the experiment folder (the images folder name, `CreateExperimentUI.java:271-272`). Today
  it is left empty and ends up empty in `Tracks.csv` (`RunTrackMateOnRecording.java:227`); the
  Viewer keys its overrides on it.
- **History**: since the first Java version (`0cba1dce`, 2025-09-28) Create Experiment has
  written the full file name and an empty Experiment Name, and the plugin has always appended
  `.nd2` (at least since `e9d63a84`, 2025-09-19). An `Experiment Info.csv` from Create
  Experiment has never worked without being corrected by hand.

---

### Old projects

Projects whose `Paint Configuration.json` has no `Recording` section:

- **Configuration**: today `PaintConfig` silently completes a file that lacks keys
  (`PaintConfig.java:92-99`: `backfillMissing`, then save). That stays so for all other sections,
  but not for `Recording`: the section states what is assumed about the data, so it is never
  added without the user agreeing.

  When a project is opened whose `Recording` section is missing, or lacks keys, the user gets a
  very clear message listing what is missing and what would be assumed:

  > This project's Paint Configuration.json has no Recording section. Glyco-PAINT will assume:
  > Standard Number of Frames 2000, Frame Interval 0.05 s, Pixel Size 0.1603251 µm,
  > Image Width 512, Image Height 512, Default Image File Type .nd2.
  > Add these values to Paint Configuration.json and continue?

  For a partly filled section, only the missing keys and their assumed values are listed.

  - **Yes**: the missing keys are written to the file with these values, and the run continues.
    These are exactly today's constants, so the project computes as before.
  - **No**: the run stops, with the message *"Fill in the Recording section in Paint
    Configuration.json and start again."* Nothing is computed with values the user did not
    accept.
  - **Without a screen** (tests, `-Djava.awt.headless=true`, batch): there is no one
    to ask. The defaults are used for this run, with a clear warning in the log, and nothing is
    written to the file.

  The question is asked once per project, by whichever app opens it first (TrackMate plugin,
  Generate Squares, Viewer). `paint-shared-utils` must stay UI-free, so the question goes through
  a hook that GUI apps register, the same way the logger only writes to a UI sink if a GUI app
  registered one; without a registered hook, the headless behaviour applies.

  `Override Image File Type` is never added, so the project stays ND2 only.
- **Existing output** (`Tracks.csv`, `Squares.csv`, `Recordings.csv`) is not touched. Only a
  new run changes anything.
- **Re-running Generate Squares** on an old project: identical output for 2000-frame recordings;
  for recordings with another number of frames the density changes, with a warning (e.g.
  230417-Exp-1-A1-1).
- **`Recordings.csv` without `Number of Frames`** (or 0): the standard is used, with a warning
  (part 2).
- **Re-running TrackMate** on an old project: check A now applies, so a recording that does not
  match is refused where it used to be processed. Of the 251 measured recordings, only the
  71-frame 221012-Exp-2-A3-4 is refused.

## 4. Effect on the scientific output

| Recordings | Effect |
|---|---|
| 2000 frames, settings unchanged | **None.** 2000 × 0.05 = 100 s, as before |
| Other number of frames | Density changes: e.g. 230417-Exp-1-A1-1 −9.5 % (÷ 2211/2000); a 71-frame recording × 28 |
| Refused by part 3 | No longer processed (in section 2.3 only the 71-frame 221012-Exp-2-A3-4) |

- **Golden master**: the three reference recordings all have 2000 frames, so no change is expected
  and no re-blessing is needed. If it fails, the change is wrong.
- **TrackMate gate**: the TrackMate step is unchanged. The reference crop is an ImageJ-TIFF of
  64 × 64 pixels and 500 frames, calibrated (0.160325 µm, 0.05002 s), so it would fail the
  image-size and minimum-frames checks. That is why check A does not run inside
  `RunTrackMateOnRecording.track`, which the gate calls directly (part 3); the gate is not
  affected.

A change note in `doc/` is required for part 2 (scientific behaviour).

---

## 5. Tests (written first, each failing before the fix)

- Density uses the recording's number of frames: 2000 (unchanged), 2211, 71.
- Warning when frames ≠ standard; fallback with warning when frames is 0.
- Config: the `Recording` keys have defaults, are backfilled, are read from the stored file;
  `Override Image File Type` is not backfilled, is not marked as not in use, and can be read.
- Missing or partly filled `Recording` section: the hook is asked with exactly the missing keys
  and their defaults; *yes* writes them and continues; *no* stops the run and writes nothing;
  no hook (headless) uses the defaults, warns, and writes nothing. Other sections are still
  backfilled silently.
- Geometry: the square grid and square area follow `Pixel Size`, `Image Width` and
  `Image Height` from the config; with the defaults they equal the current values.
- Minimum frames: 1600 frames processed (warning), 1599 refused; follows a changed standard.
- Validator: one refused recording among good ones → all problems reported, run aborted;
  a recording with `Process Flag = false` is not checked; warnings alone do not abort.
- Check A: calibrated / missing pixel size / pixel size off / interval off / interval missing /
  wrong image size — on small synthetic `ImagePlus` objects, headless.
- Image lookup, for recording and brightfield: `Override Image File Type` set to `.tiff` and to
  `.tif` (same behaviour); only nd2, only tiff, only tif, tiff + tif (tiff read, warning), nd2 + tiff (tiff read,
  warning), none; each row of the table in part 4, including no file types (only nd2); invalid
  image file type value (default, reported once); the file read is logged.
- `ExperimentInfoWriter`: recording name without extension; `.tiff` and `.tif` names parsed like `.nd2`.
- Explicit extension in `Experiment Info.csv`: `X.nd2` reads `X.nd2` even if `X.tiff` exists and
  `Override Image File Type` is set; `X.nd2` missing → error; brightfield follows the same extension; a name
  with a dot that is not a known extension (`…-10.5nM-001`) goes through the normal lookup;
  extensions are case-insensitive; the log line names the reason; output (tracks file name and
  all CSV columns) uses the name without extension.
- `ExperimentInfoWriter`: Experiment Name is filled in with the experiment folder name.

`TESTING.md` is updated accordingly.

---

## 6. Order of work

Each step is one themed commit, and the full test suite (including both gates) passes after each.

1. Part 1 — `Recording` section: defaults, optional keys in the config mechanism, the question
   when the section is missing (hook, headless behaviour), the code reading the values instead
   of the constants, the log line (no output change).
2. Part 2 — density with actual frames + warnings + change note.
3. Part 3 — check A (including the 80 % minimum) in the validator and when the image is opened;
   a refusal aborts the run.
4. Part 5 — recording name and extension, Experiment Name, in Create Experiment and the lookup.
5. Part 4 — TIFF input (`Default`/`Override Image File Type`).
6. Documentation: `doc/Manual.md` (assumptions, where to set them, what happens on a mismatch;
   TIFF requirements), `doc/Features.md`, `TESTING.md`.

Parts 1–3 are useful on their own, for ND2 only; part 4 depends on 3 and 5.

---

## 7. Implementation notes

Where the implementation differs from the proposal above, or the proposal turned out to be
incomplete:

- **Section 2.3 undercounted 221012.** It lists 11 recordings; the folder holds 20. Check A
  refuses two of them: `221012-Exp-2-A3-4` (71 frames) and `221012-Exp-4-B4-1` (500 frames). The
  other experiments were not counted again, so the totals in this note (251 recordings, one
  refused) are not reliable.
- **The question is asked for new projects too.** The proposal added the Recording section to a
  new project without asking; it is now never added without the user agreeing. The question is
  asked when an application starts and again when a run starts.
- **A value that is not valid stops the run**, rather than being reported and replaced by the
  default.
- **No hook for the question.** The question is a check at application start and run start in
  `paint-ui-common` (`RecordingSettingsCheck`), as the existing check for a configuration file
  with a typing error (`ConfigFileCheck`); the result is the same.
- **The Viewer's 512 × 512 is a display size** (`SquareGridPanel.DISPLAY_SIZE`), not read from
  Image Width and Image Height: an image of another size is scaled to it.
- **Check A warnings** are given when the recording is opened, not by the check before the run;
  that check reports the refusals only.

