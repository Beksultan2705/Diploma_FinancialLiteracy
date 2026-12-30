package org.json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
public class JSONArray {
    private final List<JSONObject> items = new ArrayList<>();
    public JSONArray() {}
    public JSONArray(String raw) {
        if (raw.equals("[]")) return;
        for (String o : raw.split("\u0001")) {
            JSONObject j = new JSONObject();
            for (String f : o.split("\u0002")) { String[] kv = f.split("\u0003", 2); j.put(kv[0], kv[1]); }
            items.add(j);
        }
    }
    public JSONArray put(JSONObject o) { items.add(o); return this; }
    public int length() { return items.size(); }
    public JSONObject getJSONObject(int i) { return items.get(i); }
    @Override public String toString() {
        if (items.isEmpty()) return "[]";
        List<String> os = new ArrayList<>();
        for (JSONObject o : items) {
            List<String> fs = new ArrayList<>();
            for (Map.Entry<String, String> e : o.m.entrySet()) fs.add(e.getKey() + "\u0003" + e.getValue());
            os.add(String.join("\u0002", fs));
        }
        return String.join("\u0001", os);
    }
}
