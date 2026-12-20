package kg.aiu.smartjars.service;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class JarCategory {
    public String id;
    public String emoji;
    public String name;
    public double limit;
    public int colorStart;
    public int colorEnd;

    public JarCategory(String id, String emoji, String name, double limit, int colorStart, int colorEnd) {
        this.id = id;
        this.emoji = emoji;
        this.name = name;
        this.limit = limit;
        this.colorStart = colorStart;
        this.colorEnd = colorEnd;
    }

    public String getDisplayLabel() {
        return emoji + " " + name;
    }

    public JSONObject toJson() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("id", id);
            obj.put("emoji", emoji);
            obj.put("name", name);
            obj.put("limit", limit);
            obj.put("colorStart", colorStart);
            obj.put("colorEnd", colorEnd);
        } catch (Exception ignored) {}
        return obj;
    }

    public static JarCategory fromJson(JSONObject obj) {
        return new JarCategory(
                obj.optString("id", "jar_" + System.currentTimeMillis()),
                obj.optString("emoji", "📦"),
                obj.optString("name", "Other"),
                obj.optDouble("limit", 5000.0),
                obj.optInt("colorStart", 0xFF38BDF8),
                obj.optInt("colorEnd", 0xFF818CF8)
        );
    }

    public static final int[][] PALETTE = {
            {0xFFF59E0B, 0xFFFBBF24}, // Amber
            {0xFF3B82F6, 0xFF38BDF8}, // Sapphire
            {0xFFEC4899, 0xFFA855F7}, // Pink-purple
            {0xFF10B981, 0xFF2DD4BF}, // Emerald
            {0xFFF97316, 0xFFFB7185}, // Coral
            {0xFF8B5CF6, 0xFF6366F1}, // Indigo
            {0xFF06B6D4, 0xFF34D399}, // Turquoise
            {0xFFEAB308, 0xFFA3E635}  // Lime
    };

    public static List<JarCategory> loadJars(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("smart_jars_prefs", Context.MODE_PRIVATE);
        String raw = prefs.getString("custom_jars_json", null);
        List<JarCategory> list = new ArrayList<>();

        if (raw != null) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    list.add(fromJson(arr.getJSONObject(i)));
                }
            } catch (Exception ignored) {}
        }

        if (list.isEmpty()) {
            list.add(new JarCategory("food", "🍔", "Food", 20000, PALETTE[0][0], PALETTE[0][1]));
            list.add(new JarCategory("bills", "🧾", "Bills & Tax", 10000, PALETTE[1][0], PALETTE[1][1]));
            list.add(new JarCategory("transport", "🚌", "Transport", 4000, PALETTE[4][0], PALETTE[4][1]));
            list.add(new JarCategory("transfers", "💸", "Transfers", 11000, PALETTE[2][0], PALETTE[2][1]));
            list.add(new JarCategory("savings", "💰", "Savings", 15000, PALETTE[3][0], PALETTE[3][1]));
            saveJars(context, list);
        }
        return list;
    }

    public static void saveJars(Context context, List<JarCategory> jars) {
        JSONArray arr = new JSONArray();
        for (JarCategory jar : jars) {
            arr.put(jar.toJson());
        }
        context.getSharedPreferences("smart_jars_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("custom_jars_json", arr.toString())
                .apply();
    }
}