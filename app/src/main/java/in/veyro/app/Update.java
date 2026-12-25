package in.veyro.app;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/** Looks at most twice a day whether there's a newer Veyro, and then says so on the first page. Only the number is fetched; installing is always your own tap. */
final class Update {
    private Update() {}
    static String at = "https://raw.githubusercontent.com/meenupathik318-png/Veyro/main/download/version.txt";      // tests point this elsewhere
    static final String GET = BuildConfig.HANDS ? "https://github.com/meenupathik318-png/Veyro#install" : "https://github.com/meenupathik318-png/Veyro/raw/main/download/Veyro.apk";

    /** The newer version's number, or "". */
    static String ready() { String v = App.get().prefs.getString("newest", ""); return newer(v, BuildConfig.VERSION_NAME) ? v : ""; }
    static boolean newer(String a, String b) {
        if (!a.matches("\\d+(?:\\.\\d+)*")) return false;
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) { int p = i < x.length ? Integer.parseInt(x[i]) : 0, q = i < y.length ? Integer.parseInt(y[i]) : 0; if (p != q) return p > q; }
        return false;
    }
    static void check() {
        final App a = App.get();
        long now = System.currentTimeMillis();
        if (!a.prefs.getBoolean("updates", true) || now - a.prefs.getLong("update_looked", 0) < 12 * 3_600_000L) return;
        a.prefs.edit().putLong("update_looked", now).apply();
        App.WORK.execute(new Runnable() { @Override public void run() {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(at).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                String v;
                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) { v = String.valueOf(r.readLine()).trim(); } finally { c.disconnect(); }
                if (v.length() < 12 && v.matches("\\d+(?:\\.\\d+)*")) { a.prefs.edit().putString("newest", v).apply(); a.tell(); }
            } catch (java.io.IOException e) { a.prefs.edit().putLong("update_looked", 0).apply(); }      // offline: next time
        } });
    }
}
