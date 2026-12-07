package org.telegram.ui;

/** Counts consecutive taps using monotonic time; a gap over one second starts again. */
public final class SmartEntryTapCounter {
    private long lastTap = -1;
    private int taps;

    public boolean tap(long elapsedMillis) {
        if (lastTap < 0 || elapsedMillis < lastTap || elapsedMillis - lastTap > 1000) {
            taps = 0;
        }
        lastTap = elapsedMillis;
        if (++taps == 3) {
            reset();
            return true;
        }
        return false;
    }

    public void reset() {
        taps = 0;
        lastTap = -1;
    }
}
