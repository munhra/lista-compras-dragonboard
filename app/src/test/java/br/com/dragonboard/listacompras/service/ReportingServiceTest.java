package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.ReportPeriod;

import org.junit.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class ReportingServiceTest {
    private final ZoneId zone = ZoneId.of("America/Sao_Paulo");
    private final ReportingService service = new ReportingService(null, zone);

    @Test public void resolvesCustomPeriodAtLocalMidnight() {
        ReportPeriod period = service.resolvePeriod("2026-01-01", "2026-02-01");

        assertEquals("2026-01-01", period.fromDate);
        assertEquals("2026-02-01", period.toDateExclusive);
        assertEquals("America/Sao_Paulo", period.timeZoneId);
        assertEquals(LocalDate.of(2026, 1, 1),
                Instant.ofEpochMilli(period.fromInclusive).atZone(zone).toLocalDate());
        assertEquals(LocalDate.of(2026, 2, 1),
                Instant.ofEpochMilli(period.toExclusive).atZone(zone).toLocalDate());
    }

    @Test public void defaultPeriodContainsTwelveCalendarMonths() {
        ReportPeriod period = service.resolvePeriod(null, null);
        LocalDate start = LocalDate.parse(period.fromDate);
        LocalDate exclusiveEnd = LocalDate.parse(period.toDateExclusive);

        assertEquals(1, start.getDayOfMonth());
        assertEquals(1, exclusiveEnd.getDayOfMonth());
        assertEquals(12, ChronoUnit.MONTHS.between(start, exclusiveEnd));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsIncompletePeriod() {
        service.resolvePeriod("2026-01-01", null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsReversedPeriod() {
        service.resolvePeriod("2026-02-01", "2026-01-01");
    }

    @Test public void acceptsMaximumPeriod() {
        ReportPeriod period = service.resolvePeriod("2020-01-01", "2030-01-01");
        assertTrue(period.toExclusive > period.fromInclusive);
    }

    @Test public void normalizesEquivalentReceiptUnitsForTheSameSeries() {
        assertEquals("UN", ReportingService.normalizeReportUnit("un"));
        assertEquals("UN", ReportingService.normalizeReportUnit(" UN "));
        assertEquals("KG", ReportingService.normalizeReportUnit("kg0001"));
        assertEquals("UN", ReportingService.normalizeReportUnit("un0001"));
        assertEquals("sem unidade", ReportingService.normalizeReportUnit(" "));
        assertEquals("sem unidade", ReportingService.normalizeReportUnit(null));
    }
}
