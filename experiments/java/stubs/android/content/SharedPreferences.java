package android.content;
import java.util.HashMap;
import java.util.Map;
public class SharedPreferences {
    private final Map<String, Object> m = new HashMap<>();
    public String getString(String k, String d) { return (String) m.getOrDefault(k, d); }
    public int getInt(String k, int d) { return (Integer) m.getOrDefault(k, d); }
    public boolean getBoolean(String k, boolean d) { return (Boolean) m.getOrDefault(k, d); }
    public Editor edit() { return new Editor(); }
    public class Editor {
        public Editor putString(String k, String v) { m.put(k, v); return this; }
        public Editor putInt(String k, int v) { m.put(k, v); return this; }
        public Editor putBoolean(String k, boolean v) { m.put(k, v); return this; }
        public Editor remove(String k) { m.remove(k); return this; }
        public void apply() {}
    }
}
