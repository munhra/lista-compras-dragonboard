package br.com.dragonboard.listacompras;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/** A mutually exclusive category's share of the paid receipt total, in cents. */
public final class CategorySpending {
    public final String month;
    public final Long categoryId;
    public final String categoryName;
    public final long totalCents;

    public CategorySpending(String month, Long categoryId, String categoryName, long totalCents) {
        this.month = month;
        this.categoryId = categoryId;
        this.categoryName = categoryId == null ? "Sem categoria" : categoryName;
        this.totalCents = totalCents;
    }

    /**
     * Reconciles item subtotals with the amount actually paid. Receipt-level discounts
     * and additions are allocated proportionally, without subtracting discounts twice.
     * Cumulative integer division keeps rounding deterministic and preserves every cent.
     */
    public static List<CategorySpending> allocatePurchase(
            String month, long paidCents, List<CategorySpending> subtotals) {
        if (paidCents < 0) throw new IllegalArgumentException("Total pago inválido");
        BigInteger total = BigInteger.ZERO;
        for (CategorySpending subtotal : subtotals) {
            if (subtotal.totalCents < 0) throw new IllegalArgumentException("Subtotal inválido");
            total = total.add(BigInteger.valueOf(subtotal.totalCents));
        }
        List<CategorySpending> result = new ArrayList<CategorySpending>();
        if (total.signum() == 0) {
            if (paidCents > 0) result.add(new CategorySpending(month, null, null, paidCents));
            return result;
        }
        BigInteger cumulative = BigInteger.ZERO;
        long allocated = 0;
        for (CategorySpending subtotal : subtotals) {
            cumulative = cumulative.add(BigInteger.valueOf(subtotal.totalCents));
            long target = cumulative.multiply(BigInteger.valueOf(paidCents)).divide(total).longValue();
            long amount = target - allocated;
            allocated = target;
            if (amount > 0) result.add(new CategorySpending(
                    month, subtotal.categoryId, subtotal.categoryName, amount));
        }
        return result;
    }
}
