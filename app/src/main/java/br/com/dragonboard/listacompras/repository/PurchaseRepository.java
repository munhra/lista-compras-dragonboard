package br.com.dragonboard.listacompras.repository;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import br.com.dragonboard.listacompras.PurchaseItem;
import br.com.dragonboard.listacompras.PurchaseDetails;
import br.com.dragonboard.listacompras.PurchaseItemSnapshot;
import br.com.dragonboard.listacompras.PurchaseSummary;
import br.com.dragonboard.listacompras.ShoppingDb;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public final class PurchaseRepository {
    private final ShoppingDb helper;

    public PurchaseRepository(ShoppingDb helper) {
        this.helper = helper;
    }

    /**
     * Retorna -1 quando a chave de acesso ja existe. Nenhum item e criado implicitamente.
     */
    public long createPurchase(String accessKey, String merchantCnpj, String merchantName,
                               Long issuedAt, Long totalCents) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            long purchaseId = insertPurchase(db, accessKey, merchantCnpj, merchantName,
                    issuedAt, totalCents);
            db.setTransactionSuccessful();
            return purchaseId;
        } finally {
            db.endTransaction();
        }
    }

    /**
     * Cria cabecalho e itens atomicamente. Retorna -1 sem inserir itens se a NFC-e ja existe.
     */
    public long createPurchaseWithItems(String accessKey, String merchantCnpj,
                                        String merchantName, Long issuedAt, Long totalCents,
                                        List<PurchaseItem> items) {
        return createPurchaseWithItems(accessKey, merchantCnpj, merchantName, issuedAt,
                totalCents, 0, items);
    }

    public long createPurchaseWithItems(String accessKey, String merchantCnpj,
                                        String merchantName, Long issuedAt, Long totalCents,
                                        long discountCents, List<PurchaseItem> items) {
        if (items == null) throw new IllegalArgumentException("Itens obrigatórios");
        if (discountCents < 0) throw new IllegalArgumentException("Desconto inválido");
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            long purchaseId = insertPurchase(db, accessKey, merchantCnpj, merchantName,
                    issuedAt, totalCents, discountCents);
            if (purchaseId == -1) {
                db.setTransactionSuccessful();
                return -1;
            }
            for (PurchaseItem item : items) insertItem(db, purchaseId, item);
            db.setTransactionSuccessful();
            return purchaseId;
        } finally {
            db.endTransaction();
        }
    }

    public long addItem(long purchaseId, PurchaseItem item) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            long itemId = insertItem(db, purchaseId, item);
            db.setTransactionSuccessful();
            return itemId;
        } finally {
            db.endTransaction();
        }
    }

    public void addItems(long purchaseId, List<PurchaseItem> items) {
        if (items == null) throw new IllegalArgumentException("Itens obrigatórios");
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            for (PurchaseItem item : items) insertItem(db, purchaseId, item);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public boolean existsByAccessKey(String accessKey) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT 1 FROM purchases WHERE access_key = ?",
                new String[]{normalizeAccessKey(accessKey)});
        try {
            return cursor.moveToFirst();
        } finally {
            cursor.close();
        }
    }

    public List<PurchaseSummary> listSummaries(int limit, int offset) {
        return listSummaries(false, limit, offset);
    }

    public List<PurchaseSummary> listSummaries(boolean archived, int limit, int offset) {
        if (limit < 1) throw new IllegalArgumentException("Limite inválido");
        if (offset < 0) throw new IllegalArgumentException("Offset inválido");
        String archiveFilter = archived ? "p.archived_at IS NOT NULL" :
                "p.archived_at IS NULL";
        String order = archived ? "p.archived_at DESC, p.id DESC" :
                "COALESCE(p.issued_at, p.created_at) DESC, p.id DESC";
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT p.id, p.access_key, m.cnpj, m.name, p.issued_at, p.total_cents, " +
                        "p.discount_cents, p.created_at, p.archived_at, COUNT(i.id), " +
                        "COALESCE(SUM(CASE WHEN i.id IS NOT NULL AND i.product_id IS NULL " +
                        "THEN 1 ELSE 0 END), 0) " +
                        "FROM purchases p JOIN merchants m ON m.id = p.merchant_id " +
                        "LEFT JOIN purchase_items i ON i.purchase_id = p.id " +
                        "WHERE " + archiveFilter + " " +
                        "GROUP BY p.id, p.access_key, m.cnpj, m.name, p.issued_at, " +
                        "p.total_cents, p.discount_cents, p.created_at, p.archived_at " +
                        "ORDER BY " + order + " " +
                        "LIMIT ? OFFSET ?",
                new String[]{String.valueOf(limit), String.valueOf(offset)});
        try {
            List<PurchaseSummary> purchases = new ArrayList<PurchaseSummary>();
            while (cursor.moveToNext()) {
                purchases.add(new PurchaseSummary(
                        cursor.getLong(0),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.getString(3),
                        cursor.isNull(4) ? null : cursor.getLong(4),
                        cursor.isNull(5) ? null : cursor.getLong(5),
                        cursor.getLong(6),
                        cursor.getLong(7),
                        cursor.isNull(8) ? null : cursor.getLong(8),
                        cursor.getInt(9),
                        cursor.getInt(10)));
            }
            return purchases;
        } finally {
            cursor.close();
        }
    }

    public long countPurchases() {
        return countPurchases(false);
    }

    public long countPurchases(boolean archived) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM purchases WHERE archived_at IS " +
                        (archived ? "NOT NULL" : "NULL"), null);
        try {
            cursor.moveToFirst();
            return cursor.getLong(0);
        } finally {
            cursor.close();
        }
    }

    public PurchaseDetails findDetails(long purchaseId) {
        if (purchaseId <= 0) throw new IllegalArgumentException("Compra inválida");
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor purchase = db.rawQuery(
                "SELECT p.id, p.access_key, m.cnpj, m.name, p.issued_at, p.total_cents, " +
                        "p.discount_cents, p.created_at, p.archived_at " +
                        "FROM purchases p JOIN merchants m ON m.id = p.merchant_id " +
                        "WHERE p.id = ?",
                new String[]{String.valueOf(purchaseId)});
        try {
            if (!purchase.moveToFirst()) return null;
            List<PurchaseItemSnapshot> items = findItemSnapshots(db, purchaseId);
            return new PurchaseDetails(
                    purchase.getLong(0),
                    purchase.getString(1),
                    purchase.getString(2),
                    purchase.getString(3),
                    purchase.isNull(4) ? null : purchase.getLong(4),
                    purchase.isNull(5) ? null : purchase.getLong(5),
                    purchase.getLong(6),
                    purchase.getLong(7),
                    purchase.isNull(8) ? null : purchase.getLong(8),
                    items);
        } finally {
            purchase.close();
        }
    }

    public PurchaseDetails setArchived(long purchaseId, boolean archived) {
        if (purchaseId <= 0) throw new IllegalArgumentException("Compra inválida");
        ContentValues values = new ContentValues();
        if (archived) values.put("archived_at", System.currentTimeMillis());
        else values.putNull("archived_at");
        int updated = helper.getWritableDatabase().update(
                "purchases", values, "id = ?", new String[]{String.valueOf(purchaseId)});
        return updated == 1 ? findDetails(purchaseId) : null;
    }

    private List<PurchaseItemSnapshot> findItemSnapshots(SQLiteDatabase db, long purchaseId) {
        Cursor cursor = db.rawQuery(
                "SELECT i.id, i.product_id, p.name, i.merchant_code, i.reported_gtin, " +
                        "i.receipt_description, i.quantity, i.unit, i.unit_price_cents, " +
                        "i.discount_cents, i.total_cents " +
                        "FROM purchase_items i LEFT JOIN products p ON p.id = i.product_id " +
                        "WHERE i.purchase_id = ? ORDER BY i.id",
                new String[]{String.valueOf(purchaseId)});
        try {
            List<PurchaseItemSnapshot> items = new ArrayList<PurchaseItemSnapshot>();
            while (cursor.moveToNext()) {
                items.add(new PurchaseItemSnapshot(
                        cursor.getLong(0),
                        cursor.isNull(1) ? null : cursor.getLong(1),
                        cursor.getString(2),
                        cursor.getString(3),
                        cursor.getString(4),
                        cursor.getString(5),
                        cursor.getString(6),
                        cursor.getString(7),
                        cursor.getLong(8),
                        cursor.getLong(9),
                        cursor.getLong(10)));
            }
            return items;
        } finally {
            cursor.close();
        }
    }

    private long insertPurchase(SQLiteDatabase db, String accessKey, String merchantCnpj,
                                String merchantName, Long issuedAt, Long totalCents) {
        return insertPurchase(db, accessKey, merchantCnpj, merchantName, issuedAt,
                totalCents, 0);
    }

    private long insertPurchase(SQLiteDatabase db, String accessKey, String merchantCnpj,
                                String merchantName, Long issuedAt, Long totalCents,
                                long discountCents) {
        if (totalCents != null && totalCents < 0) {
            throw new IllegalArgumentException("Total da compra inválido");
        }
        if (discountCents < 0) throw new IllegalArgumentException("Desconto inválido");
        long merchantId = ProductRepository.getOrCreateMerchant(db,
                ProductRepository.normalizeCnpj(merchantCnpj), merchantName);
        ContentValues values = new ContentValues();
        values.put("access_key", normalizeAccessKey(accessKey));
        values.put("merchant_id", merchantId);
        if (issuedAt == null) values.putNull("issued_at");
        else values.put("issued_at", issuedAt);
        if (totalCents == null) values.putNull("total_cents");
        else values.put("total_cents", totalCents);
        values.put("discount_cents", discountCents);
        values.put("created_at", System.currentTimeMillis());
        return db.insertWithOnConflict("purchases", null, values,
                SQLiteDatabase.CONFLICT_IGNORE);
    }

    private long insertItem(SQLiteDatabase db, long purchaseId, PurchaseItem item) {
        if (item == null) throw new IllegalArgumentException("Item obrigatório");
        if (item.receiptDescription == null ||
                item.receiptDescription.trim().length() == 0) {
            throw new IllegalArgumentException("Descrição da nota obrigatória");
        }
        if (item.unit == null || item.unit.trim().length() == 0) {
            throw new IllegalArgumentException("Unidade obrigatória");
        }
        try {
            if (item.quantity == null ||
                    new BigDecimal(item.quantity.trim()).compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Quantidade inválida");
            }
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Quantidade inválida", error);
        }
        if (item.unitPriceCents < 0 || item.discountCents < 0 || item.totalCents < 0) {
            throw new IllegalArgumentException("Valores monetários inválidos");
        }

        ContentValues values = new ContentValues();
        values.put("purchase_id", purchaseId);
        if (item.productId == null) values.putNull("product_id");
        else values.put("product_id", item.productId);
        putNullable(values, "merchant_code", item.merchantCode);
        putNullable(values, "reported_gtin", item.reportedGtin);
        values.put("receipt_description", item.receiptDescription);
        values.put("quantity", item.quantity.trim());
        values.put("unit", item.unit);
        values.put("unit_price_cents", item.unitPriceCents);
        values.put("discount_cents", item.discountCents);
        values.put("total_cents", item.totalCents);
        return db.insertOrThrow("purchase_items", null, values);
    }

    private String normalizeAccessKey(String value) {
        if (value == null) throw new IllegalArgumentException("Chave de acesso obrigatória");
        String normalized = value.replaceAll("\\s", "");
        if (normalized.length() == 0) {
            throw new IllegalArgumentException("Chave de acesso obrigatória");
        }
        return normalized;
    }

    private void putNullable(ContentValues values, String column, String value) {
        if (value == null) values.putNull(column);
        else values.put(column, value);
    }
}
