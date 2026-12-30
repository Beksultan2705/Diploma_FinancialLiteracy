package kg.aiu.smartjars.service;

import android.content.Context;
import org.json.JSONArray;
import java.io.PrintWriter;
import java.nio.file.*;
import java.util.*;

public class Harness {
    static final long DAY = 86_400_000L;
    static final int MOVE = 61;

    public static void main(String[] a) throws Exception {
        if (a[0].equals("annotate")) annotate(a[1], a[2]);
        else if (a[0].equals("lru")) lru(a[1]);
        else simulate(a[1], a[2], a[3], a[4]);
    }

    static void annotate(String in, String out) throws Exception {
        try (PrintWriter w = new PrintWriter(out, "UTF-8")) {
            for (String s : Files.readAllLines(Paths.get(in))) {
                String clean = PiiSanitizer.sanitize(s);
                w.print(PiiSanitizer.isFinancialTransaction(s) + "\t" + clean + "\t" + StaticRules.classifyQuickCategory(clean) + "\t" + StaticRules.extractAmount(clean) + "\n");
            }
        }
    }

    static int stored(Context c) throws Exception {
        return new JSONArray(c.getSharedPreferences("smart_jars_prefs", 0).getString("learned_merchant_rules_json", "[]")).length();
    }

    static Map<String, Integer> hits(Context c) {
        Map<String, Integer> m = new HashMap<>();
        for (MerchantRuleManager.Rule r : MerchantRuleManager.loadActiveRules(c)) m.put(r.pattern, r.hits);
        return m;
    }

    /** Input: run, day, seq, true class, user's answer, raw alert. */
    static void simulate(String cond, String in, String txOut, String dayOut) throws Exception {
        boolean memory = !cond.equals("none");
        Context c = null;
        String run = "";
        Map<String, Integer> learnedOn = new HashMap<>();
        int evicted = 0, offers = 0, resets = 0;
        List<String> lines = Files.readAllLines(Paths.get(in));
        try (PrintWriter tx = new PrintWriter(txOut, "UTF-8"); PrintWriter dw = new PrintWriter(dayOut, "UTF-8")) {
            for (int i = 0; i < lines.size(); i++) {
                String[] f = lines.get(i).split("\t");
                int day = Integer.parseInt(f[1]);
                if (!f[0].equals(run)) {
                    run = f[0]; c = new Context(); learnedOn.clear(); evicted = offers = resets = 0;
                }
                SimClock.now = day * DAY + (9 * 60 + 150L * Integer.parseInt(f[2])) * 60_000L;
                String text = PiiSanitizer.sanitize(f[5]);
                String label = null;
                boolean stale = false;
                if (memory) {
                    int before = stored(c);
                    Map<String, Integer> h = hits(c);
                    evicted += before - h.size();
                    MerchantRuleManager.trackCurrencyContext(c, text);
                    label = MerchantRuleManager.matchJarLabel(c, text);
                    if (label != null) for (Map.Entry<String, Integer> e : hits(c).entrySet())
                        if (!e.getValue().equals(h.get(e.getKey()))) stale = day >= MOVE && learnedOn.get(e.getKey()) < MOVE;
                }
                boolean prompt = false;
                if (label == null) {
                    label = StaticRules.classifyQuickCategory(text);
                    if (label.equals("💸 Transfers & QR")) {
                        prompt = true;
                        label = "x " + f[4];
                        if (memory) {
                            String key = MerchantRuleManager.learnRule(c, text, "", label);
                            if (key != null) learnedOn.put(key, day);
                        }
                    }
                }
                tx.print(run + "\t" + day + "\t" + (prompt ? 1 : 0) + "\t" + (stale ? 1 : 0) + "\t" + f[3] + "\t" + label + "\n");
                boolean last = i + 1 == lines.size() || !lines.get(i + 1).split("\t")[1].equals(f[1]);
                if (last) {
                    if (memory && !cond.equals("noreset") && MerchantRuleManager.shouldSuggestRegionReset(c)) {
                        MerchantRuleManager.markRegionResetPrompted(c);
                        offers++;
                        if (offers == 1 || cond.equals("always")) { MerchantRuleManager.clearAllRules(c); resets++; }
                    }
                    dw.print(run + "\t" + day + "\t" + (memory ? stored(c) : 0) + "\t" + evicted + "\t" + offers + "\t" + resets + "\n");
                }
            }
        }
    }

    static void lru(String out) throws Exception {
        Context c = new Context();
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            SimClock.now = i * 60_000L;
            String name = "shop" + (char) ('a' + i / 26) + (char) ('a' + i % 26);
            keys.add(MerchantRuleManager.learnRule(c, "Оплата 100 KGS, " + name, "", "x Other"));
        }
        Set<String> kept = hits(c).keySet();
        boolean ok = kept.equals(new HashSet<>(keys.subList(50, 200)));
        Files.writeString(Paths.get(out), "{\"taught\": 200, \"kept\": " + kept.size() + ", \"kept_are_most_recent\": " + ok + "}\n");
    }
}
