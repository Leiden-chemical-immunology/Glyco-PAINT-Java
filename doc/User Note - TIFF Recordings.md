# User Note: TIFF recordings

Date: 2026-12-03

Glyco-PAINT reads ND2 files from the microscope. It can also read TIFF files (`.tif` or
`.tiff`, the same format), for instance recordings that were flat-field corrected in Fiji. This
note takes you through it step by step. The full description is in the manual (*Recording
Section*, *Checking the Recordings* and *TIFF Recordings*).

## 1. Put the files in the right folders

The Images Root has one folder per experiment, with the same name as the experiment folder in the
Project Root. The recordings go in that folder, also when there are only one or two:

```
Images Root/
    250312/
        250312-Exp-1-A1-1.tif
        250312-Exp-1-A1-1-BF.tif        (brightfield, if you have one)
        250312-Exp-1-A1-2.tif
Project Root/
    250312/
        Experiment Info.csv
```

- A brightfield image has the name of its recording with `-BF`, `-BF1` or `-BF2` added. Without
  one, the run goes on, with a warning.
- The brightfield may stay an ND2 file (`250312-Exp-1-A1-1-BF.nd2`) next to TIFF recordings: a
  TIFF brightfield is used if there is one, otherwise the ND2 one. (Only if the Recording Name in
  `Experiment Info.csv` itself ends in `.tif`, the brightfield must be a `.tif` as well.)
- `.tif` and `.tiff` may be mixed.

## 2. Check each TIFF in Fiji

Open the TIFF in Fiji and choose **Image › Properties**. It must show:

| Field | Should be |
|---|---|
| Unit of length | `micron` |
| Pixel width and Pixel height | `0.1603` (or the pixel size of your microscope set-up) |
| Frames (t) | the number of frames, e.g. `2000` |
| Slices (z) | `1` |
| Frame interval | `0.05 sec` (if it is empty, 0.05 s is assumed, with a warning) |

A TIFF saved by Fiji from an opened ND2 file normally has all this. If not, fill in the right
values in the same dialog, press OK and save with **File › Save As › Tiff…**.

The frames must be **Frames (t)**, not Slices (z). If the dialog shows `Slices (z): 2000` and
`Frames (t): 1`, swap the two numbers.

## 3. Make the Experiment Info file

Use **Create Experiment**:

- **Project Root**: the Project Root.
- **Images Root**: here, choose the **experiment folder** inside the Images Root
  (`Images Root/250312`), not the Images Root itself. The experiment gets the name of this folder.
- Choose the files (the preset filters list `.nd2`, `.tif` and `.tiff`, without the
  brightfield files) and press **Process**.

Then fill in, in `Experiment Info.csv`, what Create Experiment cannot know: Probe Name, Probe Type,
Cell Type, Adjuvant, Concentration and **Threshold**, and the Condition and Replicate Number where
they are 0.

## 4. Tell the project to use TIFF

Open `Paint Configuration.json` in the Project Root and add one line to the **Recording**
section:

```json
"Recording": {
    "Standard Number of Frames": 2000,
    "Frame Interval": 0.05,
    "Pixel Size": 0.1603251,
    "Image Width": 512,
    "Image Height": 512,
    "Default Image File Type": ".nd2",
    "Override Image File Type": ".tif"
}
```

`".tif"` and `".tiff"` work the same: either reads both kinds of file. Mind the comma at the end
of the line before it.

If the file has **no Recording section** yet, the application asks, when it starts, whether the
values it would assume are right. Check them; if they are, choose **Yes** and the section is
written. Then add the `Override Image File Type` line.

Without this line, only ND2 files are read, even when the TIFFs are there.

## 5. Run TrackMate

Start TrackMate as usual. Before anything is computed, every recording is checked. For each
recording, the Paint Console then says which file was read:

```
   Recording '250312-Exp-1-A1-1' started TrackMate processing.
      250312-Exp-1-A1-1: read 250312-Exp-1-A1-1.tif (Override Image File Type)
```

If there is also an ND2 of the same recording, the TIFF is read, with a warning naming the ND2.

## If a message appears

If a recording is refused, **nothing is started**: every problem is listed first. Correct it, or
set the Process Flag of that recording to `FALSE` in `Experiment Info.csv`, and start again.

| Message | What to do |
|---|---|
| `Missing Image Root: …/Images Root/250312` | The experiment folder is missing in the Images Root, or has another name (step 1). |
| `Missing recording file: …/250312-Exp-1-A1-1.nd2` while the `.tif` is there | The `Override Image File Type` line is missing (step 4). |
| `Missing recording file: …` and no file of that name at all | The Recording Name in `Experiment Info.csv` does not match the file name. |
| `no pixel size in the file (image not calibrated). Refused.` | Fill in the pixel size in Fiji (step 2). |
| `pixel size 0.2100 µm, expected 0.1603 µm … Refused.` | The TIFF has another pixel size; was it scaled? Check in Fiji (step 2). If your set-up really has another pixel size, change `Pixel Size` in the Recording section. |
| `500 frames, minimum 1600 … Refused.` | The recording is too short for a reliable result; set its Process Flag to `FALSE`. If the TIFF shows the frames as slices, see step 2. |
| `image 256 × 256 pixels, expected 512 × 512 … Refused.` | The TIFF was cropped or binned; use the full image. |
| `frame interval 0.1000 s, expected 0.0500 s … Refused.` | The frame interval in the TIFF is wrong; correct it in Fiji (step 2). |
| `no frame interval in the file. Processed with 0.05 s` (warning) | Nothing needed, if 0.05 s is right. |
| `2211 frames, expected 2000 … density uses 2211 frames.` (warning) | Nothing needed: density is calculated with the actual number of frames. |
| `no brightfield file found` (warning) | Nothing needed; add a `…-BF.tif` if you want a brightfield image in the Viewer. |
| `The Recording section of Paint Configuration.json has a value that is not valid` | A value in the Recording section is wrong, e.g. a typing error; the message names it. |
