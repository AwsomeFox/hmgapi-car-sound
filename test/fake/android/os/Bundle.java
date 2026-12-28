package android.os;

public class Bundle {
    private final java.util.HashMap<String, Object> m = new java.util.HashMap<String, Object>();

    public void putInt(String k, int v) { m.put(k, v); }
    public void putString(String k, String v) { m.put(k, v); }
    public String getString(String k) { return (String) m.get(k); }
    public String getPairValue() { return (String) m.get("value"); }
}
