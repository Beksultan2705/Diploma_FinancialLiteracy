package kg.aiu.smartjars.service;

import java.util.regex.Pattern;

public class PiiSanitizer {

    private static final Pattern BALANCE_PATTERN = Pattern.compile(
            "(?i)(ostatok|остаток|balans|баланс|dostupno|доступно)[:\\s-]*[0-9\\s.,]+\\s*(kgs|сом|usd|rub|kzt|eur|₽|\\$)?",
            Pattern.UNICODE_CASE
    );

    private static final Pattern CARD_PATTERN = Pattern.compile(
            "(?i)(?:\\*{1,4}\\d{4}|\\d{4}[*xX]{4,8}\\d{4}|(?:karta|карта|schet|счет)\\s*№?\\s*\\d{4,16})",
            Pattern.UNICODE_CASE
    );

    private static final Pattern P2P_NAME_PATTERN = Pattern.compile(
            "(?i)\\b(dlya|для|ot|от|poluchatel|получатель)[:\\s]+([A-ZА-ЯЁ][a-zа-яё]+(?:\\s+[A-ZА-ЯЁ](?=\\.|\\b)){1,2})",
            Pattern.UNICODE_CASE
    );
    private static final Pattern PHONE_PATTERN = Pattern.compile(
            "(?:\\+996|0)\\s*\\(?\\d{3}\\)?[\\s-]*\\d{2}[\\s-]*\\d{2}[\\s-]*\\d{2}"
    );

    public static String sanitize(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return "";
        }

        String cleaned = rawText;
        cleaned = BALANCE_PATTERN.matcher(cleaned).replaceAll("");
        cleaned = CARD_PATTERN.matcher(cleaned).replaceAll("[CARD]");
        cleaned = P2P_NAME_PATTERN.matcher(cleaned).replaceAll("$1 [PERSON]");
        cleaned = PHONE_PATTERN.matcher(cleaned).replaceAll("[PHONE]");

        cleaned = cleaned.replaceAll("\\s{2,}", " ")
                .replaceAll("[.,;:\\s]+$", "")
                .trim();

        return cleaned;
    }

    public static boolean isFinancialTransaction(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase();

        if (lower.contains("kod") || lower.contains("код") || lower.contains("parol") || lower.contains("пароль")) {
            return false;
        }

        boolean hasCurrency = Pattern.compile("(?i)\\d+(?:[.,]\\d{1,2})?\\s*(kgs|сом|usd|rub|eur)").matcher(text).find();
        boolean hasKeywords = Pattern.compile("(?i)(pokupka|покупка|spisanie|списание|perevod|перевод|oplata|оплата)").matcher(text).find();

        return hasCurrency && hasKeywords;
    }
}