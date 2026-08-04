package br.com.dragonboard.listacompras.backup;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

public final class BackupPreferences {
    private static final String PREFERENCES = "backup_preferences";
    private static final String KEY_FOLDER_URI = "folder_uri";
    private static final String KEY_LAST_SUCCESS_AT = "last_success_at";
    private static final String KEY_LAST_FILE_NAME = "last_file_name";
    private static final String KEY_LAST_ERROR = "last_error";
    private static final String KEY_LAST_CLOUD_SUCCESS_AT = "last_cloud_success_at";

    private final SharedPreferences preferences;

    public BackupPreferences(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(
                PREFERENCES, Context.MODE_PRIVATE);
    }

    public Uri getFolderUri() {
        String value = preferences.getString(KEY_FOLDER_URI, null);
        return value == null ? null : Uri.parse(value);
    }

    public boolean isConfigured() {
        return getFolderUri() != null;
    }

    public void setFolderUri(Uri uri) {
        preferences.edit()
                .putString(KEY_FOLDER_URI, uri.toString())
                .remove(KEY_LAST_ERROR)
                .apply();
    }

    public void clearFolder() {
        preferences.edit().remove(KEY_FOLDER_URI).apply();
    }

    public long getLastSuccessAt() {
        return preferences.getLong(KEY_LAST_SUCCESS_AT, 0L);
    }

    public String getLastFileName() {
        return preferences.getString(KEY_LAST_FILE_NAME, null);
    }

    public String getLastError() {
        return preferences.getString(KEY_LAST_ERROR, null);
    }

    public long getLastCloudSuccessAt() {
        return preferences.getLong(KEY_LAST_CLOUD_SUCCESS_AT, 0L);
    }

    public void recordSuccess(long timestamp, String fileName, boolean cloudSaved) {
        SharedPreferences.Editor editor = preferences.edit()
                .putLong(KEY_LAST_SUCCESS_AT, timestamp)
                .putString(KEY_LAST_FILE_NAME, fileName)
                .remove(KEY_LAST_ERROR);
        if (cloudSaved) editor.putLong(KEY_LAST_CLOUD_SUCCESS_AT, timestamp);
        editor.apply();
    }

    public void recordError(String message) {
        preferences.edit()
                .putString(KEY_LAST_ERROR, message == null ?
                        "Falha desconhecida" : message)
                .apply();
    }
}
