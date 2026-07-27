package br.com.dragonboard.listacompras.backup;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public final class BackupFilePolicy {
    public static final String PREFIX = "lista-compras-";
    public static final String SUFFIX = ".sqlite";
    public static final int MAX_REMOTE_BACKUPS = 14;

    private BackupFilePolicy() {
    }

    public static String fileName(long timestamp) {
        SimpleDateFormat format =
                new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("America/Sao_Paulo"));
        return PREFIX + format.format(new Date(timestamp)) + SUFFIX;
    }

    public static boolean isManagedBackup(String name) {
        return name != null && name.startsWith(PREFIX) && name.endsWith(SUFFIX);
    }
}
