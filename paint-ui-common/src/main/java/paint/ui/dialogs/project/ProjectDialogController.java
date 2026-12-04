/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.ui.dialogs.project;

import paint.shared.config.paintconfig.PaintConfig;
import paint.shared.utils.PaintLogger;
import paint.shared.utils.PaintPrefs;
import paint.ui.dialogs.ConfigFileCheck;
import paint.ui.dialogs.RecordingSettingsCheck;

import javax.swing.*;

import java.io.File;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static paint.ui.dialogs.ProjectDialog.DialogMode;

/**
 * Controller for ProjectDialog. It reacts to UI events coming from the panels,
 * controls enabling/disabling of buttons, performs validations, and manages the
 * interaction with the background worker (through QuadRunnable and Supplier/Consumer callbacks).
 */
public class ProjectDialogController {

    private final DialogMode          mode;
    private final JDialog             dialog;
    private final PaintConfig         paintConfig;
    private       boolean             workerStarted = false;

    // Project root getter/setter supplied by the dialog
    private final Supplier<Path>      getProjectPath;
    private final Consumer<Path>      setProjectPath;

    // UI panels
    private final ProjectPathsPanel   paths;
    private final SquaresParamsPanel  params; // null in VIEWER mode
    private final ExperimentsPanel    experiments;
    private final BottomBarPanel      bottom;

    // Worker logic references provided by ProjectDialog
    private final QuadRunnable        startWorker;
    private final Supplier<Thread>    getWorker;
    private final Runnable            setCancelled;
    private final Runnable            clearCancelled;

    // A callback provided by ProjectDialog to re-enable ALL UI elements
    private final Runnable            enableAllUiFromDialog;

    // ----------------------------------------------------------------------------------------------------
    //  Constructor
    // ----------------------------------------------------------------------------------------------------

    public ProjectDialogController(
            DialogMode         mode,
            JDialog            dialog,
            PaintConfig        paintConfig,
            Supplier<Path>     getProjectPath,
            Consumer<Path>     setProjectPath,
            ProjectPathsPanel  paths,
            SquaresParamsPanel params,
            ExperimentsPanel   experiments,
            BottomBarPanel     bottom,
            QuadRunnable       startWorker,
            Supplier<Thread>   getWorker,
            Runnable           setCancelled,
            Runnable           clearCancelled,
            Runnable           enableAllUiFromDialog
    ) {
        this.mode           = mode;
        this.dialog         = dialog;
        this.paintConfig    = paintConfig;
        this.getProjectPath = getProjectPath;
        this.setProjectPath = setProjectPath;
        this.paths          = paths;
        this.params         = params;
        this.experiments    = experiments;
        this.bottom         = bottom;
        this.startWorker    = startWorker;
        this.getWorker      = getWorker;
        this.setCancelled   = setCancelled;
        this.clearCancelled = clearCancelled;

        this.enableAllUiFromDialog = enableAllUiFromDialog;
    }

    // ----------------------------------------------------------------------------------------------------
    //  Initialization
    // ----------------------------------------------------------------------------------------------------

    public void init() {

        // Browsing
        paths.onBrowseProject(this::handleBrowseProject);
        paths.onBrowseImages(this::handleBrowseImages);

        // Text changes → OK may update
        paths.onRootsChanged(this::updateOk);
        experiments.onSelectionChanged(this::updateOk);

        // Parameter changes (TrackMate only)
        if (params != null) {
            params.onParamsChanged(this::updateOk);
        }

        // Sweep toggle
        bottom.onVerboseToggle(this::onVerboseToggle);
        bottom.onSweepToggle(this::onSweepToggle);

        // OK/Cancel
        bottom.onOk(this::handleOk);
        bottom.onCancel(this::handleCancel);

        // Initial state
        updateOk();
    }

    // ----------------------------------------------------------------------------------------------------
    //  OK
    // ----------------------------------------------------------------------------------------------------

