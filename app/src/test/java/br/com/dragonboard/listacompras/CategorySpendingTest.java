package br.com.dragonboard.listacompras;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.assertEquals;

public final class CategorySpendingTest {
    private CategorySpending category(Long id, long cents) {
        return new CategorySpending("2026-11", id, "Categoria " + id, cents);
    }

    @Test public void allocatesReceiptDiscountAndRetainsUncategorizedItems() {
        List<CategorySpending> result = CategorySpending.allocatePurchase("2026-11", 900,
                Arrays.asList(category(null, 200), category(1L, 800)));
        assertEquals("Sem categoria", result.get(0).categoryName);
        assertEquals(180, result.get(0).totalCents);
        assertEquals(720, result.get(1).totalCents);
    }

    @Test public void doesNotSubtractDiscountAgainWhenItemTotalsAlreadyMatchPaidAmount() {
        List<CategorySpending> result = CategorySpending.allocatePurchase("2026-11", 900,
                Arrays.asList(category(1L, 300), category(2L, 600)));
        assertEquals(300, result.get(0).totalCents);
        assertEquals(600, result.get(1).totalCents);
    }

    @Test public void preservesEveryCentWhenDividingDiscountsAndAdditions() {
        for (long paid : new long[]{1, 2, 100, 301, 400}) {
            List<CategorySpending> result = CategorySpending.allocatePurchase("2026-11", paid,
                    Arrays.asList(category(1L, 100), category(2L, 100), category(3L, 100)));
            long sum = 0;
            for (CategorySpending item : result) sum += item.totalCents;
            assertEquals(paid, sum);
        }
    }

    @Test public void receiptsWithoutItemCostsAreUncategorized() {
        List<CategorySpending> result = CategorySpending.allocatePurchase("2026-11", 150,
                Collections.<CategorySpending>emptyList());
        assertEquals(1, result.size());
        assertEquals(null, result.get(0).categoryId);
        assertEquals(150, result.get(0).totalCents);
    }

    @Test public void freePurchasesProduceNoSlices() {
        assertEquals(0, CategorySpending.allocatePurchase("2026-11", 0,
                Collections.singletonList(category(1L, 500))).size());
        assertEquals(0, CategorySpending.allocatePurchase("2026-11", 0,
                Collections.singletonList(category(1L, 0))).size());
    }

    @Test public void multiplicationDoesNotOverflowForLargeTotals() {
        List<CategorySpending> result = CategorySpending.allocatePurchase("2026-11", 8000000000L,
                Arrays.asList(category(1L, 4000000000L), category(2L, 4000000000L)));
        assertEquals(4000000000L, result.get(0).totalCents);
        assertEquals(4000000000L, result.get(1).totalCents);
    }
}
