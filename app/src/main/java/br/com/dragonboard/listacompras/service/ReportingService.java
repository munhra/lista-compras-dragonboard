package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.MerchantSpending;
import br.com.dragonboard.listacompras.CategoryPriceReport;
import br.com.dragonboard.listacompras.MonthlySpending;
import br.com.dragonboard.listacompras.Product;
import br.com.dragonboard.listacompras.ProductPricePoint;
import br.com.dragonboard.listacompras.ProductPriceReport;
import br.com.dragonboard.listacompras.ProductPriceSeries;
import br.com.dragonboard.listacompras.ReportPeriod;
import br.com.dragonboard.listacompras.ReportCategory;
import br.com.dragonboard.listacompras.SpendingReport;
import br.com.dragonboard.listacompras.UnitNormalizer;
import br.com.dragonboard.listacompras.repository.ReportingRepository;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ReportingService {
    private static final int DEFAULT_MONTHS = 12;
    private static final int MAX_MONTHS = 120;

    private final ReportingRepository repository;
    private final ZoneId zoneId;

    public ReportingService(ReportingRepository repository) {
        this(repository, ZoneId.systemDefault());
    }

    ReportingService(ReportingRepository repository, ZoneId zoneId) {
        this.repository = repository;
        this.zoneId = zoneId;
    }

    public SpendingReport getSpendingReport(String fromDate, String toDateExclusive) {
        ReportPeriod period = resolvePeriod(fromDate, toDateExclusive);
        List<MonthlySpending> months = fillMissingMonths(
                period, repository.listMonthlySpending(period));
        List<MerchantSpending> merchants = repository.listMerchantSpending(period);
        long totalCents = 0;
        int purchaseCount = 0;
        for (MonthlySpending month : months) {
            totalCents += month.totalCents;
            purchaseCount += month.purchaseCount;
        }
        return new SpendingReport(
                period, totalCents, repository.totalDiscountCents(period),
                purchaseCount, months, merchants, repository.listCategorySpending(period));
    }

    public ProductPriceReport getProductPriceReport(long productId, String fromDate,
                                                    String toDateExclusive) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        ReportPeriod period = resolvePeriod(fromDate, toDateExclusive);
        Product product = repository.findProduct(productId);
        if (product == null) return null;
        List<ProductPricePoint> points = repository.listProductPrices(productId, period);
        return new ProductPriceReport(product, period, buildPriceSeries(points));
    }

    public CategoryPriceReport getCategoryPriceReport(long categoryId, String fromDate,
                                                      String toDateExclusive) {
        if (categoryId <= 0) throw new IllegalArgumentException("Categoria inv\u00e1lida");
        ReportPeriod period = resolvePeriod(fromDate, toDateExclusive);
        ReportCategory category = repository.findCategory(categoryId);
        if (category == null) return null;
        List<ProductPricePoint> points = repository.listCategoryPrices(categoryId, period);
        return new CategoryPriceReport(category, period, buildPriceSeries(points));
    }

    private List<ProductPriceSeries> buildPriceSeries(List<ProductPricePoint> points) {
        Map<String, List<ProductPricePoint>> byUnit =
                new LinkedHashMap<String, List<ProductPricePoint>>();
        for (ProductPricePoint point : points) {
            String unit = normalizeReportUnit(point.unit);
            List<ProductPricePoint> seriesPoints = byUnit.get(unit);
            if (seriesPoints == null) {
                seriesPoints = new ArrayList<ProductPricePoint>();
                byUnit.put(unit, seriesPoints);
            }
            seriesPoints.add(point);
        }
        List<ProductPriceSeries> series = new ArrayList<ProductPriceSeries>();
        for (Map.Entry<String, List<ProductPricePoint>> entry : byUnit.entrySet()) {
            series.add(new ProductPriceSeries(entry.getKey(), entry.getValue()));
        }
        return series;
    }

    static String normalizeReportUnit(String unit) {
        return UnitNormalizer.normalizeForReport(unit);
    }

    public ReportPeriod resolvePeriod(String fromDate, String toDateExclusive) {
        LocalDate start;
        LocalDate end;
        if (isBlank(fromDate) && isBlank(toDateExclusive)) {
            LocalDate firstCurrentMonth = LocalDate.now(zoneId).withDayOfMonth(1);
            start = firstCurrentMonth.minusMonths(DEFAULT_MONTHS - 1L);
            end = firstCurrentMonth.plusMonths(1);
        } else {
            if (isBlank(fromDate) || isBlank(toDateExclusive)) {
                throw new IllegalArgumentException(
                        "Informe as datas inicial e final do relatório");
            }
            try {
                start = LocalDate.parse(fromDate.trim());
                end = LocalDate.parse(toDateExclusive.trim());
            } catch (DateTimeException error) {
                throw new IllegalArgumentException("Data de relatório inválida", error);
            }
        }
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException(
                    "A data inicial deve ser anterior à data final");
        }
        if (start.plusMonths(MAX_MONTHS).isBefore(end)) {
            throw new IllegalArgumentException(
                    "O período máximo do relatório é de 120 meses");
        }
        return new ReportPeriod(
                start.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                end.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                start.toString(), end.toString(), zoneId.getId());
    }

    private List<MonthlySpending> fillMissingMonths(
            ReportPeriod period, List<MonthlySpending> actual) {
        Map<String, MonthlySpending> byMonth =
                new LinkedHashMap<String, MonthlySpending>();
        for (MonthlySpending month : actual) byMonth.put(month.month, month);
        List<MonthlySpending> result = new ArrayList<MonthlySpending>();
        YearMonth current = YearMonth.from(LocalDate.parse(period.fromDate));
        YearMonth end = YearMonth.from(
                LocalDate.parse(period.toDateExclusive).minusDays(1));
        while (!current.isAfter(end)) {
            String key = current.toString();
            MonthlySpending value = byMonth.get(key);
            result.add(value == null ? new MonthlySpending(key, 0, 0) : value);
            current = current.plusMonths(1);
        }
        return result;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().length() == 0;
    }
}
