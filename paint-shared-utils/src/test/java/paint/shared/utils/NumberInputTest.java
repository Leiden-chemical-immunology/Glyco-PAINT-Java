package paint.shared.utils;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Pins how a number typed by the user is read: with a decimal point or a decimal comma alike,
 * whatever the regional settings of the computer, and nothing at all for text that is not
 * unambiguously one number.
 */
@DisplayName("NumberInput — a number typed by the user")
class NumberInputTest {

    @Test
    @DisplayName("a decimal point and a decimal comma both work")
    void pointAndComma() {
        assertEquals(0.5,  NumberInput.parse("0.5"));
        assertEquals(0.5,  NumberInput.parse("0,5"));
        assertEquals(2.0,  NumberInput.parse(" 2 "));
        assertEquals(10.0, NumberInput.parse("10"));
        assertEquals(-1.25, NumberInput.parse("-1,25"));
    }

    @Test
    @DisplayName("text that is not one number gives nothing")
    void notANumber() {
        assertNull(NumberInput.parse(""));
        assertNull(NumberInput.parse("   "));
        assertNull(NumberInput.parse(null));
        assertNull(NumberInput.parse("abc"));
        assertNull(NumberInput.parse("0,5,1"));
        assertNull(NumberInput.parse("1,000.5"), "a thousands separator is ambiguous: refused");
        assertNull(NumberInput.parse("0.1.2"));
    }
}
