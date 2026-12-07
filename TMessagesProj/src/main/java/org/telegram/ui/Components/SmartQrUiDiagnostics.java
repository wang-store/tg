package org.telegram.ui.Components;

/** Deliberately excludes exception messages and request contents from diagnostics. */
public final class SmartQrUiDiagnostics {
    private SmartQrUiDiagnostics() { }

    public static String describe(Throwable error) {
        StringBuilder result = new StringBuilder("SMART_QR_UI_R3\n");
        for (int cause = 0; error != null && cause < 4; cause++, error = error.getCause()) {
            result.append(error.getClass().getName()).append('\n');
            StackTraceElement[] frames = error.getStackTrace();
            for (int i = 0; i < Math.min(24, frames.length); i++) {
                result.append("  at ").append(frames[i]).append('\n');
            }
        }
        return result.toString();
    }
}
