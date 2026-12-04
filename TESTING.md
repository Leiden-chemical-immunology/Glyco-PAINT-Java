# What the tests check

This is a plain-language guide to the automated tests: what each one actually protects, and —
just as important — what it does not. Around 180 tests run on every build, on every push via
GitHub Actions, and in the release tool before it builds anything.

To run them all:

```bash
mvn clean test
```

The point of a test here is not to prove the science is right. It is to make sure that a change
made next month does not quietly break something that worked today. Most of the tests below exist
because something *did* break, or came close to it.

---

## The one that matters most: the golden master

`GenerateSquaresRegressionGateTest`

This runs the whole Generate Squares pipeline on a stored sample project and compares every number
it produces against a saved "known good" result. If a change alters a single tau, R², density or
visibility flag anywhere, this test fails and names the column and row that moved.

This is the safety net that lets everything else be changed with confidence. It answers the only
question that really matters: *did my change alter the scientific output?*

If a change is *supposed* to alter the output, the golden result has to be deliberately re-blessed
(`-Dpaint.updateGolden=squares`) — which means such a change can never happen by accident or go unnoticed.
Each gate has its own name for this (`squares`, `trackmate`), so accepting a change in one gate
cannot quietly accept a change in the other. Missing reference data makes a gate fail, never skip.

The Generate Squares golden master starts from a stored `Tracks.csv`, so it does not test TrackMate
itself. That is the job of the second gate:

`TrackMateRegressionGateTest`

This runs the plugin's own TrackMate step (the same settings, detection, spot limit, linking and
edge-track exclusion as a real run) on a small stored recording: a 64 × 64 pixel, 500-frame crop of
`221012-Exp-1-A1-1`, calibrated as Fiji reads it. The tracks are written as the plugin writes them
and compared, track by track and number by number, with a saved reference (280 tracks). A change to
the TrackMate settings, to the export, or a TrackMate upgrade that tracks differently, makes it
fail. Numbers may differ by one unit in the last written decimal (0.01), so that a minute
floating-point difference on another computer cannot fail it; counts and missing or extra tracks
must match exactly.

TrackMate normally links spots into tracks on several threads, and then the tracks differ slightly
from run to run. This test therefore always runs with *Deterministic Tracking* on (one thread), which
makes the result exactly reproducible; normal runs are not affected. It takes a second or two.
Re-blessing works the same way (`-Dpaint.updateGolden=trackmate`). Loading the ND2 file itself is not covered:
the test recording is a TIFF.

## What "the same" means: the comparison engine

`TableComparerTest`, `PaintStrictComparatorTest`, `CsvSourceTest` — 20 tests

The golden-master test is only as trustworthy as its notion of "identical", so the comparison
engine is itself tested. These pin down that:

- Rows in a different order are still the same data (order is not meaning).
- Two numbers that differ only in the last decimal place count as equal; a real difference does not.
- `NaN` matches `NaN`, an empty cell matches a zero, and `TRUE` matches `true`.
- Columns that change every run by design — timestamps, run durations — are ignored rather than
  reported as differences every single time.
- Quoted commas inside a CSV field are read as one field, not two.

Without these, the golden gate would either cry wolf constantly or, worse, stay silent when it
should not.

## The mathematics

`CalculateTauFitTest` (5), `SquareGeometryTest` (4), `GridSizeTest` (3)

The tau fit is checked against a curve whose answer is known in advance, and — equally important —
it is checked to *fail safely*: too few points, null input, or mismatched arrays return `NaN`
rather than a confident, wrong number.

The geometry tests confirm that the squares actually tile the image: their areas sum to the whole
image, and each square's size follows from the number of squares. `GridSizeTest` checks every grid
size offered in the dropdown (5×5 up to 40×40), because the Viewer once rejected perfectly valid
25×25 projects — the list of "allowed" layouts had fallen out of step with the list users could
actually choose from.

## Reading and writing the data files

`SquaresTableIoRoundTripTest`, `TracksTableIoRoundTripTest`, `ExperimentInfoTableIoRoundTripTest`,
`TableIoSchemaTest` — 8 tests

A "round trip" test writes an object out to CSV, reads it back, and checks that nothing changed on
the way. This catches the whole family of bugs where a column is written in one order and read in
another, and two values quietly swap places.

The schema tests fix the exact columns of Squares, Tracks, Recordings and Experiment Info. If
someone adds, removes or renames a column, they find out immediately rather than when an old
project fails to open. A file with the wrong header is rejected outright instead of being read as
nonsense.

## Configuration

`ConfigStoreTest` (6), `PaintConfigBackfillTest`, `PaintConfigNoWriteOnReadTest`,
`GenerateSquaresConfigDensityRatioTest` (2), `SweepConfigTest` (3)

