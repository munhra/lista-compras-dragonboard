package br.com.dragonboard.listacompras.server;

import br.com.dragonboard.listacompras.CategorySpending;
import br.com.dragonboard.listacompras.MerchantSpending;
import br.com.dragonboard.listacompras.MonthlySpending;
import br.com.dragonboard.listacompras.ReportPeriod;
import br.com.dragonboard.listacompras.SpendingReport;
import org.json.JSONObject;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public final class PublicReportJsonTest {
    @Test public void exposesOnlyMonthlyTotalsAndCategoryCosts() throws Exception {
        SpendingReport report = new SpendingReport(
                new ReportPeriod(1, 2, "2026-11-01", "2026-12-01", "America/Sao_Paulo"),
                900, 100, 2,
                Collections.singletonList(new MonthlySpending("2026-11", 900, 2)),
                Collections.singletonList(new MerchantSpending(123, "12345678000199", "PRIVATE MERCHANT", 900, 2)),
                Arrays.asList(new CategorySpending("2026-11", 14L, "Arroz", 700),
                        new CategorySpending("2026-11", null, null, 200)));
        JSONObject body = PublicReportJson.from(report, 500);
        assertEquals(4, body.length());
        assertEquals(900, body.getJSONArray("months").getJSONObject(0).getLong("totalCents"));
        assertEquals(2, body.getJSONArray("months").getJSONObject(0).getInt("purchaseCount"));
        assertEquals("Sem categoria", body.getJSONArray("categorySpending").getJSONObject(1).getString("categoryName"));
        assertEquals(3, body.getJSONArray("categorySpending").getJSONObject(0).length());
        assertFalse(body.toString().contains("PRIVATE MERCHANT"));
        assertFalse(body.toString().contains("12345678000199"));
        assertFalse(body.toString().contains("categoryId"));
        assertFalse(body.has("merchants"));
        assertEquals(500, body.getLong("generatedAt"));
    }

    @Test public void retainsEmptyMonthsWithoutInventingCosts() throws Exception {
        SpendingReport report = new SpendingReport(
                new ReportPeriod(1, 2, "2026-11-01", "2026-12-01", "UTC"),
                0, 0, 0, Collections.singletonList(new MonthlySpending("2026-11", 0, 0)),
                Collections.<MerchantSpending>emptyList());
        JSONObject body = PublicReportJson.from(report, 500);
        assertEquals(0, body.getJSONArray("months").getJSONObject(0).getLong("totalCents"));
        assertEquals(0, body.getJSONArray("categorySpending").length());
    }
}
