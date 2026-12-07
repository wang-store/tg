package org.telegram.ui;

import android.content.Intent;
import android.os.Bundle;

/** Internal Telegram screen. All public entry components resolve to SmartWelcomeActivity. */
public final class SmartTelegramActivity extends LaunchActivity {
    private boolean sessionActivity;

    @Override protected void onCreate(Bundle state) {
        boolean needsEntry = !SmartEntrySession.isEntered();
        Intent original = needsEntry ? new Intent(getIntent()) : null;
        super.onCreate(state);
        if (needsEntry) {
            // Android may restore the internal task directly after killing its process.
            // Redirect before this activity draws; retain the original notification/deep link.
            Intent entry = new Intent(original);
            entry.setSelector(null);
            entry.setClass(this, SmartWelcomeActivity.class);
            entry.setPackage(getPackageName());
            entry.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(entry);
            finish();
            return;
        }
        SmartEntrySession.activityCreated();
        sessionActivity = true;
    }

    @Override protected void onDestroy() {
        if (sessionActivity) SmartEntrySession.activityDestroyed(isChangingConfigurations());
        super.onDestroy();
    }
}
