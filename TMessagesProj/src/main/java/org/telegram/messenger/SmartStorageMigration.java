package org.telegram.messenger;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.UserManager;
import android.provider.MediaStore;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.SQLite.SQLitePreparedStatement;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SMART_STORAGE_MIGRATION_V1
 * One-time migration from the previous Smart storage layout. Keep the read compatibility
 * hooks until every supported upgrade path has migrated, including saved message paths.
 */
public final class SmartStorageMigration {
    private static final String PREFERENCES_DIRECTORY = "prefs";
    private static final String STATE = "smartStorageMigrationV1";
    private static final String LEGACY_MEDIA = "Telegram";
    private static final String[] MEDIA_TYPES = {
            "Images", "Video", "Audio", "Documents", "Files", "Stories"
    };
    private static volatile Map<String, String> mediaRoots = new LinkedHashMap<>();

    private SmartStorageMigration() {}

    // SMART_PREFERENCES_DIRECTORY_V2. Called at application attachment, before any preferences are opened.
    static void migratePreferenceDirectory(Context context) {
        File legacy = preferencesDirectory(context);
        File current = new File(legacy.getParentFile(), PREFERENCES_DIRECTORY);
        String legacyPath = legacy.getPath();
        String currentPath = current.getPath();
        try {
            int legacyMode = pathMode(legacyPath);
            if (OsConstants.S_ISLNK(legacyMode)) {
                // A converted install already has the framework's compatibility link.
                return;
            }
            if (Build.VERSION.SDK_INT >= 24 && !context.getSystemService(UserManager.class).isUserUnlocked()) {
                return;
            }
            int currentMode = pathMode(currentPath);
            if ((legacyMode != 0 && !OsConstants.S_ISDIR(legacyMode))
                    || (currentMode != 0 && (!OsConstants.S_ISDIR(currentMode) || legacyMode != 0))) {
                android.util.Log.w("SmartStorage", "Conflicting preferences directories; migration skipped");
                return;
            }

            if (legacyMode != 0) {
                Os.rename(legacyPath, currentPath);
            } else if (currentMode == 0) {
                Os.mkdir(currentPath, 0700);
            }
            try {
                // Framework callers always use shared_prefs. Keep one physical directory for all callers.
                Os.symlink(PREFERENCES_DIRECTORY, legacyPath);
                if (!legacy.isDirectory()) {
                    Os.remove(legacyPath);
                    throw new IOException("Could not access the preferences directory through its link");
                }
            } catch (ErrnoException | IOException e) {
                // Keep the existing preferences readable if a device refuses the link.
                if (pathMode(legacyPath) == 0) {
                    Os.rename(currentPath, legacyPath);
                }
                throw e;
            }
            android.util.Log.i("SmartStorage", "Preferences directory v2 migrated to prefs");
        } catch (ErrnoException | IOException e) {
            android.util.Log.w("SmartStorage", "Preferences directory migration failed", e);
        }
    }

    private static int pathMode(String path) throws ErrnoException {
        try {
            return Os.lstat(path).st_mode;
        } catch (ErrnoException e) {
            if (e.errno == OsConstants.ENOENT) return 0;
            throw e;
        }
    }

