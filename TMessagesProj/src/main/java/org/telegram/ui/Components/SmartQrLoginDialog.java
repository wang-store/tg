package org.telegram.ui.Components;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.Base64;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;


import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.util.HashMap;

/** Displays an explicit, ephemeral login QR. All RPCs use the account's existing transport. */
public final class SmartQrLoginDialog implements NotificationCenter.NotificationCenterDelegate {
    public interface Delegate {
        void onAuthorized(TLRPC.TL_auth_authorization authorization);
        void onPasswordRequired();
    }

    private static final int FLAGS = ConnectionsManager.RequestFlagWithoutLogin
            | ConnectionsManager.RequestFlagEnableUnauthorized
            | ConnectionsManager.RequestFlagFailOnServerErrors
            | ConnectionsManager.RequestFlagDoNotWaitFloodWait;
    private final Activity activity;
    private final int account;
    private final ConnectionsManager connections;
    private final Delegate delegate;
    private final Dialog dialog;
    private final ImageView image;
    private final TextView status;
    private final Button retry;
    private Bitmap bitmap;
    private boolean closed;
    private boolean busy;
    private boolean updatePending;
    private int requestId;
    private int generation;
    private int expires;
    private int migrationHops;
    private int targetDc = ConnectionsManager.DEFAULT_DATACENTER_ID;
    private Runnable timeout;
    private Runnable retryTask;
    private final Runnable countdown = new Runnable() {
        @Override public void run() {
            if (closed) return;
            int remaining = expires - connections.getCurrentTime();
            if (remaining <= 0) {
                clearQr();
                if (!busy) exportToken();
            } else {
                status.setText(status.getContext().getString(R.string.SmartQrExpires, remaining));
                AndroidUtilities.runOnUIThread(this, 1000);
            }
        }
    };

