package br.com.dragonboard.listacompras;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

public final class SpendingReportTest {
    @Test public void calculatesTicketAndMerchantCount() {
        SpendingReport report = new SpendingReport(
                new ReportPeriod(1, 2, "2026-01-01", "2026-02-01", "UTC"),
                1001, 125, 2,
                Collections.singletonList(new MonthlySpending("2026-01", 1001, 2)),
                Arrays.asList(
                        new MerchantSpending(1, "12345678000199", "A", 600, 1),
                        new MerchantSpending(2, "98765432000199", "B", 401, 1)));

        assertEquals(501, report.averagePurchaseCents);
        assertEquals(125, report.discountCents);
        assertEquals(2, report.merchantCount);
    }

    @Test public void zeroPurchasesHaveZeroTicket() {
        SpendingReport report = new SpendingReport(
                new ReportPeriod(1, 2, "2026-01-01", "2026-02-01", "UTC"),
                0, 0, 0, Collections.<MonthlySpending>emptyList(),
                Collections.<MerchantSpending>emptyList());

        assertEquals(0, report.averagePurchaseCents);
        assertEquals(0, report.discountCents);
    }
}