These pin down how the application behaves when the configuration file is missing, damaged or
incomplete:

- No configuration file → one is created with sensible defaults, rather than the program failing.
- A **damaged** file is detected *without touching it*, so that an application start or a run can
  refuse and let the user correct it. Only when a damaged file is loaded anyway is it backed up
  before being replaced, so nothing the user wrote is lost.
- An empty file counts as damaged (this used to slip through and cause a confusing failure later).
- A missing setting → the default is used, and *simply reading* a setting never writes to disk.
  That last one matters: reading a config should not modify it.

These tests check a value that must really be in the file by reading the file itself
(`StoredConfig`), not through a getter with an impossible default such as `-1`: the check below
would rightly report such a default.

### The defaults list decides which settings exist

`PaintConfigKeysTest` (4), `PaintConfigNotInUseTest` (6)

The list of defaults in `DefaultConfigLoader` is the one place that says which settings exist.
It fills in missing settings, and it decides which settings in a file are marked `-not-in-use`.
So it must be exactly right, and these tests make sure it stays so:

- Every setting the code reads is in the list, every setting in the list is read, and the default
  the code passes when reading is the same as the one in the list. Add a setting to the code and
  forget the list, remove a setting and leave it in the list, or change a default in one place
  only, and the build fails.
- A setting or section in a file that is not in use is renamed with `-not-in-use`, keeps its value
  and its place, and is marked only once. The saved experiment selection is never touched. A
  replaced setting (`Exclude Edge Tracks`) is converted, not marked. A misspelled setting is
  marked and the real one gets its default.

### Individual settings

`PaintConfigEdgeTrackExclusionTest` (5), `PaintConfigLogLevelTest` (3), `PaintConfigReportOnceTest` (2),
`ExcludeEdgeTracksTest` (5)

- **Edge Track Exclusion:** the default (`None`), the three values, an invalid value, and the
  conversion of the old `true`/`false`. `ExcludeEdgeTracksTest` checks on a small hand-made
  TrackMate model which tracks each of the three modes removes, and the counts at start, at end
  and full length.
- **Log Level:** the default (`INFO`), the four values in any case, an invalid value.
- **An invalid value is reported once per run.** Settings are built once per experiment, so the
  same mistake used to appear several times in one run. It must appear once, and again at the
  start of the next run.

### The Recording section: what a recording is expected to be

`RecordingConfigTest` (18), `RecordingSettingsCheckTest` (8), `GridSizeTest` (4),
`SquareGeometryTest` (5), `DensityFramesTest` (2)

The `Recording` section holds the standard number of frames, the frame interval, the pixel size,
the image size and the image file type. The calculations use these values; they used to be fixed
constants in the code. The tests check:

- **With the defaults, nothing changes.** The defaults are exactly the former constants, and the
  image size in µm and the recording duration come out bit for bit the same. Both regression
  gates run on projects without the section, on the defaults.
- **The values are really used.** The square grid follows a different pixel size and image size;
  the square area follows the image size it is given.
- **The section is never added without the user agreeing,** not to a new project and not to an
  older one: it states what is assumed about the data. The question lists exactly the missing
  settings with the values that would be assumed; Yes writes those and keeps the values already
  there, No writes nothing and stops. A complete section is not asked about.
- **Without anyone to ask** (headless, tests), the defaults are used with one warning per run, and
  they do not reach the file, not even through a later save of another setting.
- **A value that is not valid refuses the run.** Each one is named (0, negative, not a number, not
  a whole number, an unknown image file type); Cancel writes nothing; Try Again after correcting
  the file reads it again and goes on.
- **`Override Image File Type`** has no default: it is never added, but when the user adds it, it
  is kept, not marked as not in use, and read.
- **Density uses the recording's own number of frames** (`Number of Frames` × `Frame Interval`).
  2000 frames give bit for bit the former duration. A reference recording computed as 2211
  frames gets densities of 2000/2211 of the 2000-frame values, with one warning; an unknown
  number of frames falls back to the standard, also with a warning. See
  `doc/Change Note - Density with Actual Number of Frames.md`.

### Check A: each recording against the Recording section

`RecordingCheckTest` (11), `ImageRootValidatorTest` (4), `RecordingHeaderReaderTest` (4)

Before a TrackMate run starts, every recording to be processed is compared with the `Recording`
section, on its file header; the same check runs again on the opened image.

- **What can be corrected for gives a warning:** another number of frames (density uses the actual
  number), no frame interval in the file.
- **What cannot refuses the recording:** fewer than 80 % of the standard number of frames (1600
  pass, 1599 do not; the minimum follows the standard), another image size, a pixel size more than
  0.1 % off or missing, a frame interval more than 1 % off. Every failure is named, not only the
  first.
