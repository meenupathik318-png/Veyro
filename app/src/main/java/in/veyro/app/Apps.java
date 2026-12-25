package in.veyro.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.telecom.TelecomManager;
import in.veyro.core.Grammar;
import in.veyro.core.Text;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The apps on this phone that have an icon. Read the first time they're needed. */
final class Apps {
    static final List<String> DISTRACTING = Arrays.asList("com.google.android.youtube", "com.instagram.android", "com.facebook.katana", "com.snapchat.android", "com.twitter.android",
            "com.reddit.frontpage", "com.netflix.mediaclient", "com.instagram.barcelona", "in.startv.hotstar", "in.startv.hotstar.jio", "com.amazon.avod.thirdpartyclient", "com.jio.media.ondemand",
            "in.mohalla.sharechat", "com.roblox.client", "com.dts.freefireth", "com.pubg.imobile", "com.supercell.clashofclans", "com.kiloo.subwaysurf");
    private final Context context;
    private Map<String, String> byPackage;                       // package -> name
    private long read;

    Apps(Context c) { context = c; }

    synchronized Map<String, String> all() {
        if (byPackage == null || System.currentTimeMillis() - read > 60_000) {
            PackageManager pm = context.getPackageManager();
            List<String[]> found = new ArrayList<>();
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
                if (!r.activityInfo.packageName.equals(context.getPackageName())) found.add(new String[]{r.activityInfo.packageName, String.valueOf(r.loadLabel(pm))});
            Collections.sort(found, new Comparator<String[]>() { @Override public int compare(String[] a, String[] b) { return a[1].compareToIgnoreCase(b[1]); } });
            byPackage = new LinkedHashMap<>();
            for (String[] f : found) if (!byPackage.containsKey(f[0])) byPackage.put(f[0], f[1]);
            read = System.currentTimeMillis();
            Grammar.learnApps(byPackage.values());
        }
        return byPackage;
    }

    String name(String pkg) { String n = all().get(pkg); return n == null ? pkg : n; }
    Drawable icon(String pkg) { try { return context.getPackageManager().getApplicationIcon(pkg); } catch (PackageManager.NameNotFoundException e) { return null; } }

    /** The package that best fits a spoken name, or null. */
    String find(String said) {
        String q = key(said);
        if (q.isEmpty()) return null;
        if (q.equals("browser") || q.equals("camera") || q.equals("phone") || q.equals("dialer") || q.equals("messages") || q.equals("gallery")) {
            String usual = usual(q);
            if (usual != null) return usual;
        }
        Map<String, String> names = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : all().entrySet()) if (!names.containsKey(key(e.getValue()))) names.put(key(e.getValue()), e.getKey());
        if (names.containsKey(q)) return names.get(q);
        String best = null;
        for (String n : names.keySet()) if (q.length() >= 3 && (n.startsWith(q) || Arrays.asList(n.split(" ")).contains(q)) && (best == null || n.length() < best.length())) best = n;
        if (best == null) best = Text.closest(q, names.keySet(), 0.8);
        return best == null ? null : names.get(best);
    }
    private static String key(String s) { return s.toLowerCase().replaceAll("[^\\p{L}\\p{N} ]", "").replaceAll("\\b(?:app|the|my)\\b", "").replaceAll("\\s+", " ").trim(); }

    private String usual(String what) {
        Intent i = what.equals("browser") ? new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")) : what.equals("camera") ? new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                : what.equals("messages") ? Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING) : what.equals("gallery") ? Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
                : new Intent(Intent.ACTION_DIAL);
        ResolveInfo r = context.getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && all().containsKey(r.activityInfo.packageName) ? r.activityInfo.packageName : null;
    }

    /** Never blocked, whatever the list says: calls, the home screen, settings and Veyro itself. */
    Set<String> untouchable() {
        Set<String> s = new HashSet<>(Arrays.asList(context.getPackageName(), "com.android.settings", "com.android.systemui", "com.android.phone", "com.android.emergency"));
        PackageManager pm = context.getPackageManager();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)) s.add(r.activityInfo.packageName);
        TelecomManager t = context.getSystemService(TelecomManager.class);
        if (t != null && t.getDefaultDialerPackage() != null) s.add(t.getDefaultDialerPackage());
        return s;
    }

    boolean open(Context from, String pkg) {
        Intent i = context.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        from.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return true;
    }
}
