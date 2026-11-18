package br.com.dragonboard.listacompras.server;

import br.com.dragonboard.listacompras.CategorySpending;
import br.com.dragonboard.listacompras.MonthlySpending;
import br.com.dragonboard.listacompras.SpendingReport;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Explicit public projection: no merchants, receipts, products or account details. */
final class PublicReportJson {
    private PublicReportJson() { }

    static JSONObject from(SpendingReport report, long generatedAt) throws JSONException {
        JSONObject body = new JSONObject();
        JSONObject period = new JSONObject();
        period.put("from", report.period.fromDate);
        period.put("toExclusive", report.period.toDateExclusive);
        period.put("timeZone", report.period.timeZoneId);
        body.put("period", period);
        JSONArray months = new JSONArray();
        for (MonthlySpending month : report.months) {
            JSONObject item = new JSONObject();
            item.put("month", month.month);
            item.put("totalCents", month.totalCents);
            item.put("purchaseCount", month.purchaseCount);
            months.put(item);
        }
        body.put("months", months);
        JSONArray categories = new JSONArray();
        for (CategorySpending category : report.categorySpending) {
            JSONObject item = new JSONObject();
            item.put("month", category.month);
            item.put("categoryName", category.categoryName);
            item.put("totalCents", category.totalCents);
            categories.put(item);
        }
        body.put("categorySpending", categories);
        body.put("generatedAt", generatedAt);
        return body;
    }
}
