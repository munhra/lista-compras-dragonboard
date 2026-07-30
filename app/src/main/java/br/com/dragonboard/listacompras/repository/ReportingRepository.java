package br.com.dragonboard.listacompras.repository;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import br.com.dragonboard.listacompras.MerchantSpending;
import br.com.dragonboard.listacompras.MonthlySpending;
import br.com.dragonboard.listacompras.Product;
import br.com.dragonboard.listacompras.ProductPricePoint;
import br.com.dragonboard.listacompras.ReportPeriod;
import br.com.dragonboard.listacompras.ShoppingDb;

import java.util.ArrayList;
import java.util.List;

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
                        "ORDER BY spent DESC, m.name COLLATE NOCASE, m.cnpj",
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

    private String[] periodArguments(ReportPeriod period) {
        return new String[]{String.valueOf(period.fromInclusive),
                String.valueOf(period.toExclusive)};
    }
}
