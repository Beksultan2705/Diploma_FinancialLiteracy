package kg.aiu.smartjars.service;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PiiSanitizer {

    private static final Pattern BALANCE_PATTERN = Pattern.compile(
            "(?i)(?:available\\s+balance|current\\s+balance|avail\\.?\\s*bal\\.?|balance|ostatok|остаток|ост\\.|balans|баланс|dostupno|доступно)[:\\s-]*[0-9][0-9\\s.,]*\\s*(?:kgs|сом(?:а|ов|\\.)?|som|usd|rub|kzt|eur|myr|rm|₽|\\$|\\u20C0|[cс](?![a-zа-яё]))?",
            Pattern.UNICODE_CASE
    );

    private static final Pattern FULL_CARD_PATTERN = Pattern.compile(
            "(?<!\\d)(?:\\d{4}[\\s-]?){3}\\d{4}(?!\\d)|(?<!\\d)\\d{4}[\\s-]?[*xX•]{4,8}[\\s-]?\\d{4}(?!\\d)|(?<!\\d)\\d{16,20}(?!\\d)"
    );

    private static final Pattern SHORT_CARD_PATTERN = Pattern.compile(
            "(?i)(?:[*•]{1,4}\\s?\\d{4}|(?:karta|карта|card|schet|счет|счёт|account)[:\\s№#]*\\d{4,20})",
            Pattern.UNICODE_CASE
    );

    // Флаг (?iu:...) действует только на префикс, сохраняя проверку заглавной буквы в ФИО
    private static final Pattern P2P_NAME_PATTERN = Pattern.compile(
            "(?:(?iu:(?<![\\p{L}])(dlya|для|ot|от|poluchatel|получатель|to|from)[:\\s]+))?([A-ZА-ЯЁҢӨҮ][a-zа-яёңөү]{1,}(?:\\s+[A-ZА-ЯЁҢӨҮ]\\.)+)"
    );

    private static final Pattern PHONE_PATTERN = Pattern.compile(
            "(?<!\\d)(?:\\+?996|0)\\s*\\(?\\d{3}\\)?[\\s-]*\\d{2}[\\s-]*\\d{2}[\\s-]*\\d{2}(?!\\d)"
    );

    private static final Pattern CURRENCY_PATTERN = Pattern.compile(
            "(?i)\\d[\\d\\s]*(?:[.,]\\d{1,2})?\\s*(kgs|сом|usd|rub|kzt|eur|myr|rm|\\u20C0|[cс](?![a-zа-яё]))",
            Pattern.UNICODE_CASE
    );

    private static final Pattern TX_KEYWORDS_PATTERN = Pattern.compile(
            "(?i)(pokupka|покупка|spisanie|списание|perevod|перевод|oplata|оплата|purchase|payment|debit|transfer|qr|💸)",
            Pattern.UNICODE_CASE
    );

    private static String normalize(String text) {
        return text == null ? "" : text.replaceAll("[\\p{Cf}\\u0332]", "");
    }

    public static String sanitize(String rawText) {
        String cleaned = normalize(rawText).trim();
        if (cleaned.isEmpty()) {
            return "";
        }

        cleaned = BALANCE_PATTERN.matcher(cleaned).replaceAll("[BALANCE]");
        cleaned = FULL_CARD_PATTERN.matcher(cleaned).replaceAll("[CARD]");
        cleaned = SHORT_CARD_PATTERN.matcher(cleaned).replaceAll("[CARD]");

        // StringBuffer вместо replaceAll(lambda) и StringBuilder для совместимости с API 26+
        Matcher nameMatcher = P2P_NAME_PATTERN.matcher(cleaned);
        StringBuffer sb = new StringBuffer();
        while (nameMatcher.find()) {
            String prefix = nameMatcher.group(1);
            String replacement = (prefix != null) ? prefix + " [PERSON]" : "[PERSON]";
            nameMatcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        nameMatcher.appendTail(sb);
        cleaned = sb.toString();

        cleaned = PHONE_PATTERN.matcher(cleaned).replaceAll("[PHONE]");

        cleaned = cleaned.replaceAll("\\s{2,}", " ")
                .replaceAll("[.,;:\\s]+$", "")
                .trim();

        return cleaned;
    }

    public static boolean isFinancialTransaction(String text) {
        String clean = normalize(text);
        if (clean.isEmpty()) return false;
        String lower = clean.toLowerCase(Locale.ROOT);

        if (lower.contains("kod") || lower.contains("код")
                || lower.contains("parol") || lower.contains("пароль")
                || lower.contains("otp")
                || lower.contains("top-up") || lower.contains("cash-in")
                || lower.contains("пополнен") || lower.contains("зачислен")) {
            return false;
        }

        if (lower.contains("копилк")
                && (lower.contains("снят") || lower.contains("вывод") || lower.contains("перевод из"))) {
            return false;
        }

        return CURRENCY_PATTERN.matcher(clean).find()
                && TX_KEYWORDS_PATTERN.matcher(clean).find();
    }
}