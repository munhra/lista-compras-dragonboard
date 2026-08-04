package br.com.dragonboard.listacompras.backup;

public final class CloudBackupReceipt {
    public final String fileName;
    public final long sizeBytes;
    public final String sha256;
    public final String uploadedAt;

    CloudBackupReceipt(String fileName, long sizeBytes, String sha256,
                       String uploadedAt) {
        this.fileName = fileName;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.uploadedAt = uploadedAt;
    }
}
