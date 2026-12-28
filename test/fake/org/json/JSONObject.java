package org.json;

/** what Amp uses of org.json (android.jar's only throws) */
public class JSONObject {
    private final java.util.LinkedHashMap<String, Object> m = new java.util.LinkedHashMap<String, Object>();

    public JSONObject() {}

    public JSONObject(String s) throws JSONException { throw new JSONException("not in the tests"); }

    public JSONObject put(String k, Object v) { m.put(k, v); return this; }
    public JSONObject put(String k, int v) { m.put(k, v); return this; }
    public JSONObject put(String k, long v) { m.put(k, v); return this; }
    public JSONObject put(String k, double v) { m.put(k, v); return this; }
    public JSONObject put(String k, boolean v) { m.put(k, v); return this; }
    public Object get(String k) { return m.get(k); }
    public int optInt(String k) { return optInt(k, 0); }
    public int optInt(String k, int d) { return m.get(k) instanceof Number ? ((Number) m.get(k)).intValue() : d; }
    public double optDouble(String k, double d) { return m.get(k) instanceof Number ? ((Number) m.get(k)).doubleValue() : d; }
    public boolean optBoolean(String k) { return Boolean.TRUE.equals(m.get(k)); }
    public String optString(String k) { return String.valueOf(m.get(k)); }
    public JSONArray optJSONArray(String k) { return (JSONArray) m.get(k); }
    public java.util.Iterator<String> keys() { return m.keySet().iterator(); }
}
