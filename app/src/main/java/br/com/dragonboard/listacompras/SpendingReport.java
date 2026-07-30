package br.com.dragonboard.listacompras;

import java.util.List;

public final class SpendingReport {
    public final ReportPeriod period;
    public final long totalCents;
    public final int purchaseCount;
    public final int merchantCount;
    public final long averagePurchaseCents;
    public final List<MonthlySpending> months;
    public final List<MerchantSpending> merchants;

    public SpendingReport(ReportPeriod period, long totalCents, int purchaseCount,
                          List<MonthlySpending> months, List<MerchantSpending> merchants) {
        this.period = period;
        this.totalCents = totalCents;
        this.purchaseCount = purchaseCount;
        merchantCount = merchants.size();
        averagePurchaseCents = purchaseCount == 0 ? 0 : Math.round(
                (double) totalCents / purchaseCount);
        this.months = months;
        this.merchants = merchants;
    }
}
