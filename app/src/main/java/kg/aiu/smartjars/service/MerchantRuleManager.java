package kg.aiu.smartjars.service;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MerchantRuleManager {

    private static final String PREFS_NAME = "smart_jars_prefs";
    private static final String KEY_RULES_JSON = "learned_merchant_rules_json";
    private static final String KEY_FOREIGN_STREAK = "foreign_currency_streak";
    private static final String KEY_LAST_FOREIGN_CURR = "last_foreign_currency";
    private static final String KEY_RESET_PROMPTED = "region_reset_prompted";

    private static final long RULE_TTL_MILLIS = TimeUnit.DAYS.toMillis(60);
    private static final int MAX_RULES = 150;

    private static final Pattern AMOUNT_CURRENCY_STRIP = Pattern.compile(
            "(?<![a-zа-яёңөү0-9])\\d[\\d\\s.,]*(?:\\s*(?:kgs|сом(?:а|ов)?|som|usd|rub|eur|kzt|myr|rm|try|uzs|gbp|cny|aed|thb|\\u20C0|[cс](?![a-zа-яёңөү])))?(?![a-zа-яёңөү0-9])"
    );

    private static final Pattern FOREIGN_CURR_PATTERN = Pattern.compile(
            "(?<![\\p{L}])(USD|EUR|KZT|RUB|MYR|RM|TRY|UZS|GBP|CNY|AED|THB|KRW|JPY)(?![\\p{L}])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final Pattern DOMESTIC_CURR_PATTERN = Pattern.compile(
            "(?<![\\p{L}\\d])\\d[\\d\\s.,]*\\s*(?:kgs|сом(?:а|ов)?|som|\\u20C0|[cс](?![\\p{L}]))",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "purchase", "payment", "transfer", "debit", "pos", "qr", "top", "up",
            "pokupka", "покупка", "oplata", "оплата", "perevod", "перевод",
            "spisanie", "списание", "снятие", "средств", "куар",
            "kgs", "сом", "som", "usd", "rub", "eur", "kzt", "myr", "try", "uzs",
            "gbp", "cny", "aed", "thb", "krw", "jpy",
            "card", "person", "phone", "balance", "available", "остаток",
            "баланс", "доступно", "счет", "счёт", "карта", "получатель",
            "отправитель", "тел", "karta", "schet", "ostatok", "balans", "dostupno",
            "poluchatel", "otpravitel", "snyatie", "sredstv", "bank", "mbank", "simbank", "optima", "optima24",
            "demir", "demirbank", "bakai", "bakai24", "nurtelecom", "megapay",
            "elsom", "maybank", "cimb", "bishkek", "бишкек", "osh", "ош",
            "kyrgyzstan", "кыргызстан"
    ));

    public static class Rule {
        public String pattern;
        public String jarId;
        public String jarLabel;
        public int hits;
        public long lastUsed;

        public Rule(String pattern, String jarId, String jarLabel, int hits, long lastUsed) {
            this.pattern = pattern;
            this.jarId = jarId;
            this.jarLabel = jarLabel;
            this.hits = hits;
            this.lastUsed = lastUsed;
        }

        public JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("pattern", pattern);
                obj.put("jar_id", jarId);
                obj.put("jar_label", jarLabel);
                obj.put("hits", hits);
                obj.put("last_used", lastUsed);
            } catch (Exception ignored) {}
            return obj;
        }

        public static Rule fromJson(JSONObject obj) {
            return new Rule(
                    obj.optString("pattern", ""),
                    obj.optString("jar_id", ""),
                    obj.optString("jar_label", ""),
                    obj.optInt("hits", 1),
                    obj.optLong("last_used", System.currentTimeMillis())
            );
        }
    }

    public static String extractMerchantKey(String sanitizedText) {
        if (sanitizedText == null) return null;

        String cleaned = sanitizedText.toLowerCase(Locale.ROOT)
                .replaceAll("\\[(card|person|phone|balance)]", " ");
        cleaned = AMOUNT_CURRENCY_STRIP.matcher(cleaned).replaceAll(" ");
        cleaned = cleaned.replaceAll("[^a-zа-яёңөү0-9\\s-]", " ")
                .replaceAll("(?:^|\\s)-+|-+(?:\\s|$)", " ")
                .trim();

        if (cleaned.isEmpty()) return null;

        Set<String> uniqueTokens = new LinkedHashSet<>();
        for (String token : cleaned.split("\\s+")) {
            token = token.replaceAll("^-+|-+$", "");
            if (token.length() >= 3
                    && !STOP_WORDS.contains(token)
                    && !token.matches("[\\d-]+")) {
                uniqueTokens.add(token);
            }
        }

        if (uniqueTokens.isEmpty()) return null;
        StringBuilder keyBuilder = new StringBuilder();
        for (String token : uniqueTokens) {
            if (keyBuilder.length() > 0) keyBuilder.append(' ');
            keyBuilder.append(token);
        }

        String key = keyBuilder.toString().trim();
        return key.length() >= 3 ? key : null;
    }

    /**
     * Проверяет, есть ли актуальное запомненное правило для данной операции.
     * Приоритет: 1) точное совпадение, 2) совпадение по целым токенам (самое длинное правило).
     * Автоматически очищает просроченные правила (TTL) и обновляет last_used при попадании.
     */
    public static String matchJarLabel(Context context, String sanitizedText) {
        String key = extractMerchantKey(sanitizedText);
        if (key == null) return null;

        List<Rule> rules = loadActiveRules(context);
        if (rules.isEmpty()) return null;

        long now = System.currentTimeMillis();
        Rule matched = null;

        // 1. Точное совпадение ключа
        for (Rule rule : rules) {
            if (key.equals(rule.pattern)) {
                matched = rule;
                break;
            }
        }

        // 2. Все токены правила должны целиком присутствовать в токенах операции
        if (matched == null) {
            Set<String> keyTokens = new HashSet<>(Arrays.asList(key.split("\\s+")));
            int bestTokenCount = -1;
            int bestLength = -1;

            for (Rule rule : rules) {
                String[] ruleParts = rule.pattern.split("\\s+");
                if (ruleParts.length == 0 || rule.pattern.isEmpty()) continue;

                boolean allPresent = true;
                for (String rp : ruleParts) {
                    if (!keyTokens.contains(rp)) {
                        allPresent = false;
                        break;
                    }
                }

                if (allPresent && (ruleParts.length > bestTokenCount
                        || (ruleParts.length == bestTokenCount && rule.pattern.length() > bestLength))) {
                    bestTokenCount = ruleParts.length;
                    bestLength = rule.pattern.length();
                    matched = rule;
                }
            }
        }

        if (matched != null) {
            matched.hits++;
            matched.lastUsed = now;
            saveRules(context, rules);
            return matched.jarLabel;
        }
        return null;
    }

    public static String learnRule(Context context, String sanitizedText, String jarId, String jarLabel) {
        String key = extractMerchantKey(sanitizedText);
        if (key == null || jarLabel == null || jarLabel.isEmpty()) return null;

        List<Rule> rules = loadActiveRules(context);
        long now = System.currentTimeMillis();
        boolean updated = false;

        for (Rule rule : rules) {
            if (rule.pattern.equals(key)) {
                rule.jarId = jarId;
                rule.jarLabel = jarLabel;
                rule.hits++;
                rule.lastUsed = now;
                updated = true;
                break;
            }
        }

        if (!updated) {
            rules.add(new Rule(key, jarId, jarLabel, 1, now));
        }

        // LRU-ограничение: если правил больше MAX_RULES, удаляем самые давно неиспользуемые
        if (rules.size() > MAX_RULES) {
            Collections.sort(rules, (a, b) -> Long.compare(b.lastUsed, a.lastUsed));
            rules = new ArrayList<>(rules.subList(0, MAX_RULES));
        }

        saveRules(context, rules);
        return key;
    }

    public static List<Rule> loadActiveRules(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_RULES_JSON, "[]");
        List<Rule> active = new ArrayList<>();
        long now = System.currentTimeMillis();
        boolean evicted = false;

        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                Rule r = Rule.fromJson(arr.getJSONObject(i));
                if (!r.pattern.isEmpty() && (now - r.lastUsed) <= RULE_TTL_MILLIS) {
                    active.add(r);
                } else {
                    evicted = true;
                }
            }
        } catch (Exception ignored) {}

        if (evicted) {
            saveRules(context, active);
        }
        return active;
    }

    public static void saveRules(Context context, List<Rule> rules) {
        JSONArray arr = new JSONArray();
        for (Rule r : rules) {
            arr.put(r.toJson());
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_RULES_JSON, arr.toString())
                .apply();
    }

    public static void clearAllRules(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_RULES_JSON)
                .putInt(KEY_FOREIGN_STREAK, 0)
                .putString(KEY_LAST_FOREIGN_CURR, "")
                // KEY_RESET_PROMPTED stays set until the next domestic payment, so the offer is not repeated.
                .apply();
    }

    public static void trackCurrencyContext(Context context, String sanitizedText) {
        if (sanitizedText == null) return;
        Matcher m = FOREIGN_CURR_PATTERN.matcher(sanitizedText);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        if (m.find() && m.group(1) != null) {
            String curr = m.group(1).toUpperCase(Locale.ROOT);
            if ("RM".equals(curr)) curr = "MYR";
            String prevCurr = prefs.getString(KEY_LAST_FOREIGN_CURR, "");
            int streak = curr.equals(prevCurr) ? prefs.getInt(KEY_FOREIGN_STREAK, 0) + 1 : 1;

            prefs.edit()
                    .putString(KEY_LAST_FOREIGN_CURR, curr)
                    .putInt(KEY_FOREIGN_STREAK, streak)
                    .apply();
        } else if (DOMESTIC_CURR_PATTERN.matcher(sanitizedText).find()) {
            prefs.edit()
                    .putInt(KEY_FOREIGN_STREAK, 0)
                    .putString(KEY_LAST_FOREIGN_CURR, "")
                    .putBoolean(KEY_RESET_PROMPTED, false)
                    .apply();
        }
    }

    public static boolean shouldSuggestRegionReset(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int streak = prefs.getInt(KEY_FOREIGN_STREAK, 0);
        boolean alreadyPrompted = prefs.getBoolean(KEY_RESET_PROMPTED, false);
        return streak >= 3 && !alreadyPrompted && !loadActiveRules(context).isEmpty();
    }

    public static void markRegionResetPrompted(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_RESET_PROMPTED, true)
                .apply();
    }

    public static void showLearnedRulesDialog(Context context, Runnable onRulesChanged) {
        List<Rule> rules = loadActiveRules(context);
        if (rules.isEmpty()) {
            Toast.makeText(context, "No learned merchant rules yet. Tap any transaction to teach AI.", Toast.LENGTH_LONG).show();
            return;
        }

        long now = System.currentTimeMillis();
        String[] items = new String[rules.size()];
        for (int i = 0; i < rules.size(); i++) {
            Rule r = rules.get(i);
            long daysLeft = Math.max(1, TimeUnit.MILLISECONDS.toDays(RULE_TTL_MILLIS - (now - r.lastUsed)));
            items[i] = String.format(Locale.US, "«%s» → %s (%d hits, %dd TTL)",
                    r.pattern, r.jarLabel, r.hits, daysLeft);
        }

        new AlertDialog.Builder(context)
                .setTitle("🧠 Learned Rules (" + rules.size() + ")")
                .setItems(items, (dialog, which) -> {
                    Rule removed = rules.remove(which);
                    saveRules(context, rules);
                    if (onRulesChanged != null) onRulesChanged.run();
                    Toast.makeText(context, "Removed rule: " + removed.pattern, Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Reset All", (dialog, which) -> {
                    clearAllRules(context);
                    if (onRulesChanged != null) onRulesChanged.run();
                    Toast.makeText(context, "All merchant rules cleared", Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton("Close", null)
                .show();
    }
}