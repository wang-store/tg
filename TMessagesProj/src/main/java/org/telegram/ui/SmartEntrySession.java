package org.telegram.ui;

/** In-memory UI session; background push startup never opens the entry page. */
final class SmartEntrySession {
    private static boolean entered;
    private static int activities;
    static boolean isEntered() { return entered; }
    static void enter() { entered = true; }
    static void activityCreated() { activities++; }
    static void activityDestroyed(boolean changingConfiguration) {
        if (activities > 0) activities--;
        if (activities == 0 && !changingConfiguration) entered = false;
    }
}
