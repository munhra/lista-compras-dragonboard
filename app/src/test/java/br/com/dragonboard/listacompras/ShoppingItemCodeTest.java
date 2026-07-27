package br.com.dragonboard.listacompras;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ShoppingItemCodeTest {
    @Test public void createsStableInternalCodes() {
        assertEquals("SHOP:001", ShoppingItemCode.forPosition(1));
        assertEquals("SHOP:050", ShoppingItemCode.forPosition(50));
    }

    @Test public void validatesOnlyReservedPrintedRange() {
        assertTrue(ShoppingItemCode.isValid("SHOP:001"));
        assertTrue(ShoppingItemCode.isValid("SHOP:050"));
        assertFalse(ShoppingItemCode.isValid("SHOP:000"));
        assertFalse(ShoppingItemCode.isValid("SHOP:051"));
        assertFalse(ShoppingItemCode.isValid("7898215151692"));
        assertFalse(ShoppingItemCode.isValid("shop:001"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsPositionsAbovePrintedLimit() {
        ShoppingItemCode.forPosition(51);
    }
}
