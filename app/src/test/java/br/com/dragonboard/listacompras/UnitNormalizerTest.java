package br.com.dragonboard.listacompras;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class UnitNormalizerTest {
    @Test public void normalizesKnownUnitAliases() {
        assertEquals("UN", UnitNormalizer.normalize("un"));
        assertEquals("UN", UnitNormalizer.normalize(" UN "));
        assertEquals("UN", UnitNormalizer.normalize("un0001"));
        assertEquals("KG", UnitNormalizer.normalize("kg"));
        assertEquals("KG", UnitNormalizer.normalize("KG0001"));
    }

    @Test public void keepsDifferentUnitsDistinct() {
        assertEquals("G", UnitNormalizer.normalize("g"));
        assertEquals("ML", UnitNormalizer.normalize("ml"));
        assertEquals("L", UnitNormalizer.normalize("l"));
        assertEquals("UN0002", UnitNormalizer.normalize("un0002"));
    }

    @Test public void usesDifferentFallbacksForDefaultsAndReports() {
        assertEquals("UN", UnitNormalizer.normalize(null));
        assertEquals("UN", UnitNormalizer.normalize("  "));
        assertEquals("sem unidade", UnitNormalizer.normalizeForReport(null));
        assertEquals("sem unidade", UnitNormalizer.normalizeForReport("  "));
    }
}
