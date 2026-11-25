# User Note: Starting TrackMate and repeated runs

Date: 2026-11-25

## Only one TrackMate at a time

Run Batch and Run Single share the same settings and log file, so only one of them can be
open at a time.

- **The menu shows it.** While a TrackMate dialog (Run Batch or Run Single) is open, both
  items under **Plugins > Glyco-PAINT** are greyed out. They become available again as soon
  as the dialog is closed.
- **A second start is refused.** If TrackMate is started in another way while a dialog is
  open, for example from the FiJi search bar, nothing new opens. You get a message saying
  what is already open, for example:

  ```
  Run Batch is already open.
  Close it before starting Run Single.
  ```

  The open dialog is brought to the front.

To switch between Run Batch and Run Single, close the open dialog first.

## Starting another run without changing the dialog

After a run, **OK** is available again straight away, also when nothing in the dialog was
changed. Before, OK stayed greyed out until something in the dialog was changed.

This matters because `Paint Configuration.json` is read again at the start of every run (see
*User Note - Paint Configuration Is Read Again at Each Run*). You can therefore change a value
in that file, save it, and press OK again to run with the new value.

This also applies after a run that ended with errors, so you can correct the cause and try
again.

## A setting with an invalid value is reported once per run

When a setting in `Paint Configuration.json` has a value that is not valid, the error is now
shown once, at the start of the run, for example:

```
[ERROR] Invalid 'Edge Track Exclusion' value 'Alll'. Valid values are 'None', 'All', 'All Except Full Length'. 'None' is applied.
```

Before, the same error could appear several times in one run: once for each experiment and
once more at the end. As long as the value is not corrected, the error appears again at the
start of the next run.

## Run Generate Squares after TrackMate

Whether Generate Squares runs after TrackMate is decided by the **Run Generate Squares after
TrackMate** checkbox at the moment you press OK. Nothing changes in how you use it; the run
simply no longer looks this up again at the end.
