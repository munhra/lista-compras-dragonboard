package br.com.dragonboard.listacompras.repository;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import br.com.dragonboard.listacompras.MerchantSpending;
import br.com.dragonboard.listacompras.CategorySpending;
import br.com.dragonboard.listacompras.MonthlySpending;
import br.com.dragonboard.listacompras.Product;
import br.com.dragonboard.listacompras.ProductPricePoint;
import br.com.dragonboard.listacompras.ReportPeriod;
import br.com.dragonboard.listacompras.ReportCategory;
import br.com.dragonboard.listacompras.ShoppingDb;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ReportingRepository {
    private static final String EFFECTIVE_DATE =
            "COALESCE(p.issued_at, p.created_at)";
    private static final String PURCHASE_TOTAL =
            "COALESCE(p.total_cents, (SELECT COALESCE(SUM(pi.total_cents), 0) " +
                    "FROM purchase_items pi WHERE pi.purchase_id = p.id))";

    private final ShoppingDb helper;

    public ReportingRepository(ShoppingDb helper) {
        this.helper = helper;
    }

    public List<MonthlySpending> listMonthlySpending(ReportPeriod period) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT strftime('%Y-%m', (" + EFFECTIVE_DATE +
                        " / 1000), 'unixepoch', 'localtime') AS report_month, " +
                        "SUM(" + PURCHASE_TOTAL + "), COUNT(*) " +
                        "FROM purchases p " +
                        "WHERE p.archived_at IS NULL AND " + EFFECTIVE_DATE +
                        " >= CAST(? AS INTEGER) " +
                        "AND " + EFFECTIVE_DATE + " < CAST(? AS INTEGER) " +
                        "GROUP BY report_month ORDER BY report_month",
                periodArguments(period));
        try {
            List<MonthlySpending> months = new ArrayList<MonthlySpending>();
            while (cursor.moveToNext()) {
                months.add(new MonthlySpending(
                        cursor.getString(0), cursor.getLong(1), cursor.getInt(2)));
            }
            return months;
        } finally {
            cursor.close();
        }
    }

    public List<MerchantSpending> listMerchantSpending(ReportPeriod period) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT m.id, m.cnpj, m.name, SUM(" + PURCHASE_TOTAL + ") AS spent, " +
                        "COUNT(*) FROM purchases p " +
                        "JOIN merchants m ON m.id = p.merchant_id " +
                        "WHERE p.archived_at IS NULL AND " + EFFECTIVE_DATE +
                        " >= CAST(? AS INTEGER) " +
                        "AND " + EFFECTIVE_DATE + " < CAST(? AS INTEGER) " +
                        "GROUP BY m.id, m.cnpj, m.name " +
                        "ORDER BY spent DESC, m.name COLLATE LOCALIZED, m.cnpj",
                periodArguments(period));
        try {
            List<MerchantSpending> merchants = new ArrayList<MerchantSpending>();
            while (cursor.moveToNext()) {
                merchants.add(new MerchantSpending(
                        cursor.getLong(0), cursor.getString(1), cursor.getString(2),
                        cursor.getLong(3), cursor.getInt(4)));
            }
            return merchants;
        } finally {
            cursor.close();
        }
    }

    public long totalDiscountCents(ReportPeriod period) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(p.discount_cents), 0) FROM purchases p " +
                        "WHERE p.archived_at IS NULL AND " + EFFECTIVE_DATE +
                        " >= CAST(? AS INTEGER) AND " + EFFECTIVE_DATE +
                        " < CAST(? AS INTEGER)", periodArguments(period));
        try {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0;
        } finally {
            cursor.close();
        }
    }

    public Product findProduct(long productId) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT id, name, price_cents, brand, category, unit " +
                        "FROM products WHERE id = ?",
                new String[]{String.valueOf(productId)});
        try {
            if (!cursor.moveToFirst()) return null;
            return new Product(
                    cursor.getLong(0), null, cursor.getString(1), cursor.getLong(2),
                    cursor.getString(3), cursor.getString(4), cursor.getString(5));
        } finally {
            cursor.close();
        }
    }

    public List<ProductPricePoint> listProductPrices(long productId, ReportPeriod period) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT i.id, p.id, " + EFFECTIVE_DATE + ", p.issued_at, p.created_at, " +
                        "m.cnpj, m.name, i.quantity, i.unit, i.unit_price_cents, " +
                        "i.discount_cents, i.total_cents " +
                        "FROM purchase_items i " +
                        "JOIN purchases p ON p.id = i.purchase_id " +
                        "JOIN merchants m ON m.id = p.merchant_id " +
                        "WHERE i.product_id = ? AND p.archived_at IS NULL " +
                        "AND " + EFFECTIVE_DATE + " >= CAST(? AS INTEGER) " +
                        "AND " + EFFECTIVE_DATE + " < CAST(? AS INTEGER) " +
                        "ORDER BY " + EFFECTIVE_DATE + ", i.id",
                new String[]{String.valueOf(productId),
                        String.valueOf(period.fromInclusive),
                        String.valueOf(period.toExclusive)});
        try {
            List<ProductPricePoint> points = new ArrayList<ProductPricePoint>();
            while (cursor.moveToNext()) {
                points.add(new ProductPricePoint(
                        cursor.getLong(0), cursor.getLong(1), cursor.getLong(2),
                        cursor.isNull(3) ? null : cursor.getLong(3), cursor.getLong(4),
                        cursor.getString(5), cursor.getString(6), cursor.getString(7),
                        cursor.getString(8), cursor.getLong(9), cursor.getLong(10),
                        cursor.getLong(11)));
            }
            return points;
        } finally {
            cursor.close();
        }
    }

    public ReportCategory findCategory(long categoryId) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT s.id, s.name, s.unit, COUNT(link.product_id) " +
                        "FROM shopping_items s " +
                        "LEFT JOIN shopping_item_products link " +
                        "ON link.shopping_item_id = s.id " +
                        "WHERE s.id = ? GROUP BY s.id, s.name, s.unit",
                new String[]{String.valueOf(categoryId)});
        try {
            if (!cursor.moveToFirst()) return null;
            return new ReportCategory(cursor.getLong(0), cursor.getString(1),
                    cursor.getString(2), cursor.getInt(3));
        } finally {
            cursor.close();
        }
    }

    public List<ProductPricePoint> listCategoryPrices(
            long categoryId, ReportPeriod period) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT i.id, purchase_history.id, product.id, product.name, " +
                        "COALESCE(purchase_history.issued_at, purchase_history.created_at), " +
                        "purchase_history.issued_at, purchase_history.created_at, " +
                        "m.cnpj, m.name, i.quantity, i.unit, i.unit_price_cents, " +
                        "i.discount_cents, i.total_cents " +
                        "FROM shopping_item_products link " +
                        "JOIN products product ON product.id = link.product_id " +
                        "JOIN purchase_items i ON i.product_id = product.id " +
                        "JOIN purchases purchase_history ON purchase_history.id = i.purchase_id " +
                        "JOIN merchants m ON m.id = purchase_history.merchant_id " +
                        "WHERE link.shopping_item_id = ? " +
                        "AND purchase_history.archived_at IS NULL " +
                        "AND COALESCE(purchase_history.issued_at, purchase_history.created_at) " +
                        ">= CAST(? AS INTEGER) " +
                        "AND COALESCE(purchase_history.issued_at, purchase_history.created_at) " +
                        "< CAST(? AS INTEGER) " +
                        "ORDER BY COALESCE(purchase_history.issued_at, " +
                        "purchase_history.created_at), i.id",
                new String[]{String.valueOf(categoryId),
                        String.valueOf(period.fromInclusive),
                        String.valueOf(period.toExclusive)});
        try {
            List<ProductPricePoint> points = new ArrayList<ProductPricePoint>();
            while (cursor.moveToNext()) {
                points.add(new ProductPricePoint(
                        cursor.getLong(0), cursor.getLong(1), cursor.getLong(2),
                        cursor.getString(3), cursor.getLong(4),
                        cursor.isNull(5) ? null : cursor.getLong(5), cursor.getLong(6),
                        cursor.getString(7), cursor.getString(8), cursor.getString(9),
                        cursor.getString(10), cursor.getLong(11), cursor.getLong(12),
                        cursor.getLong(13)));
            }
            return points;
        } finally {
            cursor.close();
        }
    }

    public List<CategorySpending> listCategorySpending(ReportPeriod period) {
        // The unique product_id in shopping_item_products prevents duplicate item costs.
        // LEFT JOINs retain unassociated items, inactive categories and receipts without items.
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT p.id, strftime('%Y-%m', (" + EFFECTIVE_DATE +
                        " / 1000), 'unixepoch', 'localtime'), " + PURCHASE_TOTAL + ", " +
                        "s.id, s.name, COALESCE(SUM(i.total_cents), 0) " +
                        "FROM purchases p " +
                        "LEFT JOIN purchase_items i ON i.purchase_id = p.id " +
                        "LEFT JOIN shopping_item_products link ON link.product_id = i.product_id " +
                        "LEFT JOIN shopping_items s ON s.id = link.shopping_item_id " +
                        "WHERE p.archived_at IS NULL AND " + EFFECTIVE_DATE +
                        " >= CAST(? AS INTEGER) AND " + EFFECTIVE_DATE + " < CAST(? AS INTEGER) " +
                        "GROUP BY p.id, s.id ORDER BY p.id, s.id", periodArguments(period));
        try {
            Map<String, CategorySpending> totals = new LinkedHashMap<String, CategorySpending>();
            List<CategorySpending> purchase = new ArrayList<CategorySpending>();
            long purchaseId = -1;
            long paid = 0;
            String month = null;
            while (cursor.moveToNext()) {
                if (purchaseId != cursor.getLong(0)) {
                    if (purchaseId != -1) addCategoryPurchase(totals, month, paid, purchase);
                    purchase.clear();
                    purchaseId = cursor.getLong(0);
                    month = cursor.getString(1);
                    paid = cursor.getLong(2);
                }
                purchase.add(new CategorySpending(month,
                        cursor.isNull(3) ? null : cursor.getLong(3),
                        cursor.getString(4), cursor.getLong(5)));
            }
            if (purchaseId != -1) addCategoryPurchase(totals, month, paid, purchase);
            return new ArrayList<CategorySpending>(totals.values());
        } finally {
            cursor.close();
        }
    }

    private void addCategoryPurchase(Map<String, CategorySpending> totals, String month,
                                     long paid, List<CategorySpending> purchase) {
        for (CategorySpending category : CategorySpending.allocatePurchase(month, paid, purchase)) {
            String key = month + ":" + category.categoryId;
            CategorySpending previous = totals.get(key);
            totals.put(key, new CategorySpending(month, category.categoryId, category.categoryName,
                    category.totalCents + (previous == null ? 0 : previous.totalCents)));
        }
    }

    private String[] periodArguments(ReportPeriod period) {
        return new String[]{String.valueOf(period.fromInclusive),
                String.valueOf(period.toExclusive)};
    }
}
