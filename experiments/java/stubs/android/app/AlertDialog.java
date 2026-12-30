package android.app;
import android.content.Context;
public class AlertDialog {
    public interface Click { void onClick(Object dialog, int which); }
    public static class Builder {
        public Builder(Context c) {}
        public Builder setTitle(String s) { return this; }
        public Builder setItems(String[] i, Click c) { return this; }
        public Builder setNeutralButton(String s, Click c) { return this; }
        public Builder setPositiveButton(String s, Click c) { return this; }
        public void show() {}
    }
}
