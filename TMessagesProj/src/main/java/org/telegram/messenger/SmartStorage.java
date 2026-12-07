package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;

/** Stable Smart storage names. */
public final class SmartStorage {
    public static final String MEDIA_FOLDER = "Smart";

    private SmartStorage() {}

    public static File accountFiles(int account) {
        File root = ApplicationLoader.getFilesDirFixed();
        if (account == 0) return root;
        File directory = new File(root, "usr" + account);
        // SMART_STORAGE_MIGRATION_V1: preserve access if the legacy directory could not be moved.
        directory = SmartStorageMigration.recoverAccountDirectory(root, account, directory);
        directory.mkdirs();
        return directory;
    }

    public static SharedPreferences accountPreferences(Context context, int account) {
        String name = accountPreferenceName(account);
        // SMART_STORAGE_MIGRATION_V1: preserve access if the legacy preferences could not be moved.
        name = SmartStorageMigration.recoverPreferenceName(context, account, name);
        return context.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    static String accountPreferenceName(int account) {
        return "user" + (account + 1);
    }
}
