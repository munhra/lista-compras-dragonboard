package br.com.dragonboard.listacompras.backup;

public final class BackupResult {
    public final String fileName;
    public final long createdAt;
    public final long sizeBytes;
    public final boolean localSaved;
    public final boolean cloudSaved;
    public final String sha256;

    public BackupResult(String fileName, long createdAt, long sizeBytes,
                        boolean localSaved, boolean cloudSaved, String sha256) {
        this.fileName = fileName;
        this.createdAt = createdAt;
        this.sizeBytes = sizeBytes;
        this.localSaved = localSaved;
        this.cloudSaved = cloudSaved;
        this.sha256 = sha256;
    }
}
