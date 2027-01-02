package kg.aiu.smartjars.service;

import java.util.Locale;

public final class BankNames {

    private BankNames() {
    }

    public static String fromPackage(String pkg) {
        String lower = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        // Simbank goes first: "simbank" contains "mbank".
        if (lower.contains("simba") || lower.contains("doscredo") || lower.contains("dcb")) return "Simbank";
        if (lower.contains("maanavan") || lower.contains("mbank")) return "MBank";
        if (lower.contains("optima")) return "Optima24";
        if (lower.contains("demir")) return "DemirBank";
        if (lower.contains("bakai")) return "Bakai24";
        if (lower.contains("nurtelecom")) return "Мой О!";
        return "Bank";
    }

    /** Corrects Simbank records saved as MBank. The notification key is "user|package|id|tag|uid". */
    public static String correct(String savedName, String sbnKey) {
        String[] parts = sbnKey == null ? new String[0] : sbnKey.split("\\|");
        return parts.length > 1 && "Simbank".equals(fromPackage(parts[1])) ? "Simbank" : savedName;
    }
}
