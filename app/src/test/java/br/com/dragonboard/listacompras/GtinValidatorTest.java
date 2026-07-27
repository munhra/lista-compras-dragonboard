package br.com.dragonboard.listacompras;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class GtinValidatorTest {
    @Test public void acceptsSupportedGtinLengthsWithCorrectCheckDigit() {
        assertTrue(GtinValidator.isValid("96385074"));
        assertTrue(GtinValidator.isValid("036000291452"));
        assertTrue(GtinValidator.isValid("7898215151692"));
        assertTrue(GtinValidator.isValid("07898215151692"));
    }

    @Test public void rejectsWrongCheckDigitUnsupportedLengthAndNonDigits() {
        assertFalse(GtinValidator.isValid("96385075"));
        assertFalse(GtinValidator.isValid("78982151516"));
        assertFalse(GtinValidator.isValid("INT:ALFACE"));
        assertFalse(GtinValidator.isValid(null));
    }

    @Test public void normalizesOnlyOuterWhitespace() {
        assertEquals("7898215151692", GtinValidator.normalize(" 7898215151692 "));
        assertFalse(GtinValidator.isValid("789.821515169-2"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void normalizeRejectsInvalidGtin() {
        GtinValidator.normalize("7898215151693");
    }
}