    // Called before account preferences, databases, or the native connection manager are opened.
    static void migratePrivateStorage(Context context) {
        SharedPreferences marker = state(context);
        if (marker.getBoolean("private_complete", false)) return;
        File preferences = preferencesDirectory(context);
        if (!preferences.isDirectory()) return;
        File files = context.getFilesDir();
        boolean complete = true;
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            File accountDir = files;
            if (account != 0) {
                File legacy = new File(files, "account" + account);
                File current = new File(files, "usr" + account);
                complete &= moveIfAbsent(legacy, current);
                accountDir = recoverAccountDirectory(files, account, current);
            }
            complete &= movePair(accountDir, "tgnet.dat", "net.dat");
            complete &= movePair(preferences, legacyPreferenceName(account) + ".xml",
                    SmartStorage.accountPreferenceName(account) + ".xml");
        }
        marker.edit().putBoolean("private_complete", complete).commit();
        android.util.Log.i("SmartStorage", "Private layout v1 complete: " + complete);
    }

    static File recoverAccountDirectory(File root, int account, File current) {
        File legacy = new File(root, "account" + account);
        return legacy.isDirectory() ? legacy : current;
    }

    static String recoverPreferenceName(Context context, int account, String current) {
        File preferences = preferencesDirectory(context);
        String legacy = legacyPreferenceName(account);
        return !hasPair(preferences, current + ".xml") && hasPair(preferences, legacy + ".xml")
                ? legacy : current;
    }

    private static String legacyPreferenceName(int account) {
        return account == 0 ? "userconfing" : "userconfig" + account;
    }

    private static File preferencesDirectory(Context context) {
        // Resolve through Android's normal path, including when a device falls back to the old layout.
        return new File(context.getApplicationInfo().dataDir, "shared_prefs");
    }

    private static boolean hasPair(File directory, String name) {
        return new File(directory, name).exists() || new File(directory, name + ".bak").exists();
    }

    private static boolean movePair(File directory, String oldName, String newName) {
        // Preserve the backup first: both Android and tgnet give it priority on recovery.
        return moveIfAbsent(new File(directory, oldName + ".bak"), new File(directory, newName + ".bak"))
                && moveIfAbsent(new File(directory, oldName), new File(directory, newName));
    }

    private static boolean moveIfAbsent(File source, File destination) {
        return !source.exists() || (!destination.exists() && source.renameTo(destination));
    }

    static synchronized void migrateOwnedMedia(Context context) {
        Map<String, String> roots = new LinkedHashMap<>();
        boolean complete = true;
        for (File[] group : new File[][] {context.getExternalFilesDirs(null), context.getExternalMediaDirs()}) {
            if (group == null) continue;
            for (File parent : group) {
                if (parent == null) continue;
                File oldRoot = new File(parent, LEGACY_MEDIA);
                File newRoot = new File(parent, SmartStorage.MEDIA_FOLDER);
                roots.put(oldRoot.getAbsolutePath(), newRoot.getAbsolutePath());
                if (oldRoot.isDirectory()) {
                    complete &= migrateOwnedMediaRoot(oldRoot, newRoot);
                }
            }
        }
        mediaRoots = roots;
        SharedPreferences marker = state(context);
        if (!complete || !marker.getBoolean("owned_media_complete", false)) {
            marker.edit().putBoolean("owned_media_complete", complete).apply();
            android.util.Log.i("SmartStorage", "App media layout v1 complete: " + complete);
        }
    }

    private static boolean migrateOwnedMediaRoot(File oldRoot, File newRoot) {
        if (!newRoot.isDirectory() && !newRoot.mkdirs()) return false;
        File[] children = oldRoot.listFiles();
        if (children == null) return false;
        boolean complete = true;
        for (File child : children) {
            complete &= moveMediaTree(child, new File(newRoot, mediaName(child.getName())));
        }
        return (oldRoot.delete() || !oldRoot.exists()) && complete;
    }

    private static boolean moveMediaTree(File source, File destination) {
        if (!destination.exists()) return moveIfAbsent(source, destination);
        if (!source.isDirectory() || !destination.isDirectory()) return false;
        File[] children = source.listFiles();
        if (children == null) return false;
        boolean complete = true;
        for (File child : children) {
            complete &= moveMediaTree(child, new File(destination, child.getName()));
        }
        return complete && (source.delete() || !source.exists());
    }

    private static String mediaName(String oldName) {
        for (String type : MEDIA_TYPES) {
            if ((LEGACY_MEDIA + " " + type).equals(oldName)) return type;
        }
        return oldName;
    }

    /** Resolve a stored absolute media path only within Smart's own storage. */
    public static String resolveAttachmentPath(String path) {
        path = SmartStickerCache.resolveMigratedPath(path);
        if (path == null || !path.startsWith("/") || !path.contains("/Telegram/")) return path;
        Map<String, String> roots = mediaRoots;
        if (roots.isEmpty()) return path;
        // Normalize Android's common aliases and reject traversal before checking a destination.
        File old = new File(path);
        if (old.exists()) return path;
        String canonical;
        try {
            canonical = old.getCanonicalPath();
        } catch (IOException ignored) {
            return path;
        }
        for (Map.Entry<String, String> root : roots.entrySet()) {
            String legacyRoot;
            try {
                legacyRoot = new File(root.getKey()).getCanonicalPath() + "/";
            } catch (IOException ignored) {
                continue;
            }
            if (!canonical.startsWith(legacyRoot)) continue;
            String remainder = canonical.substring(legacyRoot.length());
            int slash = remainder.indexOf('/');
            String child = slash < 0 ? remainder : remainder.substring(0, slash);
            String suffix = slash < 0 ? "" : remainder.substring(slash);
            File updated = new File(root.getValue(), mediaName(child) + suffix);
            if (updated.isFile()) return updated.getPath();
        }
        return path;
    }

    static void migrateAttachmentPaths(Context context, SQLiteDatabase db, int account) {
        SharedPreferences marker = state(context);
        String completed = "attachment_paths_" + account;
        String stickerCacheCompleted = "sticker_cache_paths_" + account;
        boolean mediaPending = !marker.getBoolean(completed, false) && !mediaRoots.isEmpty();
        boolean stickerCachePending = !marker.getBoolean(stickerCacheCompleted, false);
        if (!mediaPending && !stickerCachePending) return;
        try {
            db.executeFast("SAVEPOINT smart_storage_v1").stepThis().dispose();
            try {
                if (mediaPending) {
                    rewriteTable(db, "paths", false, "%/Telegram/%");
                    rewriteTable(db, "paths_by_dialog_id", true, "%/Telegram/%");
                }
                if (stickerCachePending) {
                    for (String pattern : new String[] {"%.tgs", "%.tgs.enc"}) {
                        rewriteTable(db, "paths", false, pattern);
                        rewriteTable(db, "paths_by_dialog_id", true, pattern);
                    }
                }
                db.executeFast("RELEASE smart_storage_v1").stepThis().dispose();
            } catch (Exception e) {
                db.executeFast("ROLLBACK TO smart_storage_v1").stepThis().dispose();
                db.executeFast("RELEASE smart_storage_v1").stepThis().dispose();
                throw e;
            }
            if (mediaPending && marker.getBoolean("owned_media_complete", false)) {
                marker.edit().putBoolean(completed, true).apply();
            }
            if (stickerCachePending && SmartStickerCache.migrationComplete()) {
                marker.edit().putBoolean(stickerCacheCompleted, true).apply();
            }
        } catch (Exception e) {
            android.util.Log.w("SmartStorage", "Attachment migration will retry");
        }
    }

    private static void rewriteTable(SQLiteDatabase db, String table, boolean shield, String pattern) throws Exception {
        Map<String, String> updates = new LinkedHashMap<>();
        SQLiteCursor cursor = db.queryFinalized("SELECT DISTINCT path FROM " + table
                + " WHERE path LIKE ?", pattern);
        try {
            while (cursor.next()) {
                String oldPath = cursor.stringValue(0);
                String newPath = resolveAttachmentPath(oldPath);
                if (oldPath != null && !oldPath.equals(newPath)) {
                    if (shield) newPath = newPath.replace("'", "").replace("\"", "");
                    updates.put(oldPath, newPath);
                }
            }
        } finally {
            cursor.dispose();
        }
        SQLitePreparedStatement statement = db.executeFast("UPDATE OR IGNORE " + table
                + " SET path = ? WHERE path = ?");
        try {
            for (Map.Entry<String, String> entry : updates.entrySet()) {
                statement.requery();
                statement.bindString(1, entry.getValue());
                statement.bindString(2, entry.getKey());
                statement.step();
            }
        } finally {
            statement.dispose();
        }
    }

    static void migrateSharedMedia(Context context) {
        if (Build.VERSION.SDK_INT < 29 || state(context).getBoolean("shared_media_complete", false)) return;
        try {
            boolean complete = true;
            for (String volume : MediaStore.getExternalVolumeNames(context)) {
                complete &= moveSharedCollection(context, MediaStore.Images.Media.getContentUri(volume),
                        Environment.DIRECTORY_PICTURES);
                complete &= moveSharedCollection(context, MediaStore.Video.Media.getContentUri(volume),
                        Environment.DIRECTORY_MOVIES);
                complete &= moveSharedCollection(context, MediaStore.Audio.Media.getContentUri(volume),
                        Environment.DIRECTORY_MUSIC);
                complete &= moveSharedCollection(context, MediaStore.Downloads.getContentUri(volume),
                        Environment.DIRECTORY_DOWNLOADS);
            }
            if (complete) state(context).edit().putBoolean("shared_media_complete", true).apply();
            android.util.Log.i("SmartStorage", "Shared media layout v1 complete: " + complete);
        } catch (RuntimeException e) {
            android.util.Log.w("SmartStorage", "Shared media migration will retry");
        }
    }

    private static boolean moveSharedCollection(Context context, Uri collection, String folder) {
        ContentResolver resolver = context.getContentResolver();
        String oldPath = folder + "/" + LEGACY_MEDIA + "/";
        String newPath = folder + "/" + SmartStorage.MEDIA_FOLDER + "/";
        String filter = MediaStore.MediaColumns.RELATIVE_PATH + " = ? AND "
                + MediaStore.MediaColumns.OWNER_PACKAGE_NAME + " = ? AND "
                + MediaStore.MediaColumns.IS_PENDING + " = 0";
        String[] arguments = {oldPath, context.getPackageName()};
        List<Long> owned = new ArrayList<>();
        try (Cursor cursor = resolver.query(collection, new String[] {MediaStore.MediaColumns._ID},
                filter, arguments, null)) {
            if (cursor == null) return false;
            while (cursor.moveToNext()) owned.add(cursor.getLong(0));
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, newPath);
        boolean complete = true;
        for (long id : owned) {
            try {
                complete &= resolver.update(ContentUris.withAppendedId(collection, id),
                        values, filter, arguments) == 1;
            } catch (RuntimeException e) {
                complete = false;
            }
        }
        return complete;
    }

    static SharedPreferences state(Context context) {
        return context.getSharedPreferences(STATE, Context.MODE_PRIVATE);
    }
}
