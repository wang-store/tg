package org.telegram.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.R;

import java.util.concurrent.ThreadLocalRandom;

public final class SmartWelcomeActivity extends Activity {
    private final SmartEntryTapCounter taps = new SmartEntryTapCounter();
    private boolean entering;
    private long loadingUntil;
    private ProgressBar loading;
    private TextView connectionError;
    private final Runnable showConnectionError = () -> {
        loading.setVisibility(View.INVISIBLE);
        connectionError.setVisibility(View.VISIBLE);
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            Intent pending = state.getParcelable("smart.pending.entry");
            if (pending != null) setIntent(pending);
        }
        if (SmartEntrySession.isEntered()) {
            enterTelegram();
            return;
        }
        getWindow().setStatusBarColor(0xff101114);
        getWindow().setNavigationBarColor(0xff101114);
        getWindow().getDecorView().setSystemUiVisibility(0);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff101114);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff101114);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(32), dp(48), dp(32), dp(48));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.smart_logo);
        logo.setContentDescription(getString(R.string.AppName));
        content.addView(logo, new LinearLayout.LayoutParams(dp(120), dp(120)));
        TextView title = new TextView(this);
        title.setText(R.string.AppName);
        title.setTextSize(32);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.topMargin = dp(20);
        content.addView(title, titleParams);

        FrameLayout status = new FrameLayout(this);
        // Reserve the previous two text rows so the centered logo and title keep their positions.
        LinearLayout spacing = new LinearLayout(this);
        spacing.setOrientation(LinearLayout.VERTICAL);
        spacing.setVisibility(View.INVISIBLE);
        spacing.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        TextView firstRow = messageView();
        firstRow.setText(R.string.SmartRegionUnavailable);
        firstRow.setPadding(0, dp(20), 0, dp(16));
        spacing.addView(firstRow, new LinearLayout.LayoutParams(-1, -2));
        TextView secondRow = messageView();
        secondRow.setText(R.string.SmartContactAssistance);
        spacing.addView(secondRow, new LinearLayout.LayoutParams(-1, -2));
        status.addView(spacing, new FrameLayout.LayoutParams(-1, -2));
        loading = new ProgressBar(this);
        loading.setIndeterminate(true);
        loading.setIndeterminateTintList(ColorStateList.valueOf(0xffa88cf4));
        loading.setContentDescription(getString(R.string.SmartConnectionLoading));
        status.addView(loading, new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER));
        connectionError = messageView();
        connectionError.setText(R.string.SmartNodeUnavailable);
        connectionError.setVisibility(View.INVISIBLE);
        status.addView(connectionError, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        content.addView(status, new LinearLayout.LayoutParams(-1, -2));

        TextView footer = messageView();
        footer.setTextSize(12);
        footer.setPadding(dp(16), dp(6), dp(16), dp(6));
        String message = getString(R.string.SmartCopyright);
        SpannableString text = new SpannableString(message);
        int start = message.indexOf("All");
        text.setSpan(new ClickableSpan() {
            @Override public void onClick(View view) {
                if (taps.tap(SystemClock.elapsedRealtime())) enterTelegram();
            }
            @Override public void updateDrawState(TextPaint paint) {
                paint.setColor(footer.getCurrentTextColor());
                paint.setUnderlineText(false);
                paint.bgColor = Color.TRANSPARENT;
            }
        }, start, start + 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        footer.setText(text);
        footer.setHighlightColor(Color.TRANSPARENT);
        footer.setMovementMethod(new LinkMovementMethod() {
            @Override public boolean onTouchEvent(TextView widget, Spannable buffer, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    Layout layout = widget.getLayout();
                    if (layout == null) {
                        taps.reset();
                    } else {
                        int x = (int) event.getX() - widget.getTotalPaddingLeft() + widget.getScrollX();
                        int y = (int) event.getY() - widget.getTotalPaddingTop() + widget.getScrollY();
                        int line = layout.getLineForVertical(y);
                        int offset = layout.getOffsetForHorizontal(line, x);
                        if (buffer.getSpans(offset, offset, ClickableSpan.class).length == 0) taps.reset();
                    }
                }
                return super.onTouchEvent(widget, buffer, event);
            }
        });
        status.setOnTouchListener((view, event) -> { taps.reset(); return false; });
        title.setOnTouchListener((view, event) -> { taps.reset(); return false; });
        logo.setOnTouchListener((view, event) -> { taps.reset(); return false; });
        scroll.addView(content, new ScrollView.LayoutParams(-1, -1));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        root.addView(footer, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        root.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                footer.setTranslationY(root.getHeight() * 14f / 16f - footer.getTop() - footer.getHeight() / 2f));
        setContentView(root);

        long now = SystemClock.uptimeMillis();
        loadingUntil = state != null && state.containsKey("smart.loading.until")
                ? state.getLong("smart.loading.until") : now + ThreadLocalRandom.current().nextInt(5000, 10001);
        if (loadingUntil <= now) {
            showConnectionError.run();
        } else {
            loading.postDelayed(showConnectionError, loadingUntil - now);
        }
    }

    private TextView messageView() {
        TextView view = new TextView(this);
        view.setTextColor(0xffaeb2bc);
        view.setTextSize(16);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private void enterTelegram() {
        if (entering) return;
        entering = true;
        SmartEntrySession.enter();
        Intent next = getIntent() == null ? new Intent(Intent.ACTION_MAIN) : new Intent(getIntent());
        next.setSelector(null);
        next.setClass(this, SmartTelegramActivity.class);
        next.setPackage(getPackageName());
        next.setFlags((next.getFlags() & ~(Intent.FLAG_ACTIVITY_NEW_DOCUMENT
                | Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS))
                | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(next);
        finishAndRemoveTask();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // A repeated launcher tap must not discard a waiting notification destination.
        if (!Intent.ACTION_MAIN.equals(intent.getAction()) || getIntent() == null
                || Intent.ACTION_MAIN.equals(getIntent().getAction())) setIntent(intent);
        taps.reset();
        if (SmartEntrySession.isEntered()) enterTelegram();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putParcelable("smart.pending.entry", getIntent());
        state.putLong("smart.loading.until", loadingUntil);
        super.onSaveInstanceState(state);
    }

    @Override protected void onPause() {
        taps.reset();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (loading != null) loading.removeCallbacks(showConnectionError);
        super.onDestroy();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
