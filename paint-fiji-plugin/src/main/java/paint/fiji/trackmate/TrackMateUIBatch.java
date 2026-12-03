/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.fiji.trackmate;


import org.scijava.command.Command;
import org.scijava.plugin.Plugin;
import paint.generatesquares.app.GenerateSquaresHeadless;
import paint.shared.config.paintconfig.PaintConfig;
import paint.ui.dialogs.ConfigFileCheck;
import paint.ui.dialogs.RecordingSettingsCheck;
import paint.ui.dialogs.ProjectDialog;
import paint.shared.utils.JarInfoLogger;
import paint.ui.console.PaintConsoleWindow;
import paint.shared.utils.PaintLogger;
import paint.shared.utils.PaintRuntime;
import paint.shared.objects.Project;

import javax.swing.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static paint.shared.constants.PaintFileNames.PAINT_SWEEP_CONFIGURATION_JSON;
import static paint.ui.dialogs.ProjectPathResolver.getValidProjectPath;

/**
 * Main user interface class for running TrackMate interactively within the
 * PAINT environment. Handles initialization, configuration, dialog management,
 * and execution of TrackMate processes.
 */
@SuppressWarnings("unused")
@Plugin(type = Command.class, menuPath = "Plugins>" + TrackMateSession.MENU + ">" + TrackMateSession.RUN_BATCH)
public class TrackMateUIBatch extends RunTrackMateOnProjectSweep implements Command {

