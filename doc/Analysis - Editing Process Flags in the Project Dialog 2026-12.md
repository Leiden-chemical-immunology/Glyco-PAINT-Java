# Analysis — Editing Process Flags in the Project Dialog

Date: 2026-12-03. Status: **proposal — nothing changed in the code yet.**

## 1. Why

Which recordings of an experiment are processed is set by `Process Flag` in its
`Experiment Info.csv`. Changing it now means opening that file in an editor or Excel, finding the
row and saving: error-prone, and Excel can change the format of the file.

It is needed more often now: check A (`doc/Analysis - Recording Assumptions and TIFF Input
2026-12.md`, part 3) stops a TrackMate run when a recording does not match the assumptions, and
one way out is to set `Process Flag` to false for that recording.

## 2. Proposal

- In the experiment list of the project dialog, a **right-click** on an experiment gives
  **Edit Process Flags…**. It does not need to be easy to find: no extra button or double-click.
  The list is part of the shared project dialog, so this works in TrackMate (batch), Generate
  Squares and the Viewer.
- It opens a window with the recordings of that experiment:

  ```
  ┌─ Recordings of 221012 ─────────────────────────────────────────────────┐
  │  Process   Recording            Condition  Replicate   Check            │
  │   [x]      221012-Exp-1-A1-1        1          1                        │
  │   [x]      221012-Exp-1-A1-2        1          2                        │
  │   [ ]      221012-Exp-2-A3-4        2          4       71 frames:       │
  │                                                        refused          │
  │  [Select All] [Clear All]                          [Save] [Cancel]      │
  └─────────────────────────────────────────────────────────────────────────┘
  ```

  - Only **Process** can be changed; Condition and Replicate are shown for orientation.
  - **Check**: the result of check A for each recording, read from the file headers when the
    window opens (`RecordingHeaderReader.fromFile`, `RecordingCheck.check`): the refusals, and the
    warnings in a lighter style. About 0.3 s per ND2. If the Images Root is not set or not
    reachable, the column says so and the rest of the window works as usual.
  - **Save** writes only the `Process Flag` column of `Experiment Info.csv`. Everything else is
    left exactly as it is: the other columns, their order, the other rows, and how values are
    written (`TRUE`, `1`, `Yes`). A changed flag is written as `TRUE` or `FALSE`.
  - **Cancel** changes nothing.
- **Windows**: if the file is open in another program (Excel), it cannot be written. The user gets
  a clear message to close it and save again; nothing is half written.

## 3. Points to keep in mind

- `Experiment Info.csv` is the user's own input file; until now the applications only read it
  (Create Experiment writes a new one). This is the first place that changes an existing one.
- `Process Flag` also decides which recordings Generate Squares processes, so a recording switched
  off here is left out of the results until it is switched on again.
- The condition consistency check (`ConditionConsistencyChecker`) is not affected: it looks at
  probe, concentration and the like, not at `Process Flag`.

## 4. Tests (written first)

- Saving changes only the `Process Flag` values that were changed; every other byte of the file is
  the same (other columns, order, other rows, `1`/`Yes` spellings untouched).
- Cancel leaves the file unchanged.
- A file that cannot be written gives the message and leaves the file unchanged.
- The check column: a refused recording shows its refusal; without a reachable Images Root the
  window still opens.

Not covered automatically: the right-click and the window itself (Swing), to be checked by hand.

## 5. Order

A separate piece of work, after the Recording assumptions work (steps 3 to 6).
