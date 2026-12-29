package android.provider;
import java.util.*;
public class Settings { public static class System {
    public static final Map<String, Integer> all = new HashMap<String, Integer>();
    public static int getInt(android.content.ContentResolver r, String k, int d) { Integer v = all.get(k); return v == null ? d : v; }
} }