- **Real deviations pass:** the 2024 recalibration (0.160280 µm, −0.03 %) and the recording with a
  broken time stamp (0.049522 s, −0.96 %).
- **One refused recording stops the whole run,** with every refusal listed and one line saying what
  to do; a recording with Process Flag false is not checked; warnings alone do not stop the run; a
  file whose header cannot be read is refused and the others are still checked.
- **Reading the properties:** from the header of the calibrated TIFF crop (500 frames, 64 × 64,
  0.160325 µm, 0.05002 s), and from an opened image, in µm and s, with other units converted and
  an uncalibrated image giving no pixel size and no frame interval. Reading an ND2 header is not
  tested automatically (no ND2 file in the repository); it was checked by hand on the 20 recordings
  of 221012.

### The recording name and its image file

`ExperimentInfoRecordingNameTest` (5), `RecordingFilesTest` (14), `RecordingsCsvNameTest`,
`ExperimentInfoWriterTest` (5), `CreateExperimentFiltersTest` (2)

Create Experiment used to write the recording name with its `.nd2` extension and leave the
Experiment Name empty, and the plugin then looked for `….nd2.nd2`: such a file never worked without
correcting it by hand.

- **What `Experiment Info.csv` states wins.** A name with an extension (`.nd2`, `.tiff`, `.tif`, in
  any case) is read as exactly that file, also with an Override Image File Type and a TIFF there,
  and its brightfield with the same extension. A dot elsewhere in a name, as in `10.5nM`, is not an
  extension.
- **TIFF (part 4), on files in a temporary folder, row by row of the table in the analysis note.**
  Without `Override Image File Type` only the Default Image File Type is looked at, also when a
  TIFF is there. With it (`.tiff` or `.tif`, either accepting both), a TIFF is read when there is
  one, otherwise the `.nd2`. Both `X.tiff` and `X.tif`: `X.tiff`, with a warning naming `X.tif`; a
  TIFF and an `.nd2`: the TIFF, with a warning naming the `.nd2`. The same for the brightfield
  (`-BF`, `-BF1`, `-BF2`). Each choice comes with the log line saying which file is read and why.
  The whole chain was also checked by hand on a real flat-field-corrected TIFF (2000 frames,
  calibrated), which passes check A.