    private void handleOk() {

        // A Generate Squares parameter that is not a number stops here, with a message; it used to
        // be replaced by its default without a word.
        if (params != null && !params.invalidFields().isEmpty()) {
            JOptionPane.showMessageDialog(
                    dialog,
                    String.join("\n", params.invalidFields()) + "\n\nCorrect the value and press OK again.",
                    "Invalid value",
                    JOptionPane.WARNING_MESSAGE
            );
            return;
        }

        if (mode == DialogMode.TRACKMATE_BATCH) {
            final String img = paths.imagesRootText().trim();
            if (!new File(img).isDirectory()) {
                JOptionPane.showMessageDialog(
                        dialog,
                        "The Images Root directory does not exist. Please select a valid directory.",
                        "Invalid Images Root",
                        JOptionPane.WARNING_MESSAGE
                );
                return;
            }
        }

        // A run starts here. Read Paint Configuration.json again, for the project now shown:
        // it may have been edited by hand since it was loaded, or the project may have
        // changed. What the dialog itself holds is written on top of it below and in
        // ProjectDialog.buildProject, so for those values the dialog wins.
        // A file that cannot be read stops the run: loading it would move it aside and
        // continue on default values.
        if (!ConfigFileCheck.isReadable(dialog, getProjectPath.get(), "the run is not started")) {
            return;
        }
        PaintConfig.reinitialise(getProjectPath.get());
        PaintConfig.applyLogLevel();
        // The Recording settings: a value that is not valid stops the run; a missing section
        // (older or new project) is only added if the user agrees.
        if (!RecordingSettingsCheck.confirm(dialog, getProjectPath.get())) {
            return;
        }

        PaintLogger.debugf("ProjectDialogController.handleOK - project path: %s", paths.projectRootText());
        PaintLogger.debugf("ProjectDialogController.handleOK - images  path: %s", paths.imagesRootText());
        PaintLogger.debugf("ProjectDialogController.handleOK - experiments : %s", experiments.selectedExperimentNames());

        PaintPrefs.putString("Path", "Project Root", paths.projectRootText());
        PaintPrefs.putString("Path", "Images Root", paths.imagesRootText());

        // Persist experiment selection if requested (clear section, then write only selected)
        if (bottom.isSaveExperimentsSelected()) {
            PaintConfig.removeSection("Experiments"); // clears entire section + autosaves
            for (String name : experiments.selectedExperimentNames()) {
                PaintConfig.setBoolean("Experiments", name, true);
            }
        }

        clearCancelled.run();
        workerStarted = true;

        Runnable uiDisable = () -> {
            setInputsEnabled(false);
            bottom.showRunning();
        };

        Runnable uiEnable = () -> {
            setInputsEnabled(true);
            // OK is available again after a run, also when nothing was changed in the dialog:
            // Paint Configuration.json is read again at each run and may have been edited.
            bottom.resetOk(validToRun());
        };

        Runnable onSuccess = () -> {
            if (mode == DialogMode.TRACKMATE_SINGLE) {
                // In SINGLE mode, OK just opens the modeless TrackMateSingleDialog.
                // TrackMate runs later from that dialog, so don't claim success here.
                bottom.resetOk(validToRun());
                return;
            }
            if (mode == DialogMode.VIEWER) {
                bottom.resetOk(false);
                return;
            }

            PaintLogger.blankline();
            PaintLogger.infof("Operation completed successfully.");
            bottom.showCompleted(validToRun());
        };

        Runnable onFailure = () -> {
            JOptionPane.showMessageDialog(
                    dialog,
                    "Operation finished with errors. Check the log.",
                    "Warning",
                    JOptionPane.WARNING_MESSAGE
            );
        };

        startWorker.run(uiDisable, uiEnable, onSuccess, onFailure);
    }

    // ----------------------------------------------------------------------------------------------------
    //  CANCEL
    // ----------------------------------------------------------------------------------------------------

    private void handleCancel() {

        setCancelled.run();
        Thread t = getWorker.get();

        bottom.showStopping();

        // -----------------------------------------------------------------------------------------------
        // CASE 1 — Worker still running → perform real cancellation
        // -----------------------------------------------------------------------------------------------
        if (t != null && t.isAlive()) {
            PaintLogger.infof("Cancellation requested — waiting for worker to finish...");
            new Thread(() -> handleWorkerShutdown(t), "ForceShutdownWatcher").start();
            return;
        }

        // -----------------------------------------------------------------------------------------------
        // CASE 2 — Cancel BEFORE worker started (invalid dialog state)
        // Re-enable full UI so user can fix input
        // -----------------------------------------------------------------------------------------------
        if (!workerStarted) {
            PaintLogger.infof("Cancellation before start — closing dialog.");
            clearCancelled.run();
            SwingUtilities.invokeLater(dialog::dispose);
            return;
        }

        // -----------------------------------------------------------------------------------------------
        // CASE 3 — Worker started and is DONE → treat select Cancel as dialog close
        // -----------------------------------------------------------------------------------------------
        PaintLogger.infof("Cancel after completion — closing dialog.");
        paint.ui.console.PaintConsoleWindow.closeIfVisible();
        SwingUtilities.invokeLater(dialog::dispose);
        clearCancelled.run();
    }

