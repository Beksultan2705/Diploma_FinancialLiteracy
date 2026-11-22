package kg.aiu.smartjars.service;

import android.app.Notification;
import android.content.ComponentName;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import kg.aiu.smartjars.service.PiiSanitizer;

public class BankNotificationListener extends NotificationListenerService {

    private static final String TAG = "SmartJarsListener";

    private static final Set<String> SUPPORTED_BANK_PACKAGES = new HashSet<>(Arrays.asList(
            "kg.mbank.mobile",
            "kg.optimabank.mobile",
            "kg.cbk.mobile",
            "kg.demirbank.mobile",
            "kg.o.money",
            "kg.megapay.app",
            "kg.elsom.wallet"
    ));

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        Log.i(TAG, "NotificationListenerService successfully connected to the system.");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;

        String packageName = sbn.getPackageName();

        if (!SUPPORTED_BANK_PACKAGES.contains(packageName)) {
            return;
        }

        Notification notification = sbn.getNotification();
        if (notification == null || notification.extras == null) {
            return;
        }

        Bundle extras = notification.extras;
        CharSequence titleSeq = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence textSeq = extras.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence bigTextSeq = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);

        String rawText = (bigTextSeq != null && bigTextSeq.length() > 0)
                ? bigTextSeq.toString()
                : (textSeq != null ? textSeq.toString() : "");

        if (rawText.isEmpty()) return;

        if (!PiiSanitizer.isFinancialTransaction(rawText)) {
            Log.d(TAG, "Notification from " + packageName + " ignored (non-transactional).");
            return;
        }

        String sanitizedText = PiiSanitizer.sanitize(rawText);
        long timestamp = sbn.getPostTime();

        try {
            JSONObject payload = new JSONObject();
            payload.put("package_name", packageName);
            payload.put("title", titleSeq != null ? titleSeq.toString() : "");
            payload.put("sanitized_text", sanitizedText);
            payload.put("timestamp", timestamp);

            Log.i(TAG, "Sanitized payload ready: " + payload.toString());

        } catch (JSONException e) {
            Log.e(TAG, "Failed to construct JSON payload", e);
        }
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        Log.w(TAG, "Service disconnected by system. Requesting rebind...");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            requestRebind(new ComponentName(this, BankNotificationListener.class));
        }
    }
}