    /**
     * Executes the TrackMate workflow through an interactive GUI dialog.
     * <p>
     * The method:
     * <ul>
     *   <li>Ensures single-instance execution.</li>
     *   <li>Initializes logging and configuration state.</li>
     *   <li>Displays a project dialog for experiment selection.</li>
     *   <li>Runs the appropriate TrackMate pipeline (sweep or standard).</li>
     *   <li>Optionally triggers GENERATE_SQUARES after completion.</li>
     * </ul>
     */
    @Override
    public void run() {

        // ---------------------------------------------------------------------
        // Step 1 – Setup exception handler and concurrency lock
        // ---------------------------------------------------------------------
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) ->
                                                          PaintLogger.debugf("AWT complained: %s", throwable.getMessage())
        );

        // Only one Paint TrackMate at a time, batch or single: see TrackMateSession.
        if (TrackMateSession.refuseIfOpen(TrackMateSession.RUN_BATCH)) {
            return;
        }

        // ---------------------------------------------------------------------
        // Step 2 – Retrieve project root
        // ---------------------------------------------------------------------
        Path projectPath = getValidProjectPath();
        if (projectPath == null) {
            return;
        }
        if (!ConfigFileCheck.isReadable(null, projectPath, "TrackMate is not started")) {
            return;
        }

        // ---------------------------------------------------------------------
        // Step 3 – Initialize logging, configuration, and runtime settings
        // ---------------------------------------------------------------------
        PaintConsoleWindow.createConsoleFor("TrackMate");
        // The logger first, so that what loading the configuration reports reaches the log file.
        PaintLogger.initialise(projectPath, "TrackMateOnProject.log");
        // Read again: Fiji keeps the configuration of an earlier start, possibly of another project.
        PaintConfig.reinitialise(projectPath);
        PaintConfig.applyLogLevel();
        // The Recording settings, as soon as TrackMate starts (and again when a run starts).
        if (!RecordingSettingsCheck.confirm(null, projectPath)) {
            PaintConsoleWindow.close();
            return;
        }
        PaintLogger.debugf("TrackMateUIBatch.run - TrackMate plugin started (Interactive).");

        PaintRuntime.initialiseFromPrefs();

        // Log version and timestamp
        JarInfoLogger.JarInfo info = JarInfoLogger.getJarInfo(TrackMateUIBatch.class);
        if (info != null) {
            PaintLogger.infof("Compilation date: %s", info.implementationDate);
            PaintLogger.infof("Version: %s", info.implementationVersion);
        }

        LocalDateTime  now           = LocalDateTime.now();
        String         formattedTime = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        PaintLogger.infof("Current time: %s", formattedTime);
        PaintLogger.infof("New batch version 5 November");
        PaintLogger.blankline();

        // ---------------------------------------------------------------------
        // Step 4 – Show experiment dialog
        // ---------------------------------------------------------------------
        ProjectDialog projDialog = new ProjectDialog(null, projectPath, ProjectDialog.DialogMode.TRACKMATE_BATCH);
        TrackMateSession.register(projDialog.getDialog(), TrackMateSession.RUN_BATCH);
        PaintConsoleWindow.closeOnDialogDispose(projDialog.getDialog());

        // ---------------------------------------------------------------------
        // Step 5 – Handle OK action callback
        // What the dialog shows when the run starts decides it: sweep or not, and whether
        // Generate Squares follows. Neither is looked up again afterwards.
        projDialog.setCalculationCallback(project -> runTrackMatePipeline(
                project,
                projDialog.isSweepSelected(),
                projDialog.isRunGenerateSquaresAfterSelected(),
                projDialog));
        projDialog.showDialog();
    }

    // -------------------------------------------------------------------------
    // Utility Methods
    // -------------------------------------------------------------------------

    /**
     * Displays a warning dialog with the specified message.
     *
     * @param message warning message text to display
     */
    @SuppressWarnings("SameParameterValue")
    private void showWarning(String message) {
        JOptionPane optionPane = new JOptionPane(message, JOptionPane.WARNING_MESSAGE);
        JDialog     warnDialog = optionPane.createDialog(null, "Warning");
        warnDialog.setAlwaysOnTop(true);
        warnDialog.setVisible(true);
    }

    @SuppressWarnings("unused")
    private boolean runTrackMatePipeline(Project       project,
                                         boolean       sweepSelected,
                                         boolean       runGenerateSquaresAfter,
                                         ProjectDialog projDialog) {
        PaintLogger.debugf("TrackMateUIBatch.runTrackMatePipeline - experiments (1): %s", project.getExperimentNames());
        if (!TrackMateSession.beginRun()) {
            showWarning("TrackMate processing is already running.\nPlease wait until it finishes.");
            return false;
        }

        try {
            Path    imagesPath         = project.getImagesRootPath();
            Path    currentProjectRoot = project.getProjectRootPath();
            boolean success;

            if (sweepSelected) {
                Path sweepFile = currentProjectRoot.resolve(PAINT_SWEEP_CONFIGURATION_JSON);
                if (Files.exists(sweepFile)) {
                    success = RunTrackMateOnProjectSweep.runWithSweep(
                            currentProjectRoot,
                            imagesPath,
                            project.getExperimentNames()
                    );
                } else {
                    PaintLogger.infof("No Sweep configuration found at %s", sweepFile);
                    return false;
                }
            } else {
                PaintLogger.debugf("TrackMateUIBatch.runTrackMatePipeline - experiments (2): %s", project.getExperimentNames());
                success = RunTrackMateOnProject.runProject(
                        currentProjectRoot,
                        imagesPath,
                        project.getExperimentNames(),
                        projDialog,
                        null
                );

                if (success && runGenerateSquaresAfter) {
                    PaintLogger.infof("TrackMate finished successfully. Starting Generate Squares...");
                    GenerateSquaresHeadless.run(currentProjectRoot, project.getExperimentNames());
                    PaintLogger.infof("Generate Squares completed successfully.");
                }
                PaintLogger.debugf("TrackMateUIBatch.runTrackMatePipeline - Success: %b", success);
            }

            return success;

        } catch (Exception e) {
            PaintLogger.errorf("Error during TrackMate execution: %s", e.getMessage());
            return false;
        } finally {
            TrackMateSession.endRun();
        }
    }
}