package br.com.dragonboard.listacompras;

public final class ReportCategory {
    public final long id;
    public final String name;
    public final String unit;
    public final int productCount;

    public ReportCategory(long id, String name, String unit, int productCount) {
        this.id = id;
        this.name = name;
        this.unit = unit;
        this.productCount = productCount;
    }
}
