package br.com.dragonboard.listacompras;

public final class ReportPeriod {
    public final long fromInclusive;
    public final long toExclusive;
    public final String fromDate;
    public final String toDateExclusive;
    public final String timeZoneId;

    public ReportPeriod(long fromInclusive, long toExclusive, String fromDate,
                        String toDateExclusive, String timeZoneId) {
        if (fromInclusive >= toExclusive) {
            throw new IllegalArgumentException("Período de relatório inválido");
        }
        this.fromInclusive = fromInclusive;
        this.toExclusive = toExclusive;
        this.fromDate = fromDate;
        this.toDateExclusive = toDateExclusive;
        this.timeZoneId = timeZoneId;
    }
}
