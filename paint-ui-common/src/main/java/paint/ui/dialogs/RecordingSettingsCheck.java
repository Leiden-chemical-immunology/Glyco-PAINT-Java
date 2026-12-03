/*
 * Copyright (c) 2026 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.ui.dialogs;

import paint.shared.config.RecordingConfig;
import paint.shared.config.paintconfig.PaintConfig;
import paint.shared.utils.PaintLogger;
import paint.shared.validate.JsonValidator;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;

/**
 * Checks the project's {@code Recording} settings at the start of a run, before anything is
 * computed with them.
 * <ol>
 *   <li>A value that is not valid refuses the run. The user is told which values are wrong and
 *       can correct the file and choose <b>Try Again</b>, or <b>Cancel</b>; the file is left as
 *       it is.</li>
 *   <li>A missing or incomplete section (an older project, or a new one) is not filled in
 *       silently: the section states what a recording is expected to be. The user is told what
 *       is assumed and chooses: <b>Yes</b> writes the missing settings and the run continues,
 *       <b>No</b> stops the run and writes nothing. Asked once per project: after Yes the
 *       section is complete.</li>
 * </ol>
 * Called when an application starts and again when a run starts, each time after the file has
 * been read. Where no one is asked (headless, tests), {@link RecordingConfig} refuses invalid
 * values itself and uses the defaults for missing ones, with a warning.
 */
public final class RecordingSettingsCheck {

    /** Logged, and shown in single mode, when the user declines to add the settings. */
    public static final String DECLINED =
            "Fill in the Recording section in " + PAINT_CONFIGURATION_JSON + " and start again.";

    /** Shown in single mode when the user cancels while a value is not valid. */
    public static final String NOT_VALID =
            "Correct the Recording section in " + PAINT_CONFIGURATION_JSON + " and start again.";

    private static final String TRY_AGAIN = "Try Again";
    private static final String CANCEL    = "Cancel";

    private RecordingSettingsCheck() {}

    /**
     * Checks the {@code Recording} settings, with dialogs. May be called from any thread.
     *
     * @param parent      the component to show the dialogs over; may be {@code null}
     * @param projectPath the project root, to read the file again after Try Again
     * @return {@code true} if the run can go on; {@code false} if the user cancelled or declined
     *         and the caller must stop
     */
    public static boolean confirm(Component parent, Path projectPath) {
        return confirm(projectPath,
                       question -> onEventThread(() -> JOptionPane.showConfirmDialog(
                               parent, asHtml(question), "Recording settings missing",
                               JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION),
                       problems -> onEventThread(() -> JOptionPane.showOptionDialog(
                               parent, asHtml(problems), "Recording settings need correcting",
                               JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null,
                               new Object[]{TRY_AGAIN, CANCEL}, TRY_AGAIN) == 0));
    }

    /**
     * As {@link #confirm(Component, Path)}, with the dialogs replaced.
     *
     * @param askToAdd   shows the question and returns whether the user agreed (Yes)
     * @param askToRetry shows the values that are not valid and returns whether the user chose
     *                   Try Again (after correcting the file)
     */
    static boolean confirm(Path projectPath, Predicate<String> askToAdd, Predicate<String> askToRetry) {
        List<String> problems = RecordingConfig.findProblems();
        while (!problems.isEmpty()) {
            final String message = RecordingConfig.problemsMessage(problems);
            PaintLogger.errorf("%s%nUntil it is corrected, nothing is started.", message);
            if (!askToRetry.test(message + "\n\nUntil it is corrected, nothing is started.\n"
                                         + "Correct the file and choose " + TRY_AGAIN + ".")) {
                return false;
            }
            // Read the corrected file. A file that cannot be read at all is not loaded: loading
            // it would move it aside and continue on default values.
            final JsonValidator.Result unreadable = PaintConfig.findProblem(projectPath);
            if (unreadable != null) {
                problems = Collections.singletonList(unreadable.line > 0
                        ? "The file has a typing error at or just before line " + unreadable.line + "."
                        : "The file cannot be read: " + unreadable.error);
                continue;
            }
            PaintConfig.reinitialise(projectPath);
            PaintConfig.applyLogLevel();
            problems = RecordingConfig.findProblems();
        }

        final Map<String, String> missing = RecordingConfig.missingSettings();
        if (missing.isEmpty()) {
            return true;
        }
        final String question = RecordingConfig.missingSettingsMessage(missing)
                + "\n\nIs this correct? Yes adds these values to " + PAINT_CONFIGURATION_JSON + ".";
        if (!askToAdd.test(question)) {
            PaintLogger.errorf("Nothing is started. %s", DECLINED);
            return false;
        }
        RecordingConfig.addMissingSettings();
        PaintLogger.infof("The Recording settings %s were added to %s.", missing.keySet(), PAINT_CONFIGURATION_JSON);
        return true;
    }

    /**
     * Lays out a message for a dialog. The message is written for the log, where the lines of
     * the settings list (a name, two or more spaces, a value) line up in the console's
     * fixed-width font; a dialog has no fixed-width font, so they become a table: name in one
     * column, value in the other.
     */
    static String asHtml(String text) {
        final StringBuilder html  = new StringBuilder("<html>");
        boolean             table = false;
        for (String line : text.split("\\R", -1)) {
            final boolean row = line.matches(".*\\S\\s{2,}\\S.*");
            if (row && !table) {
                html.append("<table cellpadding='1' style='margin-left:16px'>");
            } else if (!row && table) {
                html.append("</table>");
            }
            table = row;
            if (row) {
                final String[] cells = line.trim().split("\\s{2,}", 2);
                html.append("<tr><td>").append(escape(cells[0])).append("</td>");
                if (cells.length > 1) {
                    html.append("<td style='padding-left:12px'>").append(escape(cells[1])).append("</td>");
                }
                html.append("</tr>");
            } else {
                html.append(escape(line)).append("<br>");
            }
        }
        if (table) {
            html.append("</table>");
        }
        return html.append("</html>").toString();
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** Runs a dialog on the event thread and waits for the answer; {@code false} if that fails. */
    private static boolean onEventThread(BooleanSupplier dialog) {
        if (SwingUtilities.isEventDispatchThread()) {
            return dialog.getAsBoolean();
        }
        final AtomicBoolean answer = new AtomicBoolean(false);
        try {
            SwingUtilities.invokeAndWait(() -> answer.set(dialog.getAsBoolean()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (InvocationTargetException e) {
            PaintLogger.errorf("Could not show the Recording settings dialog: %s", e.getCause());
            return false;
        }
        return answer.get();
    }
}
