package com.nemesis.dimwit;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;

import java.util.Map;
import java.util.TreeMap;

/**
 * Where the car keeps the one brightness slider of its Display settings: only looked at, nothing is set here. Every brightness
 * the car notes in its settings, and which of them moved last, for the Brightness page and slider.csv on the USB drive.
 */
final class Slider {
    private Map<String, String> before;
    private String moved = "";

    /** "name value" of what moved since we started, "" before anything did */
    String moved() { return moved; }

    /** @return what changed since the last look, as "name old new" with commas, or null */
    String look(ContentResolver r, Screen screen) {
        Map<String, String> now = new TreeMap<String, String>();
        for (String table : new String[] { "system", "secure", "global" }) try {
            Cursor c = r.query(Uri.parse("content://settings/" + table), new String[] { "name", "value" }, "name LIKE '%bright%' OR name LIKE '%illum%' OR name LIKE '%dimm%'", null, null);
            if (c != null) try { while (c.moveToNext()) { String v = c.getString(1); if (v != null && v.matches("-?[0-9.]{1,8}")) now.put(c.getString(0), v); } } finally { c.close(); }
        } catch (RuntimeException e) { Screen.error = "settings: " + Screen.root(e); }
        screen.levels(now);
        StringBuilder s = new StringBuilder();
        if (before != null) for (Map.Entry<String, String> e : now.entrySet()) {
            String was = before.get(e.getKey());
            if (e.getValue().equals(was)) continue;
            s.append(s.length() > 0 ? "," : "").append(e.getKey()).append(',').append(was == null ? "" : was).append(',').append(e.getValue());
            if (!e.getKey().endsWith("_dr1") && !e.getKey().endsWith("_dr2") || moved.length() == 0) moved = e.getKey() + " " + e.getValue();
        }
        before = now;
        return s.length() == 0 ? null : s.toString();
    }

    /** all of them, a line each */
    String all() {
        StringBuilder s = new StringBuilder();
        if (before != null) for (Map.Entry<String, String> e : before.entrySet()) s.append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        return s.toString();
    }
}
