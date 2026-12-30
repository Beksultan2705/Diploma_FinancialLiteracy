package org.json;
import java.util.LinkedHashMap;
import java.util.Map;
/** Flat objects only; values are kept as text with control characters as separators. */
public class JSONObject {
    final Map<String, String> m = new LinkedHashMap<>();
    public JSONObject put(String k, Object v) { m.put(k, String.valueOf(v)); return this; }
    public String optString(String k, String d) { return m.getOrDefault(k, d); }
    public int optInt(String k, int d) { return m.containsKey(k) ? Integer.parseInt(m.get(k)) : d; }
    public long optLong(String k, long d) { return m.containsKey(k) ? Long.parseLong(m.get(k)) : d; }
}
