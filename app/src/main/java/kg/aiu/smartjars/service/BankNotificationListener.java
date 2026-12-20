package kg.aiu.smartjars.service;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BankNotificationListener extends NotificationListenerService {

    private static final String TAG = "SmartJarsListener";
    public static final String ACTION_TRANSACTION_CAPTURED = "kg.aiu.smartjars.TRANSACTION_CAPTURED";
    public static final String EXTRA_PAYLOAD = "extra_payload";

    private static final Pattern AMOUNT_PATTERN = Pattern.compile(
            "(\\d[\\d\\s]*(?:[.,]\\d+)?)\\s*(?:KGS|сом|\\u20C0|[cс](?![a-zа-яё]))",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final Pattern O_BANG_PATTERN = Pattern.compile(
            "(?:^|\\s)о!(?:\\s|$)"
    );

    private static final Set<String> ALLOWED_PACKAGES = new HashSet<>(Arrays.asList(
            "com.maanavan.mb_kyrgyzstan",
            "com.doscredo.simbank",
            "kg.o.nurtelecom",
            "kg.optimabank.mobile",
            "kg.cbk.mobile",
            "kg.demirbank.mobile",
            "kg.bakai.mobile",
            "kg.megapay.app",
            "kg.elsom.wallet",
            "com.google.android.apps.walletnfcrel"
    ));

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        Log.i(TAG, "NotificationListenerService connected.");
    }

    private boolean isSupportedBank(String pkg) {
        if (pkg == null) return false;
        if (ALLOWED_PACKAGES.contains(pkg)) return true;
        String lower = pkg.toLowerCase(Locale.ROOT);
        return lower.contains("mbank")
                || lower.contains("maanavan")
                || lower.contains("simba")
                || lower.contains("doscredo")
                || lower.contains("dcb")
                || lower.contains("optima")
                || lower.contains("demir")
                || lower.contains("bakai");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        long startNs = System.nanoTime();

        String packageName = sbn.getPackageName();
        Notification notification = sbn.getNotification();
        if (notification == null || notification.extras == null) return;

        Bundle extras = notification.extras;
        StringBuilder sb = new StringBuilder();

        CharSequence titleSeq = extras.getCharSequence(Notification.EXTRA_TITLE);
        if (titleSeq != null) sb.append(titleSeq).append(" ");

        CharSequence bigTextSeq = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        CharSequence textSeq = extras.getCharSequence(Notification.EXTRA_TEXT);
        if (bigTextSeq != null && bigTextSeq.length() > 0) {
            sb.append(bigTextSeq).append(" ");
        } else if (textSeq != null) {
            sb.append(textSeq).append(" ");
        }

        CharSequence subTextSeq = extras.getCharSequence(Notification.EXTRA_SUB_TEXT);
        if (subTextSeq != null) sb.append(subTextSeq).append(" ");

        CharSequence[] lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines != null) {
            for (CharSequence line : lines) {
                if (line != null) sb.append(line).append(" ");
            }
        }

        if (notification.tickerText != null) {
            sb.append(notification.tickerText).append(" ");
        }

        String rawText = sb.toString()
                .replaceAll("[\\p{Cf}\\u0332]", "")
                .trim();

        boolean isGroupSummary = (notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
        if (isGroupSummary && !rawText.matches(".*\\d+.*")) return;

        if (!isSupportedBank(packageName)) return;
        if (rawText.isEmpty() || !PiiSanitizer.isFinancialTransaction(rawText)) return;

        // Маскируем PII ДО извлечения суммы, чтобы никогда не захватить баланс
        String sanitizedText = PiiSanitizer.sanitize(rawText);
        double amount = extractAmount(sanitizedText);
        String bankName = resolveBankName(packageName);

        MerchantRuleManager.trackCurrencyContext(getApplicationContext(), sanitizedText);

        String learnedCategory = MerchantRuleManager.matchJarLabel(getApplicationContext(), sanitizedText);
        String category = (learnedCategory != null) ? learnedCategory : classifyQuickCategory(sanitizedText);
        String time = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(new Date(sbn.getPostTime()));

        try {
            String txId = String.valueOf(sbn.getPostTime());
            TransactionItem item = new TransactionItem(bankName, category, amount, sanitizedText, time);
            JSONObject itemJson = item.toJson();
            itemJson.put("tx_id", txId);
            itemJson.put("timestamp_ms", sbn.getPostTime());

            SharedPreferences prefs = getSharedPreferences("smart_jars_prefs", MODE_PRIVATE);
            JSONArray history = new JSONArray(prefs.getString("transactions_json", "[]"));
            JSONArray updated = new JSONArray();
            updated.put(itemJson);
            for (int i = 0; i < history.length(); i++) {
                updated.put(history.get(i));
            }
            prefs.edit().putString("transactions_json", updated.toString()).apply();

            // Спрашиваем в шторке только когда правило ещё не выучено и операция не распознана (Transfers & QR)
            boolean needsPrompt = learnedCategory == null
                    && "💸 Transfers & QR".equals(category)
                    && amount > 0;
            if (needsPrompt) {
                QrNotificationHelper.showQrPrompt(getApplicationContext(), txId, amount, sanitizedText);
            }

            long elapsedUs = (System.nanoTime() - startNs) / 1_000L;
            Log.d(TAG, "PROCESSED -> bank=" + bankName + " cat=" + category
                    + " amt=" + amount + " elapsed_us=" + elapsedUs + " | " + sanitizedText);

            Intent intent = new Intent(ACTION_TRANSACTION_CAPTURED);
            intent.setPackage(getPackageName());
            intent.putExtra(EXTRA_PAYLOAD, itemJson.toString());
            sendBroadcast(intent);

        } catch (JSONException e) {
            Log.e(TAG, "JSON error", e);
        }
    }

    private double extractAmount(String sanitizedText) {
        Matcher m = AMOUNT_PATTERN.matcher(sanitizedText);
        if (m.find() && m.group(1) != null) {
            try {
                String cleanNum = m.group(1).replaceAll("\\s+", "").replace(',', '.');
                return Double.parseDouble(cleanNum);
            } catch (NumberFormatException ignored) {}
        }
        return 0.0;
    }

    private String classifyQuickCategory(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("тулпар") || lower.contains("tulpar")
                || lower.contains("яндекс такси") || lower.contains("yandex go")
                || lower.contains("такси") || lower.contains("taxi")
                || lower.contains("автобус") || lower.contains("азс") || lower.contains("бензин")) {
            return "🚌 Transport";
        }
        if (lower.contains("globus") || lower.contains("narodniy") || lower.contains("народный")
                || lower.contains("frunze") || lower.contains("фрунзе") || lower.contains("spar")
                || lower.contains("cafe") || lower.contains("кафе") || lower.contains("coffee")
                || lower.contains("кофе") || lower.contains("kulikov") || lower.contains("куликов")
                || lower.contains("еда") || lower.contains("продукт")
                || lower.contains("faiza") || lower.contains("фаиза")) {
            return "🍔 Food";
        }
        if (lower.contains("налог") || lower.contains("штраф") || lower.contains("коммунал")
                || lower.contains("мой о!") || lower.contains("о!деньги") || lower.contains("nurtelecom")
                || O_BANG_PATTERN.matcher(lower).find()
                || lower.contains("beeline") || lower.contains("megacom")
                || lower.contains("северэлектро") || lower.contains("бишкектепло")
                || lower.contains("aknet")) {
            return "🧾 Bills & Tax";
        }
        if (lower.contains("копилк") || lower.contains("депозит") || lower.contains("вклад")
                || lower.contains("savings")) {
            return "💰 Savings";
        }
        return "💸 Transfers & QR";
    }

    private String resolveBankName(String pkg) {
        String lower = pkg.toLowerCase(Locale.ROOT);
        if (lower.contains("mb_kyrgyzstan") || lower.contains("mbank")) return "MBank";
        if (lower.contains("simbank") || lower.contains("simba") || lower.contains("doscredo") || lower.contains("dcb")) return "Simbank";
        if (lower.contains("optimabank")) return "Optima24";
        if (lower.contains("demirbank")) return "DemirBank";
        if (lower.contains("bakai")) return "Bakai24";
        if (lower.contains("nurtelecom")) return "Мой О!";
        return "Bank";
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        requestRebind(new ComponentName(this, BankNotificationListener.class));
    }
}