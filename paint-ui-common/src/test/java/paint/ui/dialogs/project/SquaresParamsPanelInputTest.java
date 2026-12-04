package paint.ui.dialogs.project;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import paint.shared.config.paintconfig.PaintConfig;
import paint.ui.dialogs.ProjectDialog.DialogMode;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static paint.shared.constants.PaintStringConstants.GENERATE_SQUARES;
import static paint.shared.constants.PaintStringConstants.MAX_ALLOWABLE_VARIABILITY;
import static paint.shared.constants.PaintStringConstants.MIN_REQUIRED_DENSITY_RATIO;
import static paint.shared.constants.PaintStringConstants.MIN_REQUIRED_R_SQUARED;

/**
 * Pins how the Generate Squares parameters typed in the project dialog are read. A decimal comma
 * ({@code 0,5}) used to be silently ignored and replaced by the default (0.1), so the run used
 * another value than the one on screen. It is now read as 0.5, and a value that is not a number is
 * reported instead of being replaced.
 */
@DisplayName("SquaresParamsPanel — the numbers typed in the dialog")
class SquaresParamsPanelInputTest {

    private static SquaresParamsPanel panel(Path projectDir) {
        PaintConfig.reinitialise(projectDir);
        return new SquaresParamsPanel(DialogMode.GENERATE_SQUARES);
    }

    @Test
    @DisplayName("a decimal comma is read as a decimal point and saved")
    void decimalComma(@TempDir Path projectDir) {
        SquaresParamsPanel panel = panel(projectDir);
        panel.minRSqField().setText("0,5");
        panel.minDensityField().setText("2,5");
        panel.maxVariabilityField().setText("12");

        assertTrue(panel.invalidFields().isEmpty());
        panel.persistTo(DialogMode.GENERATE_SQUARES);

        assertEquals(0.5,  PaintConfig.getDouble(GENERATE_SQUARES, MIN_REQUIRED_R_SQUARED,     0.1),  0);
        assertEquals(2.5,  PaintConfig.getDouble(GENERATE_SQUARES, MIN_REQUIRED_DENSITY_RATIO, 2.0),  0);
        assertEquals(12.0, PaintConfig.getDouble(GENERATE_SQUARES, MAX_ALLOWABLE_VARIABILITY,  10.0), 0);
    }

    @Test
    @DisplayName("a value that is not a number is reported, naming the field and the value")
    void notANumberIsReported(@TempDir Path projectDir) {
        SquaresParamsPanel panel = panel(projectDir);
        panel.minRSqField().setText("abc");
        panel.maxVariabilityField().setText("");

        assertEquals(List.of("Min Required R² is 'abc': not a number.",
                             "Max Allowable Variability is '': not a number."),
                     panel.invalidFields());
    }
}
