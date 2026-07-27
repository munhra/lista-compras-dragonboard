package br.com.dragonboard.listacompras.backup;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class BackupFilePolicyTest {
    @Test public void createsStableSaoPauloFileName() {
        assertEquals("lista-compras-2023-11-14_19-13-20.sqlite",
                BackupFilePolicy.fileName(1700000000000L));
    }

    @Test public void recognizesOnlyManagedSqliteBackups() {
        assertTrue(BackupFilePolicy.isManagedBackup(
                "lista-compras-2026-07-27_10-30-00.sqlite"));
        assertFalse(BackupFilePolicy.isManagedBackup("shopping.db"));
        assertFalse(BackupFilePolicy.isManagedBackup(
                "lista-compras-2026-07-27_10-30-00.sqlite.tmp"));
        assertFalse(BackupFilePolicy.isManagedBackup(null));
    }
}
