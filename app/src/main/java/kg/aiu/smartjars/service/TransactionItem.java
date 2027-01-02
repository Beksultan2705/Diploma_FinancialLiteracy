package kg.aiu.smartjars.service;

import org.json.JSONException;
import org.json.JSONObject;

public class TransactionItem {
    public final String bankName;
    public final String category;
    public final double amount;
    public final String sanitizedText;
    public final String time;

    public TransactionItem(String bankName, String category, double amount, String sanitizedText, String time) {
        this.bankName = bankName;
        this.category = category;
        this.amount = amount;
        this.sanitizedText = sanitizedText;
        this.time = time;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("bankName", bankName);
        obj.put("category", category);
        obj.put("amount", amount);
        obj.put("sanitizedText", sanitizedText);
        obj.put("time", time);
        return obj;
    }

    public static TransactionItem fromJson(JSONObject obj) {
        return new TransactionItem(
                BankNames.correct(obj.optString("bankName", "Bank"), obj.optString("sbn_key", "")),
                obj.optString("category", "💸 Transfers & QR"),
                obj.optDouble("amount", 0.0),
                obj.optString("sanitizedText", ""),
                obj.optString("time", "")
        );
    }
}