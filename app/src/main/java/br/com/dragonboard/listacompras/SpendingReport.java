package br.com.dragonboard.listacompras;

import java.util.List;
import java.util.Collections;

public final class SpendingReport {
    public final ReportPeriod period;
    public final long totalCents;
    public final long discountCents;
    public final int purchaseCount;
    public final int merchantCount;
    public final long averagePurchaseCents;
    public final List<MonthlySpending> months;
    public final List<MerchantSpending> merchants;
    public final List<CategorySpending> categorySpending;

    public SpendingReport(ReportPeriod period, long totalCents, long discountCents, int purchaseCount,
                          List<MonthlySpending> months, List<MerchantSpending> merchants) {
        this(period, totalCents, discountCents, purchaseCount, months, merchants,
                Collections.<CategorySpending>emptyList());
    }

    public SpendingReport(ReportPeriod period, long totalCents, long discountCents, int purchaseCount,
                          List<MonthlySpending> months, List<MerchantSpending> merchants,
                          List<CategorySpending> categorySpending) {
        this.period = period;
        this.totalCents = totalCents;
        this.discountCents = discountCents;
        this.purchaseCount = purchaseCount;
        merchantCount = merchants.size();
        averagePurchaseCents = purchaseCount == 0 ? 0 : Math.round(
                (double) totalCents / purchaseCount);
        this.months = months;
        this.merchants = merchants;
        this.categorySpending = categorySpending;
    }
}
