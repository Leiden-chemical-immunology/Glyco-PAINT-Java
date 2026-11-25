# User Note: Unused settings are marked in Paint Configuration

Date: 2026-11-25

## What changed

Over time, `Paint Configuration.json` can collect settings that the software no longer
uses: settings from older versions, or a name with a typing error. Until now these stayed in
the file without any effect, and without anything telling you so.

Now, every time the file is read (when an application starts and when a run starts), each
setting and each section that is not used is marked by adding `-not-in-use` to its name, and
a warning is written to the Paint Console and the log file. For example:

```
[WARN] Paint Configuration.json: section 'Sweep Settings' is not used; renamed to 'Sweep Settings-not-in-use'.
[WARN] Paint Configuration.json: 'Min Track Duration' in section 'Generate Squares' is not used; renamed to 'Min Track Duration-not-in-use'.
```

In the file this looks like:

```json
"Generate Squares": {
    "Min Tracks to Calculate": 5,
    "Min Track Duration-not-in-use": 0,
    ...
}
```

## What is not changed

- **Nothing is deleted.** The value of a marked setting is kept, and so is its place in the
  file. A marked section keeps all its contents.
- **Each setting is marked only once.** A name that already ends in `-not-in-use` is left
  alone, so the warning does not come back at every run.
- **Results do not change.** A marked setting was already without effect before it was
  marked.
- **The experiment selection is left alone.** The `Experiments` section (your saved
  experiment selection) and the `Single TrackMate Mode` section are never marked.
- **The sweep file is not affected.** `Paint Sweep Configuration.json` is a separate file
  and is not checked.

## Typing errors are now caught

If a setting name contains a typing error, for example `"Edge Track Exclusionn"`, it is
marked as not in use, and the correctly spelled setting is added with its default value. The
warning tells you this happened. Before, such a setting was silently ignored and the default
was used without any sign.

So when you see a warning for a setting you changed yourself, check its spelling. Put your
value in the correctly spelled setting, which is now in the file with its default value, and
remove the marked line.

## What you can do with marked settings

Nothing is required. Marked settings and sections have no effect. If you prefer a tidy file,
you can delete them yourself with a text editor; make sure the file stays valid (no comma
after the last setting in a section). If the file is not valid, the application tells you the
line and does not start until it is corrected.
