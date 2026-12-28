package org.json;

/** an array of numbers, as Amp's shapes are */
public class JSONArray {
    private final java.util.ArrayList<Double> l = new java.util.ArrayList<Double>();

    public JSONArray() {}

    public JSONArray(String s) throws JSONException {
        for (String v : s.replaceAll("[\\[\\] ]", "").split(",")) l.add(Double.parseDouble(v));
    }

    public double optDouble(int i, double d) { return i < l.size() ? l.get(i) : d; }
    public String toString() { return l.toString(); }
}
