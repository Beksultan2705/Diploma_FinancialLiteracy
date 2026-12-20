package kg.aiu.smartjars.service;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

public class QrCategoryReceiver extends BroadcastReceiver {

    private static final String TAG = "QrCategoryReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        int notifId = intent.getIntExtra(QrNotificationHelper.EXTRA_NOTIF_ID, -1);
        String txId = intent.getStringExtra(QrNotificationHelper.EXTRA_TX_ID);
        String selectedCategory = intent.getStringExtra(QrNotificationHelper.EXTRA_CATEGORY);
        String sanitizedText = intent.getStringExtra(QrNotificationHelper.EXTRA_TEXT);
        double amount = intent.getDoubleExtra(QrNotificationHelper.EXTRA_AMOUNT, 0.0);

        // 1. Сразу закрываем интерактивное уведомление в шторке
        if (notifId != -1) {
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.cancel(notifId);
            }
        }

        if (selectedCategory == null) return;

        // 2. Запоминаем правило для этого мерчанта на 60 дней (Merchant Learning)
        if (sanitizedText != null && !sanitizedText.isEmpty()) {
            MerchantRuleManager.learnRule(context, sanitizedText, "", selectedCategory);
        }

        // 3. Обновляем категорию транзакции напрямую в SharedPreferences
        try {
            SharedPreferences prefs = context.getSharedPreferences("smart_jars_prefs", Context.MODE_PRIVATE);
            JSONArray history = new JSONArray(prefs.getString("transactions_json", "[]"));

            for (int i = 0; i < history.length(); i++) {
                JSONObject obj = history.getJSONObject(i);
                String itemTxId = obj.optString("tx_id", "");

                boolean matchById = (txId != null && !txId.isEmpty() && txId.equals(itemTxId));
                boolean matchFallback = itemTxId.isEmpty()
                        && "💸 Transfers & QR".equals(obj.optString("category"))
                        && Math.abs(obj.optDouble("amount", 0.0) - amount) < 0.01;

                if (matchById || matchFallback) {
                    obj.put("category", selectedCategory);
                    break;
                }
            }

            prefs.edit().putString("transactions_json", history.toString()).apply();

            Intent refreshIntent = new Intent(BankNotificationListener.ACTION_TRANSACTION_CAPTURED);
            refreshIntent.setPackage(context.getPackageName());
            context.sendBroadcast(refreshIntent);

        } catch (Exception e) {
            Log.e(TAG, "Failed to update QR category", e);
        }

        Toast.makeText(context, "Записано в «" + selectedCategory + "» (" + (int) amount + " KGS)", Toast.LENGTH_SHORT).show();
    }
}