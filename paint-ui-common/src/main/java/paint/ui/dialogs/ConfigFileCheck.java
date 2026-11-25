/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.ui.dialogs;

import paint.shared.config.paintconfig.PaintConfig;
import paint.shared.utils.PaintLogger;
import paint.shared.validate.JsonValidator;

import javax.swing.JOptionPane;
import java.awt.Component;
import java.nio.file.Path;

import static paint.shared.constants.PaintFileNames.PAINT_CONFIGURATION_JSON;

/**
 * Refuses to go on when a project's {@code Paint Configuration.json} cannot be read.
 * <p>
 * Loading an unreadable file moves it aside and continues on default values. Neither an
 * application start nor a run may do that unnoticed, so both check here first. The user is
 * told in plain words where the mistake is and can correct the file and try again; the file
 * is left as it is. The parser's own text goes to the log only.
 */
public final class ConfigFileCheck {

    private static final String TRY_AGAIN = "Try Again";
    private static final String CANCEL    = "Cancel";

    private ConfigFileCheck() {}

    /**
     * Checks the project's configuration file. While it cannot be read, the user is shown
     * what is wrong and can choose Try Again, after correcting the file, or Cancel.
     *
     * @param parent      the component to show the message over; may be {@code null}
     * @param projectPath the project root
     * @param refusal     what is not done while the file is wrong, e.g.
     *                    {@code "the run is not started"}
     * @return {@code true} if the file can be read (or does not exist yet), {@code false} if
     *         the user cancelled and the caller must stop
     */
    public static boolean isReadable(Component parent, Path projectPath, String refusal) {
        final Path configPath = projectPath.resolve(PAINT_CONFIGURATION_JSON);

        JsonValidator.Result problem = PaintConfig.findProblem(projectPath);
        while (problem != null) {
            PaintLogger.errorf("%s cannot be read, %s:%n%s", configPath, refusal, problem.error);

            final int choice = JOptionPane.showOptionDialog(
                    parent,
                    message(configPath, problem, refusal),
                    "Paint Configuration needs correcting",
                    JOptionPane.DEFAULT_OPTION,
                    JOptionPane.WARNING_MESSAGE,
                    null,
                    new Object[]{TRY_AGAIN, CANCEL},
                    TRY_AGAIN
            );
            if (choice != 0) {
                return false;
            }
            problem = PaintConfig.findProblem(projectPath);
        }
        return true;
    }

    private static String message(Path configPath, JsonValidator.Result problem, String refusal) {
        final StringBuilder text = new StringBuilder();
        if (problem.line > 0 && problem.lineText != null) {
            text.append("The configuration file of this project contains a typing error:\n\n")
                .append("    ").append(configPath).append("\n\n")
                .append("    Line ").append(problem.line).append(":   ").append(problem.lineText.trim()).append("\n\n")
                .append("The mistake is on this line or just before it. Often a comma or a\n")
                .append("quotation mark is missing at the end of the line above.\n\n");
        } else {
            text.append("The configuration file of this project cannot be read:\n\n")
                .append("    ").append(configPath).append("\n\n")
                .append("    ").append(problem.error).append("\n\n");
        }
        text.append("Until it is corrected, ").append(refusal).append(".\n")
            .append("Correct the file and choose ").append(TRY_AGAIN).append('.');
        return text.toString();
    }
}
