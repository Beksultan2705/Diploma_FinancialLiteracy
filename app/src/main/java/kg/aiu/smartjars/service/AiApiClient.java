package kg.aiu.smartjars.service;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AiApiClient {

    public static final String BASE_URL = "http://10.226.33.196:8000";
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    public interface InsightsCallback {
        void onSuccess(int healthScore, String summaryText);
        void onError(String error);
    }

    public static void fetchBudgetInsights(
            double monthlySalary,
            double allocFood,
            double allocBills,
            double allocTransfers,
            double allocSavings,
            List<TransactionItem> transactions,
            InsightsCallback callback
    ) {
        executor.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("monthly_salary", monthlySalary);
                payload.put("day_of_month", Calendar.getInstance().get(Calendar.DAY_OF_MONTH));
                payload.put("region", "Bishkek");

                JSONObject limits = new JSONObject();
                limits.put("Food", allocFood);
                limits.put("Bills & Tax", allocBills);
                limits.put("Transfers & QR", allocTransfers);
                limits.put("Savings", allocSavings);
                payload.put("jar_limits", limits);

                JSONArray txArray = new JSONArray();
                for (TransactionItem item : transactions) {
                    JSONObject txObj = new JSONObject();
                    txObj.put("category", mapJarCategory(item.category));
                    txObj.put("amount", item.amount);
                    txObj.put("sanitized_text", "");
                    txArray.put(txObj);
                }
                payload.put("transactions", txArray);

                URL url = new URL(BASE_URL + "/api/v1/predict/budget");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(3000);
                conn.setDoOutput(true);

                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
                }

                int code = conn.getResponseCode();
                if (code != 200) {
                    throw new RuntimeException("HTTP " + code);
                }

                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line);
                    }
                }

                JSONObject res = new JSONObject(sb.toString());
                int score = res.getInt("financial_health_score");

                JSONObject inflation = res.getJSONObject("regional_inflation");
                double infRate = inflation.getDouble("predicted_annual_inflation_pct");

                JSONObject savings = res.getJSONObject("savings_velocity");
                double savRate = savings.getDouble("projected_savings_rate_pct");

                StringBuilder summary = new StringBuilder();
                summary.append(String.format(Locale.US,
                        "• Bishkek Inflation Forecast: %.1f%%/yr | Savings Pace: %.1f%%\n",
                        infRate, savRate));

                JSONArray alerts = res.getJSONArray("behavioral_alerts");
                if (alerts.length() == 0) {
                    summary.append("• All virtual jars are on track. No impulsive spending detected.");
                } else {
                    for (int i = 0; i < Math.min(2, alerts.length()); i++) {
                        JSONObject alert = alerts.getJSONObject(i);
                        summary.append("• ").append(alert.getString("message"));
                        if (i < Math.min(2, alerts.length()) - 1) summary.append("\n");
                    }
                }

                String finalSummary = summary.toString();
                mainHandler.post(() -> callback.onSuccess(score, finalSummary));

            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(e.getMessage()));
            }
        });
    }

    private static String mapJarCategory(String rawCat) {
        if (rawCat == null) return "Transfers & QR";
        if (rawCat.contains("Food")) return "Food";
        if (rawCat.contains("Bills")) return "Bills & Tax";
        if (rawCat.contains("Savings")) return "Savings";
        if (rawCat.contains("Online")) return "Online Shopping";
        return "Transfers & QR";
    }
}