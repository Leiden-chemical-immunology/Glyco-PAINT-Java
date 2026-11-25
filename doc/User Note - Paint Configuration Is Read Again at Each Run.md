# User Note: Paint Configuration is read again at each run

Date: 2026-11-25

## What changed

`Paint Configuration.json` used to be read once, when you started TrackMate, Generate
Squares or the Viewer. A change you made in the file afterwards was only used after a restart,
and could even be overwritten.

The file is now read again every time a run starts:

- **TrackMate batch, Generate Squares, Viewer:** when you press OK in the project dialog.
- **TrackMate single:** every time you press Calculate.

So you can leave the application and the dialog open, change a value in the file, save it,
and start the next run. Selecting another project also uses that project's own file.

## What to keep in mind

- **Values that are also in the dialog come from the dialog.** These are the squares
  parameters (grid size, min R², min density ratio, max variability), Deterministic,
  running Generate Squares after TrackMate, and the experiment selection when you save it.
  Change those in the dialog, not in the file: the dialog writes its values to the file when
  you press OK.
- **A run that is already going is not affected.** A change applies from the next run.
- **The log level is not in this file** and still needs a restart.

## If the file contains a typing error

A file that cannot be read no longer leads to a run on default values. Instead you get a
message that names the file and the line:

```
The configuration file of this project contains a typing error:

    /Users/you/My Project/Paint Configuration.json

    Line 16:   "Min Tracks to Calculate": 5

The mistake is on this line or just before it. Often a comma or a
quotation mark is missing at the end of the line above.
```

Correct the file in your editor, save it, and choose **Try Again**. The application then
continues. **Cancel** stops; nothing is started and your file is left as it is.

This check is done when the application starts and each time a run starts. In TrackMate
single mode the message appears in the status line of the dialog; press Calculate again after
correcting the file.