- **All output uses the name without extension** (`Recordings.csv` included), so old and new
  projects give the same output; and writing `Experiment Info.csv` back (single mode's Save) keeps
  a name with extension as it was written.
- **Create Experiment** lists `.nd2`, `.tiff` and `.tif` recordings in its preset filters (the
  `Exp` preset used to require exactly one digit before `-Exp` and matched no real name), writes
  names without extension, fills in the Experiment Name with the
  folder name, and reads condition and replicate from `.nd2`, `.tiff` and `.tif` names alike. The
  rows are sorted by condition, replicate and name (A2-2 before A2-10), with what could not be
  read at the end; a name with a letter after the replicate (`…-A1-1a`) still gets its condition.

## Regional settings: decimal commas and semicolons

`SemicolonCsvTest` (7), `RecordingsCsvFromSemicolonTest`, `NumberInputTest` (2),
`SquaresParamsPanelInputTest` (2)

**All tests run with Dutch regional settings** (decimal comma), on every machine: the parent POM
sets it for the test runner. Code that depends on the computer's settings then fails on a Mac and
on GitHub as well, not only on a Dutch Windows machine, where the check messages once wrote
`0,2100 µm`.

- **An `Experiment Info.csv` saved by a Dutch Excel** (semicolons between the columns, decimal
  commas) is read exactly as the same file with commas and points, by the table reader, the
  validator, the consistency check and the Process Flag count. The separator is taken from the
  header line, also behind an Excel BOM; a header with both is refused. Writing the file back keeps
  its format; a comma file or a new file gets commas and points as before. A TrackMate run on such a
  file writes `Recordings.csv` with commas and points.
- **Numbers in a CSV**: a decimal comma is read as a point; `NaN` (a Tau that could not be fitted)
  and `1E-3` are read as before; `1,000.5` is refused.
- **Numbers typed in the dialog** (Min Required R², Min Required Density Ratio, Max Allowable
  Variability): `0,5` is read as 0.5. A value that is not a number is reported when OK is pressed;
  it used to be replaced by its default without a word.

## Checking the user's data before trusting it

`JsonValidatorTest` (7), `FileValidatorTest` (4), `ConditionConsistencyCheckerTest` (5),
`ValidationResultTest` (7)

Malformed JSON — a trailing comma, an unclosed brace, an empty file — is caught and reported
clearly, rather than causing an obscure crash further down the line. For a typing error, the line
where reading stopped and its text are given, which is what the "needs correcting" message shows
the user.

The consistency checker verifies that recordings that claim to be the same experimental condition
really do agree with one another (same probe, same concentration). If two recordings disagree, the
user is told once, plainly — not the same complaint repeated for every row.

## The Viewer's overrides — 34 tests

`RecordingExcludeRoundTripTest` (12), `SquareOverrideRoundTripTest` (10),
`RecordingOverrideRoundTripTest` (8), `ApplyRecordingOverridesTest` (4)

When you exclude a recording in the Viewer, or assign a cell ID to a square, or change the
selection thresholds, the decision is stored in a CSV in the `Viewer` folder and applied to the
data on export. These tests write down the rules — which, until now, existed only in the code:

**The override file is the master record.** When the data is loaded or exported, the exclusions are
rebuilt *entirely* from `Recording Exclude.csv`. Anything marked excluded by other means is
cleared. This looks like data loss and is deliberate: it is what guarantees that what you see is
exactly what you chose. It was very nearly "corrected" as a bug — the tests now state plainly that
it is not one.

**Editing one thing does not disturb another.** Assigning a cell ID to one square leaves the other
squares' assignments alone. Changing thresholds for one recording leaves the other recordings
alone. Applying an override to recording A does not touch recording B's squares.

**Zero means "remove", not "cell zero".** Setting a square's cell ID to 0 deletes the override
rather than assigning it to a cell named 0.

**Names that are prefixes of other names stay separate.** Recording `…-A1-1` must never be confused
with `…-A1-10`. This is not hypothetical: two real bugs of exactly this kind were found in the
Viewer — one showed the squares of the wrong recording, another displayed the wrong image. Several
tests now guard it explicitly.

## Small things that are easy to get wrong

`BooleanUtilsTest` (5), `MiscellaneousTest` (4), `PaintLoggerThrowableTest` (2),
`PaintLoggerMultiLineTest` (2), `PaintLoggerLiteralTextTest` (2), `ExperimentInfoRowTest` (3)

Reading `TRUE`, `true`, ` Yes ` and `1` from a CSV as the same thing. Formatting a duration. Making
sure that when an error is logged with an exception, the stack trace actually reaches the log file
— because a swallowed cause is the difference between a five-minute diagnosis and an afternoon.
A message of several lines is logged as one block, its lines starting under the text of the first
line rather than at the left margin. Text logged without values is logged as it is: a `%` in a
validation message or a file path is not read as a format code (it used to make a refused
TrackMate run report "Conversion = ')'" instead of the refusals).

## The release tool

`GitUtilsTest` (3), `MavenSupportTest` (6), `FileOpsTest` (4)

Only the parts of `ReleaseNewVersion` that can go wrong quietly: that a release commits only the
tracked `pom.xml` files and tags the commit that has the release version; that the build also
installs every module the released ones depend on; that the test run the tool starts first really
runs the tests (headless, as on GitHub, and not skipped); that a release build deletes the superseded
`-SNAPSHOT` test build of the same version and nothing else; and that a macOS `.app` folder is
accepted as a build artifact.

---

## What is **not** covered

Being clear about the gaps is as useful as listing the coverage.

- **The user interface.** No test clicks a button. Everything Swing-related — dialogs, panels, the
  movie player, whether the window re-enables after playback — must still be checked by hand.
  That includes: the Glyco-PAINT menu items being greyed out while a TrackMate dialog is open and
  the message when TrackMate is started twice; the "needs correcting" message with Try Again and
  Cancel; OK being available again after a run; the configuration file being read again when
  OK is pressed; and the Recording questions appearing when an application starts and at OK
  (what they say and do is tested, with the dialog replaced).
- **The rest of a TrackMate run.** The TrackMate step itself is covered (see the second gate), but
  loading the ND2 file, the brightfield and overlay images, the batch over a whole experiment, and
  check A on the opened image are exercised only by running the plugin.
- **Omero download, the installers, and the full release build.** Not covered; only the release
  tool's helpers above are.
- **Neighbour modes.** The override tests use the "Free" mode, where a square's visibility depends
  only on its own numbers. The "Relaxed" and "Strict" modes, where visibility depends on
  neighbouring squares, are exercised by the golden-master test but have no focused tests of their
  own.

## One thing that is not a test at all

`generatesquares/calc/CalculateTauTest` is **not** an automated test, despite its name and its
location in the test folder. It is a manual harness with a `main` method that draws the tau fit on
screen so it can be compared against Python by eye. It contains no assertions and nothing runs it
during a build. The real, automated tau tests are in `CalculateTauFitTest`.