    // ----------------------------------------------------------------------------------------------------
    //  Worker Shutdown
    // ----------------------------------------------------------------------------------------------------

    private void handleWorkerShutdown(Thread thread) {
        try {
            thread.join();
        } catch (InterruptedException ignored) {}
        SwingUtilities.invokeLater(() -> finishWorkerShutdown(thread));
    }

    private void finishWorkerShutdown(Thread thread) {

        if (thread.isAlive()) {
            PaintLogger.errorf("Worker thread did not stop — forcing JVM halt.");
            Runtime.getRuntime().halt(0);
            return;
        }

        PaintLogger.infof("Worker thread terminated cleanly.");

        workerStarted = false;
        bottom.resetOk(true);
        clearCancelled.run();

        enableFullUI();
    }

    // ----------------------------------------------------------------------------------------------------
    //  Sweep Toggle
    // ----------------------------------------------------------------------------------------------------

    private void onSweepToggle(boolean selected) {

        if (selected) {
            final Path root = getProjectPath.get();
            final Path sweepFile = root.resolve("Paint Sweep Configuration.json");

            if (!java.nio.file.Files.exists(sweepFile)) {

                int res = JOptionPane.showConfirmDialog(
                        dialog,
                        "The file \"Paint Sweep Configuration.json\" does not exist in the project root.\n\n" +
                                "Do you want to create it now with default sweep settings?",
                        "Sweep Configuration Missing",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE
                );

                if (res == JOptionPane.YES_OPTION) {
                    try {
                        paintConfig.setSweepDefaults(root);

                        JOptionPane.showMessageDialog(
                                dialog,
                                "Sweep configuration file has been created:\n" +
                                        sweepFile.toAbsolutePath() +
                                        "\nYou should edit that file to enable the desired sweep options.",
                                "Sweep File Created",
                                JOptionPane.INFORMATION_MESSAGE
                        );
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(
                                dialog,
                                "Failed to create sweep configuration:\n" + ex.getMessage(),
                                "Error",
                                JOptionPane.ERROR_MESSAGE
                        );
                    }
                } else {
                    bottom.setSweepSelected(false);
                }
            }
        }

        updateOk();
    }

    private void onVerboseToggle(boolean selected) {
    }

    // ----------------------------------------------------------------------------------------------------
    //  Browse handlers
    // ----------------------------------------------------------------------------------------------------

    private void handleBrowseProject(File dir) {
        updateProjectRoot(dir.toPath());
    }

    private void handleBrowseImages(File ignored) {
        updateOk();
    }

    private void updateProjectRoot(Path newRoot) {
        setProjectPath.accept(newRoot);
        bottom.updateOkEnabled(validToRun());
    }

    // ----------------------------------------------------------------------------------------------------
    //  Utility
    // ----------------------------------------------------------------------------------------------------

    private void updateOk() {
        bottom.updateOkEnabled(validToRun());
    }

    private boolean validToRun() {
        if (mode == DialogMode.VIEWER) {
            return paths.isProjectRootValid();
        }
        return paths.isProjectRootValid() && experiments.anySelected();
    }

    /**
     * Enables/disables all interactive UI elements EXCEPT the Cancel button.
     */
    private void setInputsEnabled(boolean enabled) {

        // Disable Project + Images root fields
        paths.setEnabled(enabled, mode);

        // Disable TrackMate / Squares parameters
        if (params != null) {
            params.setEnabled(enabled);
        }

        experiments.setEnabled(enabled);

        bottom.setEnabled(enabled);

        if (!enabled) {
            bottom.keepCancelEnabled();
        }
    }

    /**
     * Restores full dialog UI after cancellation-before-start.
     */
    private void enableFullUI() {
        enableAllUiFromDialog.run();          // Re-enable all fields/buttons
        bottom.resetOk(validToRun());         // Restore OK button state
    }

    /**
     * Functional interface used to launch worker logic with four callbacks.
     */
    @FunctionalInterface
    public interface QuadRunnable {
        @SuppressWarnings("unused")
        void run(Runnable a, Runnable b, Runnable c, Runnable d);
    }
}