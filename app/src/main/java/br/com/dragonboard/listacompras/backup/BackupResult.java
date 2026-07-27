package br.com.dragonboard.listacompras.backup;

public final class BackupResult {
    public final String fileName;
    public final long createdAt;
    public final long sizeBytes;

    public BackupResult(String fileName, long createdAt, long sizeBytes) {
        this.fileName = fileName;
        this.createdAt = createdAt;
        this.sizeBytes = sizeBytes;
    }
}
