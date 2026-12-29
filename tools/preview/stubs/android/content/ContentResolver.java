package android.content;
import java.util.*;
public class ContentResolver {
    /** the pretend settings store (Settings.System.all), every key with "bright" */
    public android.database.Cursor query(android.net.Uri u, String[] c, String w, String[] a, String o) {
        final List<String> k = new ArrayList<String>();
        for (String s : new TreeMap<String, Integer>(android.provider.Settings.System.all).keySet()) if (s.contains("bright")) k.add(s);
        return new android.database.Cursor() { int i = -1; public boolean moveToNext() { return ++i < k.size(); } public void close() { }
            public String getString(int c) { return c == 0 ? k.get(i) : String.valueOf(android.provider.Settings.System.all.get(k.get(i))); } };
    }
}
