package kg.aiu.smartjars.service;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import androidx.core.app.NotificationCompat;

import java.util.Locale;

public class QrNotificationHelper {

    public static final String CHANNEL_ID = "qr_categorization_channel";
    public static final String EXTRA_TX_ID = "extra_tx_id";
    public static final String EXTRA_CATEGORY = "extra_category";
    public static final String EXTRA_AMOUNT = "extra_amount";
    public static final String EXTRA_NOTIF_ID = "extra_notif_id";
    public static final String EXTRA_TEXT = "extra_text";

    public static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "QR Payment Categorization",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Быстрый выбор категории для QR-переводов");
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    public static void showQrPrompt(Context context, String txId, double amount, String sanitizedText) {
        createChannel(context);

        int notifId = (int) (System.currentTimeMillis() % 100000);

        PendingIntent foodIntent = createActionIntent(context, notifId, txId, amount, sanitizedText, "🍔 Food", 1);
        PendingIntent billsIntent = createActionIntent(context, notifId, txId, amount, sanitizedText, "🧾 Bills & Tax", 2);
        PendingIntent savingsIntent = createActionIntent(context, notifId, txId, amount, sanitizedText, "💰 Savings", 3);

        String title = String.format(Locale.US, "QR-оплата: %.0f KGS — куда записать?", amount);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(sanitizedText)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .addAction(0, "🍔 Food", foodIntent)
                .addAction(0, "🧾 Bills", billsIntent)
                .addAction(0, "💰 Savings", savingsIntent);

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(notifId, builder.build());
        }
    }

    private static PendingIntent createActionIntent(Context context, int notifId, String txId,
                                                    double amount, String sanitizedText,
                                                    String category, int requestCodeOffset) {
        Intent intent = new Intent(context, QrCategoryReceiver.class);
        intent.putExtra(EXTRA_NOTIF_ID, notifId);
        intent.putExtra(EXTRA_TX_ID, txId);
        intent.putExtra(EXTRA_AMOUNT, amount);
        intent.putExtra(EXTRA_TEXT, sanitizedText);
        intent.putExtra(EXTRA_CATEGORY, category);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, notifId + requestCodeOffset, intent, flags);
    }
}