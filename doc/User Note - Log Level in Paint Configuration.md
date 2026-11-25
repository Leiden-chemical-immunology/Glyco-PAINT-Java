# User Note: Log level is set in Paint Configuration

Date: 2026-11-25

## What changed

How much is written to the Paint Console and the log files (the log level) used to be stored
in the system-wide preferences file (`Glyco-PAINT.plist`). It could only be changed by
editing that file by hand, and a change was only used after restarting FiJi.

The log level is now set in the project's `Paint Configuration.json`, in a new section
*General*:

```json
"General": {
    "Log Level": "INFO"
}
```

## How to use it

- **Values:** `"DEBUG"`, `"INFO"`, `"WARN"` and `"ERROR"`. Upper and lower case are both
  accepted.
- **Default:** `"INFO"`, the normal setting. The *General* section is added to your file
  automatically the first time it is read.
- **DEBUG** adds `[DEBUG]` lines to the Paint Console and the log file. It is meant for
  tracing a problem; set it back to `"INFO"` afterwards.
- **When it takes effect:** at the start of the next run. No restart of FiJi is needed.
- **Invalid value:** an error in the Paint Console lists the valid values, and `"INFO"` is
  used.

## What you should know

- **The log level is now per project.** Each project has its own setting. When you open
  another project, its own log level applies.
- **The old setting is no longer used.** A log level that was set in the preferences file is
  ignored. If you had set it to `DEBUG` there, set it in `Paint Configuration.json` instead.
