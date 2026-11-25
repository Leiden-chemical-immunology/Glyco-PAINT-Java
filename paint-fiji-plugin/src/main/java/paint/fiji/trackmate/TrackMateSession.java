/*
 * Copyright (c) 2025 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.fiji.trackmate;

import ij.Menus;
import paint.shared.utils.PaintLogger;

import javax.swing.JDialog;
import javax.swing.JOptionPane;
import java.awt.EventQueue;
import java.awt.Menu;
import java.awt.MenuBar;
import java.awt.MenuItem;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * Ensures there is only one Paint TrackMate at a time in a Fiji session, whether it was
 * started as Run Batch or as Run Single.
 * <p>
 * Both share one configuration and one logger. A second start would open a new log file and
 * load the configuration again underneath the first, and two runs would write through each
 * other. So while a project dialog is open:
 * <ul>
 *   <li>the Glyco-PAINT menu items are disabled, and enabled again when the dialog closes;</li>
 *   <li>a start that still gets through (Fiji's search bar, a macro, or menus that Fiji has
 *       rebuilt) opens nothing and is told so;</li>
 *   <li>a run can only begin when no other run is going.</li>
 * </ul>
 */
final class TrackMateSession {

    /** The Glyco-PAINT submenu of Fiji's Plugins menu, and its two items. */
    static final String MENU       = "Glyco-PAINT";
    static final String RUN_BATCH  = "Run Batch";
    static final String RUN_SINGLE = "Run Single";

    private static JDialog openDialog;
    private static String  openName;
    private static boolean running;

    private TrackMateSession() {}

    /**
     * To be called first by Run Batch and Run Single. If a project dialog is already open,
     * the user is told that the requested one cannot be started, and the open dialog is
     * brought to the front.
     *
     * @param requested the menu item that was chosen, {@link #RUN_BATCH} or {@link #RUN_SINGLE}
     * @return {@code true} if a dialog was already open, so the caller must not start another
     */
    static boolean refuseIfOpen(String requested) {
        final JDialog dialog;
        final String  name;
        synchronized (TrackMateSession.class) {
            if (openDialog == null || !openDialog.isDisplayable()) {
                return false;
            }
            dialog = openDialog;
            name   = openName;
        }
        // Outside the lock: the message waits for the user.
        dialog.setVisible(true);
        dialog.toFront();
        final String message = requested.equals(name)
                ? name + " is already open."
                : name + " is already open.\nClose it before starting " + requested + ".";
        JOptionPane.showMessageDialog(dialog, message, MENU, JOptionPane.INFORMATION_MESSAGE);
        return true;
    }

    /**
     * Registers the project dialog that was just created as the one that is open, and
     * disables the menu items until it is closed.
     *
     * @param dialog the project dialog
     * @param name   what was started, {@link #RUN_BATCH} or {@link #RUN_SINGLE}
     */
    static synchronized void register(JDialog dialog, String name) {
        openDialog = dialog;
        openName   = name;
        setMenuItemsEnabled(false);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                closed(dialog);
            }
        });
    }

    private static synchronized void closed(JDialog dialog) {
        if (openDialog == dialog) {
            openDialog = null;
            openName   = null;
            setMenuItemsEnabled(true);
        }
    }

    /**
     * Enables or disables the items of the Glyco-PAINT menu in Fiji's menu bar. Failing to
     * find the menu is not an error: {@link #refuseIfOpen} still guards every start.
     */
    private static void setMenuItemsEnabled(boolean enabled) {
        EventQueue.invokeLater(() -> {
            try {
                final MenuBar menuBar = Menus.getMenuBar();
                if (menuBar == null) {
                    return;
                }
                for (int i = 0; i < menuBar.getMenuCount(); i++) {
                    setMenuItemsEnabled(menuBar.getMenu(i), enabled);
                }
            } catch (RuntimeException e) {
                PaintLogger.debugf("Could not %s the %s menu items: %s",
                                   enabled ? "enable" : "disable", MENU, e.getMessage());
            }
        });
    }

    private static void setMenuItemsEnabled(Menu menu, boolean enabled) {
        if (menu == null) {
            return;
        }
        final boolean isPaintMenu = MENU.equals(menu.getLabel());
        for (int i = 0; i < menu.getItemCount(); i++) {
            final MenuItem item = menu.getItem(i);
            if (item instanceof Menu) {
                setMenuItemsEnabled((Menu) item, enabled);
            } else if (isPaintMenu) {
                item.setEnabled(enabled);
            }
        }
    }

    /**
     * Marks a run as begun, unless one is already going.
     *
     * @return {@code true} if the run may begin; {@code false} if another run is going
     */
    static synchronized boolean beginRun() {
        if (running) {
            return false;
        }
        running = true;
        return true;
    }

    /** Marks the run as ended. */
    static synchronized void endRun() {
        running = false;
    }

    /** Whether a run is going. */
    static synchronized boolean isRunning() {
        return running;
    }
}
