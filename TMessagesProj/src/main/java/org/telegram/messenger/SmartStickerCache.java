package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** On-disk paths for downloaded animation caches. Transfer keys still use the original name. */
final class SmartStickerCache {
    private static final String COMPLETED_DIRS = "sticker_cache_dirs_v1";
    private static final String[] LEGACY_SUFFIXES = {".tgs", ".tgs.enc", ".tgs.enc.key"};
    private static final Pattern GENERATED_STEM = Pattern.compile("(?:-?[0-9]+_-?[0-9]+|[0-9a-fA-F]{32})");
    private static volatile Set<File> cacheDirs = new HashSet<>();
    private static volatile boolean migrationComplete;

    private SmartStickerCache() {}

    static String name(String logicalName) {
        for (String suffix : LEGACY_SUFFIXES) {
            int start = logicalName.length() - suffix.length();
            if (start >= 0 && logicalName.regionMatches(true, start, suffix, 0, suffix.length())) {
                return logicalName.substring(0, start) + ".gs" + logicalName.substring(start + 4);
            }
        }
        return logicalName;
    }

    static File find(File directory, String logicalName) {
        File current = new File(directory, name(logicalName));
        if (current.getName().equals(logicalName) || current.exists()) {
            return current;
        }
        File legacy = new File(directory, logicalName);
        return legacy.isFile() ? legacy : current;
    }

    static File encryptionKey(File directory, String encryptedName) {
        String keyName = encryptedName + ".key";
        File key = new File(directory, keyName);
        if (key.isFile()) return key;
        if (keyName.endsWith(".gs.enc.key")) {
            String legacyName = keyName.substring(0, keyName.length() - ".gs.enc.key".length()) + ".tgs.enc.key";
            File legacy = new File(directory, legacyName);
            return legacy.isFile() ? legacy : key;
        }
        return find(directory, keyName);
    }

    // SMART_STICKER_CACHE_MIGRATION_V1. At startup, before cache readers or writers are scheduled.
    static void migrate(Context context) {
        File internal = canonical(context.getCacheDir());
        Set<File> dirs = new HashSet<>();
        dirs.add(internal);
        for (File external : context.getExternalCacheDirs()) {
            if (external != null) dirs.add(canonical(external));
        }
        cacheDirs = dirs;
        SharedPreferences state = SmartStorageMigration.state(context);
        Set<String> previous = state.getStringSet(COMPLETED_DIRS, Collections.emptySet());
        Set<String> completed = new HashSet<>(previous);
        // Migrate keys before their payloads. Check each cache volume once so a removable
        // volume that was offline during upgrade can still be migrated when it returns.
        boolean keysReady = completed.contains(internal.getPath())
                || migrateFiles(internal, internal, true);
        for (File directory : dirs) {
            if (!completed.contains(directory.getPath()) && directory.isDirectory()
                    && migrateFiles(directory, internal, false) && keysReady) {
                completed.add(directory.getPath());
            }
        }
        migrationComplete = keysReady;
        for (File directory : dirs) {
            migrationComplete &= completed.contains(directory.getPath());
        }
        if (!completed.equals(previous)) {
            state.edit().putStringSet(COMPLETED_DIRS, completed).apply();
        }
        if (!completed.equals(previous) || !migrationComplete) {
            Log.i("SmartStorage", "Sticker cache suffix migration complete: " + migrationComplete);
        }
    }

    private static boolean migrateFiles(File directory, File internal, boolean keys) {
        File[] entries = directory.listFiles();
        if (entries == null) return !directory.exists();
        boolean complete = true;
        for (File entry : entries) {
            String legacy = entry.getName();
            String current = name(legacy);
            boolean key = legacy.endsWith(".key");
            if (key != keys || current.equals(legacy) || !generatedName(legacy) || !entry.isFile()) {
                continue;
            }
            if (!key && legacy.endsWith(".enc") && new File(internal, legacy + ".key").exists()) {
                complete = false;
                continue;
            }
            File destination = new File(directory, current);
            if (destination.exists() || !entry.renameTo(destination)) {
                complete = false;
            }
        }
        return complete;
    }

    static boolean migrationComplete() {
        return migrationComplete;
    }

    static String resolveMigratedPath(String path) {
        if (path == null || !path.startsWith("/")) return path;
        File old = new File(path);
        String diskName = name(old.getName());
        if (diskName.equals(old.getName()) || !generatedName(old.getName()) || old.exists()) return path;
        if (!cacheDirs.contains(canonical(old.getParentFile()))) return path;
        File current = new File(old.getParentFile(), diskName);
        return current.isFile() ? current.getPath() : path;
    }

    static boolean isAnimationFile(File file) {
        return file.getParentFile() != null && file.getName().toLowerCase(Locale.ROOT).endsWith(".gs")
                && generatedName(file.getName()) && cacheDirs.contains(canonical(file.getParentFile()));
    }

    private static boolean generatedName(String name) {
        int dot = name.indexOf('.');
        return dot > 0 && GENERATED_STEM.matcher(name.substring(0, dot)).matches();
    }

    private static File canonical(File directory) {
        try {
            return directory.getCanonicalFile();
        } catch (IOException ignored) {
            return directory.getAbsoluteFile();
        }
    }
}