    public SmartQrLoginDialog(Activity activity, int account, Delegate delegate) {
        this.activity = activity;
        this.account = account;
        this.delegate = delegate;
        connections = ConnectionsManager.getInstance(account);
        dialog = new Dialog(activity, android.R.style.Theme_Material_Dialog_NoActionBar);
        dialog.setOwnerActivity(activity);
        Context context = dialog.getContext();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(dp(24), dp(24), dp(24), dp(16));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xff1c1c1e);
        background.setCornerRadius(dp(20));
        layout.setBackground(background);
        TextView title = new TextView(context);
        title.setText(R.string.SmartQrLogin);
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView instructions = new TextView(context);
        instructions.setText(R.string.SmartQrInstructions);
        instructions.setTextColor(0xffccccd0);
        instructions.setTextSize(14);
        instructions.setGravity(Gravity.CENTER);
        instructions.setPadding(0, dp(12), 0, dp(18));
        layout.addView(instructions, new LinearLayout.LayoutParams(-1, -2));
        image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(context.getString(R.string.SmartQrLogin));
        image.setBackgroundColor(Color.WHITE);
        image.setPadding(dp(8), dp(8), dp(8), dp(8));
        layout.addView(image, new LinearLayout.LayoutParams(dp(224), dp(224)));
        status = new TextView(context);
        status.setTextColor(0xffccccd0);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(14), 0, dp(8));
        layout.addView(status, new LinearLayout.LayoutParams(-1, -2));
        retry = new Button(context);
        retry.setText(R.string.SmartQrRefresh);
        retry.setOnClickListener(v -> exportToken());
        layout.addView(retry, new LinearLayout.LayoutParams(-1, dp(48)));
        Button cancel = new Button(context);
        cancel.setText(LocaleController.getString(R.string.Cancel));
        cancel.setOnClickListener(v -> close());
        layout.addView(cancel, new LinearLayout.LayoutParams(-1, dp(48)));
        ScrollView scroll = new ScrollView(context);
        scroll.addView(layout);
        dialog.setContentView(scroll);
        dialog.setOnDismissListener(d -> release());
    }

    public void show() {
        if (activity.isFinishing() || activity.isDestroyed()) {
            release();
            return;
        }
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(Math.min(dp(360), AndroidUtilities.displaySize.x - dp(24)), WindowManager.LayoutParams.WRAP_CONTENT);
        }
        NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.loginTokenUpdated);
        exportToken();
    }

    private static int dp(int value) { return AndroidUtilities.dp(value); }

    private void exportToken() {
        if (closed || busy) return;
        AndroidUtilities.cancelRunOnUIThread(retryTask);
        migrationHops = 0;
        TLRPC.TL_auth_exportLoginToken request = new TLRPC.TL_auth_exportLoginToken();
        request.api_id = BuildVars.APP_ID;
        request.api_hash = BuildVars.APP_HASH;
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            UserConfig config = UserConfig.getInstance(i);
            if (config.isClientActivated()) request.except_ids.add(config.getClientUserId());
        }
        send(request);
    }

    private void send(TLObject request) {
        if (closed) return;
        busy = true;
        retry.setEnabled(false);
        if (bitmap == null) status.setText(R.string.SmartQrConnecting);
        final int epoch = ++generation;
        requestId = connections.sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (closed || epoch != generation) return;
            AndroidUtilities.cancelRunOnUIThread(timeout);
            requestId = 0;
            busy = false;
            retry.setEnabled(true);
            if (error != null) {
                handleError(error);
            } else if (response instanceof TLRPC.TL_auth_loginTokenMigrateTo) {
                TLRPC.TL_auth_loginTokenMigrateTo migrate = (TLRPC.TL_auth_loginTokenMigrateTo) response;
                if (++migrationHops > 3 || migrate.dc_id <= 0) { showRetry(5); return; }
                targetDc = migrate.dc_id;
                TLRPC.TL_auth_importLoginToken imported = new TLRPC.TL_auth_importLoginToken();
                imported.token = migrate.token;
                send(imported);
            } else if (response instanceof TLRPC.TL_auth_loginTokenSuccess) {
                TLRPC.auth_Authorization auth = ((TLRPC.TL_auth_loginTokenSuccess) response).authorization;
                if (!(auth instanceof TLRPC.TL_auth_authorization)) { showRetry(5); return; }
                if (targetDc != ConnectionsManager.DEFAULT_DATACENTER_ID) connections.setDefaultDatacenterId(targetDc);
                close();
                delegate.onAuthorized((TLRPC.TL_auth_authorization) auth);
            } else if (response instanceof TLRPC.TL_auth_loginToken) {
                render((TLRPC.TL_auth_loginToken) response);
                if (updatePending) { updatePending = false; exportToken(); }
            } else {
                showRetry(5);
            }
        }), null, null, FLAGS, targetDc, ConnectionsManager.ConnectionTypeGeneric, true);
        timeout = () -> {
            if (closed || epoch != generation) return;
            ++generation;
            if (requestId != 0) connections.cancelRequest(requestId, true);
            requestId = 0;
            busy = false;
            showRetry(5);
        };
        AndroidUtilities.runOnUIThread(timeout, 30000);
    }

    private void handleError(TLRPC.TL_error error) {
        if ("SESSION_PASSWORD_NEEDED".equals(error.text)) {
            if (targetDc != ConnectionsManager.DEFAULT_DATACENTER_ID) connections.setDefaultDatacenterId(targetDc);
            close();
            delegate.onPasswordRequired();
            return;
        }
        if ("API_ID_INVALID".equals(error.text) || "API_ID_PUBLISHED_FLOOD".equals(error.text)) {
            clearQr();
            status.setText(R.string.SmartQrApiError);
            retry.setEnabled(true);
        } else if (error.text != null && error.text.startsWith("FLOOD_WAIT_")) {
            int seconds = 60;
            try { seconds = Math.max(1, Math.min(86400, Integer.parseInt(error.text.substring(11)))); } catch (NumberFormatException ignored) { }
            showRetry(seconds);
        } else if (error.text != null && (error.text.startsWith("AUTH_TOKEN_EXPIRED") || error.text.startsWith("AUTH_TOKEN_INVALID"))) {
            clearQr();
            showRetry(1);
        } else {
            // Never log the request, token, API hash, or arbitrary authentication error text.
            showRetry(5);
        }
    }

    private void render(TLRPC.TL_auth_loginToken token) {
        clearQr();
        expires = token.expires;
        if (token.token == null || token.token.length == 0 || expires <= connections.getCurrentTime()) { showRetry(1); return; }
        try {
            String uri = "tg://login?token=" + Base64.encodeToString(token.token, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            HashMap<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 4);
            BitMatrix matrix = new MultiFormatWriter().encode(uri, BarcodeFormat.QR_CODE, 768, 768, hints);
            int[] pixels = new int[768 * 768];
            for (int y = 0; y < 768; y++) for (int x = 0; x < 768; x++) pixels[y * 768 + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
            bitmap = Bitmap.createBitmap(pixels, 768, 768, Bitmap.Config.ARGB_8888);
            image.setImageBitmap(bitmap);
            countdown.run();
        } catch (Exception ignored) {
            showRetry(5);
        }
    }

    private void showRetry(int seconds) {
        clearQr();
        retry.setEnabled(false);
        status.setText(status.getContext().getString(R.string.SmartQrRetry, seconds));
        AndroidUtilities.cancelRunOnUIThread(retryTask);
        retryTask = () -> { if (!closed) { retry.setEnabled(true); exportToken(); } };
        AndroidUtilities.runOnUIThread(retryTask, seconds * 1000L);
    }

    private void clearQr() {
        AndroidUtilities.cancelRunOnUIThread(countdown);
        image.setImageDrawable(null);
        if (bitmap != null) { bitmap.recycle(); bitmap = null; }
        expires = 0;
    }

    @Override public void didReceivedNotification(int id, int currentAccount, Object... args) {
        if (id == NotificationCenter.loginTokenUpdated && currentAccount == account && !closed) {
            if (busy) updatePending = true;
            else exportToken();
        }
    }

    public void close() {
        try { dialog.dismiss(); } finally { release(); }
    }

    private void release() {
        if (closed) return;
        closed = true;
        ++generation;
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.loginTokenUpdated);
        AndroidUtilities.cancelRunOnUIThread(timeout);
        AndroidUtilities.cancelRunOnUIThread(retryTask);
        if (requestId != 0) connections.cancelRequest(requestId, true);
        requestId = 0;
        clearQr();
    }
}
