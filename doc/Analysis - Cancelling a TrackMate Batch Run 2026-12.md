# Analysis — Cancelling a TrackMate Batch Run

Date: 2026-12-03. Status: **proposal — nothing changed in the code yet.**

## 1. The problem

Cancelling a TrackMate batch run leaves the experiment in a state in which Generate Squares
cannot run.

Why (`RunTrackMateOnExperiment.runTrackMateOnExperiment`):

- At the start of an experiment, `Recordings.csv` is opened for writing. That empties the old file
  at once.
- A row is written each time a recording is finished.
- On Cancel the loop stops and the file is closed with only the rows written so far: the
  recordings after the cancel are missing, and the old content is gone.
- `Tracks.csv` is assembled from the per-recording `…-tracks.csv` files only at the end; on Cancel
  that step is skipped, so the old `Tracks.csv` stays. A half-written `Recordings.csv` next to an
  old `Tracks.csv` that does not match it.
- The per-recording `…-tracks.csv` files and the images (`TrackMate Images`, `Brightfield Images`)
  of the recordings finished before the cancel are already overwritten.

## 2. What is wanted

**On Cancel, nothing of the run survives: the whole run, all experiments in it.** The project is
exactly as it was before OK was pressed. A run that is not cancelled replaces the results as
before.

Example: a batch of 221012, 230417 and 230516; 221012 is finished, Cancel during 230417. Afterwards
all three are as they were before the run, 221012 included.

It must work on Windows as well as macOS.

## 3. Proposal

### 3.1 Write to a temporary folder, move into place at the end

- During the run, everything an experiment produces is written to a folder
  **`TrackMate run in progress`** inside that experiment's folder: `Recordings.csv`, `Tracks.csv`,
  the `…-tracks.csv` files, and the images in their `TrackMate Images` and `Brightfield Images`
  subfolders. The input (`Experiment Info.csv`, the images in the Images Root) is read where it is.
- When the whole run is finished, the contents of every temporary folder are moved into place,
  replacing the old files; then the temporary folders are deleted.
- On Cancel, the temporary folders are deleted. Nothing in the experiment folders has changed.
- Generate Squares after TrackMate (if checked) runs only after everything is in place, as now only
  after a successful run.

This is possible without touching the TrackMate step itself: `RunTrackMateOnRecording` writes
only to the folder it is given (three places: `…-tracks.csv`, `TrackMate Images`,
`Brightfield Images`), and takes the experiment name from `Experiment Info.csv`, not from the
folder name. The TrackMate regression gate calls `RunTrackMateOnRecording.track`, which writes
nothing, so it is not affected.

### 3.2 Windows

- **Open files.** On Windows a file that is open in another program (`Recordings.csv` in Excel, an
  image in the Viewer) cannot be replaced or deleted. Before anything is moved, every file that
  would be replaced, in all experiments, is checked. If one cannot be replaced, nothing is moved
  and the user gets a message naming the files: close them and choose **Try Again**, or
  **Cancel**, which discards the results of the run. Never half old, half new.
- **File by file.** On Windows a folder cannot replace a folder that still holds files, so files
  are moved one by one into the existing `TrackMate Images` and `Brightfield Images` folders.
- **Same drive.** The temporary folder is inside the experiment folder, so moving does not copy
  data, also on an external drive or in OneDrive.
- **Name.** A plain name, not one starting with a dot: a dot does not hide a folder on Windows, and
  a clear name says what it is if one is ever left behind.
- **Leftovers.** If Fiji still holds a file open when a temporary folder is deleted, or Fiji
  crashes during a run, a folder can be left behind. At the start of the next run it is cleared,
  with a message.
- **Path length.** Windows limits a full path to 260 characters. The extra folder name makes paths
  about 26 characters longer; very deep folder structures could reach the limit.

### 3.3 Where

| Class | Change |
|---|---|
| new `TrackMateRunStaging` (`paint-fiji-plugin`) | Prepare a temporary folder (clearing a leftover); check that every target can be replaced; move into place file by file; discard |
| `RunTrackMateOnExperiment` | Read input from the experiment folder, write output to the temporary folder |
| `RunTrackMateOnProject` | Prepare a temporary folder per experiment; at the end move all into place, or discard all on Cancel; the Try Again / Cancel message for open files |

Not changed: single mode (one recording, started from its own dialog), and the sweep, which
writes to fresh scenario folders and cannot be cancelled from a dialog.

### 3.4 What is not covered

- A crash or power cut while files are being moved into place (a fraction of a second at the end
  of a run) can still leave an experiment partly replaced. The message then names the experiment.
- Disk space: until the run is finished, the new files exist next to the old ones.

## 4. Tests (written first)

`TrackMateRunStaging`, on temporary folders, no TrackMate needed:

- A temporary folder is created empty; a leftover one, with files in it, is cleared.
- Moving into place replaces the files that were produced, nested folders included, leaves every
  other file of the experiment untouched, and removes the temporary folder.
- Discarding leaves the experiment folder exactly as it was (every file compared).
- A target that cannot be replaced is reported; with one such target in one experiment, nothing
  is moved in any experiment.

Not covered by automated tests: an actual Cancel during a TrackMate run, and a file held open by
Excel on Windows. Both are to be checked by hand.

## 5. Order

A separate commit, independent of the Recording assumptions work.
