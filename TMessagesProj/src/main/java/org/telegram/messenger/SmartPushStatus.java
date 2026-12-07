package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.core.app.NotificationManagerCompat;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.firebase.FirebaseOptions;

import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.text.DateFormat;
import java.util.Date;

/** Push health only: never displays or exports tokens, payloads, API keys, or account IDs. */
public final class SmartPushStatus {
    private SmartPushStatus() { }

    public static boolean isConfigured() {
        try {
            FirebaseOptions options = FirebaseOptions.fromResource(ApplicationLoader.applicationContext);
            return options != null && !TextUtils.isEmpty(options.getApplicationId())
                    && !TextUtils.isEmpty(options.getApiKey()) && !TextUtils.isEmpty(options.getGcmSenderId());
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static String safeFailure(Throwable error) {
        for (int i = 0; error != null && i < 4; i++, error = error.getCause()) {
            String text = error.getMessage();
            if (text == null) continue;
            for (String code : new String[]{"SERVICE_NOT_AVAILABLE", "AUTHENTICATION_FAILED", "FIS_AUTH_ERROR", "BAD_CONFIG", "TOO_MANY_REQUESTS", "TOO_MANY_REGISTRATIONS"}) {
                if (text.contains(code)) return "__FCM_FAILED_" + code + "__";
            }
        }
        return "__FCM_FAILED__";
    }

    public static String safeNotificationFailure(Throwable error) {
        if (error instanceof android.content.res.Resources.NotFoundException) return "ICON_RESOURCE_ERROR";
        if (error instanceof SecurityException) return "NOTIFICATION_SECURITY_ERROR";
        if (error instanceof IllegalArgumentException) return "INVALID_NOTIFICATION";
        return "NOTIFICATION_RUNTIME_ERROR";
    }

    /** Records only a fixed result code; SUBMITTED does not imply visible delivery. */
    public static void postNotification(NotificationManagerCompat manager, int id, android.app.Notification notification) {
        String result;
        try {
            manager.notify(id, notification);
            result = "SUBMITTED";
            try {
                if (!manager.areNotificationsEnabled()) {
                    result = "APP_NOTIFICATIONS_BLOCKED";
                } else if (android.os.Build.VERSION.SDK_INT >= 26) {
                    android.app.NotificationChannel channel = manager.getNotificationChannel(notification.getChannelId());
                    if (channel == null) result = "CHANNEL_MISSING";
                    else if (channel.getImportance() == android.app.NotificationManager.IMPORTANCE_NONE) result = "CHANNEL_BLOCKED";
                }
            } catch (RuntimeException ignored) { }
        } catch (RuntimeException error) {
            recordNotificationResult(safeNotificationFailure(error));
            throw error;
        }
        recordNotificationResult(result);
    }

    private static void recordNotificationResult(String result) {
        preferences().edit().putString("notificationResult", result)
                .putLong("notificationTime", System.currentTimeMillis()).apply();
    }

    private static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("smartPushHealth", Context.MODE_PRIVATE);
    }

    public static void recordSignal() {
        preferences().edit().putLong("lastSignal", System.currentTimeMillis()).apply();
    }

    public static void recordRegistration(int account, boolean success, String error) {
        String code = success ? "OK" : "SERVER_ERROR";
        if (!success && error != null) {
            for (String known : new String[]{"TOKEN_INVALID", "PUSH_TOKEN_INVALID", "PUSH_APP_INVALID", "AUTH_KEY_UNREGISTERED", "SESSION_REVOKED"}) {
                if (known.equals(error)) { code = known; break; }
            }
            if (error.startsWith("FLOOD_WAIT_")) code = "FLOOD_WAIT";
        }
        preferences().edit().putString("registration_" + account, code).apply();
    }

    private static String string(int id) {
        String value = LocaleController.getString(id);
        if (value == null || value.startsWith("LOC_ERR")) {
            return ApplicationLoader.applicationContext.getString(id);
        }
        return value;
    }
    private static String yesNo(boolean value) { return string(value ? R.string.SmartPushYes : R.string.SmartPushNo); }

    public static void show(BaseFragment fragment) {
        android.app.Activity activity = fragment.getParentActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        boolean google;
        try { google = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity) == ConnectionResult.SUCCESS; }
        catch (RuntimeException ignored) { google = false; }
        boolean token = SharedConfig.pushType == PushListenerController.PUSH_TYPE_FIREBASE && !TextUtils.isEmpty(SharedConfig.pushString);
        UserConfig user = UserConfig.getInstance(fragment.getCurrentAccount());
        boolean registered = token && user.isClientActivated() && user.registeredForPush;
        String result = preferences().getString("registration_" + fragment.getCurrentAccount(), "PENDING");
        long last = preferences().getLong("lastSignal", 0);
        StringBuilder text = new StringBuilder();
        text.append(string(R.string.SmartPushConfiguration)).append(": ").append(yesNo(isConfigured()));
        text.append("\n").append(string(R.string.SmartPushGoogleServices)).append(": ").append(yesNo(google));
        text.append("\n").append(string(R.string.SmartPushNotificationPermission)).append(": ").append(yesNo(NotificationManagerCompat.from(activity).areNotificationsEnabled()));
        text.append("\n").append(string(R.string.SmartPushToken)).append(": ").append(yesNo(token));
        text.append("\n").append(string(R.string.SmartPushDeviceRegistration)).append(": ").append(yesNo(registered));
        if (!registered) text.append(" (").append(result).append(")");
        if (!token) {
            String status = SharedConfig.pushStringStatus;
            // Only our fixed status codes are shown; never expose a token or SDK exception text.
            if (status != null && status.matches("__(FCM|FIREBASE|NO_GOOGLE_PLAY_SERVICES)[A-Z_]*__")) text.append("\n").append(status);
        }
        text.append("\n").append(string(R.string.SmartPushLastSignal)).append(": ")
                .append(last == 0 ? string(R.string.SmartPushNoSignal) : DateFormat.getDateTimeInstance().format(new Date(last)));
        String notificationResult = preferences().getString("notificationResult", "NO_ATTEMPT");
        long notificationTime = preferences().getLong("notificationTime", 0);
        if (notificationResult != null && notificationResult.matches("[A-Z_]+")) {
            text.append("\n").append(string(R.string.SmartPushLastNotification)).append(": ").append(notificationResult);
            if (notificationTime != 0) text.append(" (").append(DateFormat.getDateTimeInstance().format(new Date(notificationTime))).append(")");
        }
        text.append("\n\n").append(string(R.string.SmartPushDeliveryNote));
        fragment.showDialog(new AlertDialog.Builder(activity)
                .setTitle(string(R.string.SmartPushStatusTitle)).setMessage(text)
                .setPositiveButton(string(R.string.SmartPushRetry), (dialog, which) -> ApplicationLoader.getPushProvider().onRequestPushToken())
                .setNegativeButton(string(R.string.Close), null).create());
    }
}
