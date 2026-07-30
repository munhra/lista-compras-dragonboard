package br.com.dragonboard.listacompras;

public final class MonthlySpending {
    public final String month;
    public final long totalCents;
    public final int purchaseCount;

    public MonthlySpending(String month, long totalCents, int purchaseCount) {
        this.month = month;
        this.totalCents = totalCents;
        this.purchaseCount = purchaseCount;
    }
}
