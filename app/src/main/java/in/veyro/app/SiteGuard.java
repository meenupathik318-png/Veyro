package in.veyro.app;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import in.veyro.core.DnsFilter;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Website blocking during focus. Android calls it a VPN, but nothing goes to any server: only name lookups pass through here, on the phone. Names on your
 * block list get "no such site", the rest go to your normal network. Pages and downloads never touch it.
 */
public final class SiteGuard extends VpnService {
    private static final String HERE = "10.111.222.1", DNS = "10.111.222.2";
    static volatile boolean running;
    private ParcelFileDescriptor tunnel;
    private ThreadPoolExecutor pool;
    private ParcelFileDescriptor[] bell;                                                  // rung to wake the reader when it has to stop

    static boolean allowed(Context c) { return VpnService.prepare(c) == null; }
    static void update(Context c) {
        App a = App.get();
        boolean want = a.prefs.getBoolean("block_sites", false) && a.focus.status().blocking && a.focus.hasBlockedSites();
        if (want == running) return;
        try {
            if (want && allowed(c)) c.startService(new Intent(c, SiteGuard.class)); else if (running) c.startService(new Intent(c, SiteGuard.class).setAction("stop"));
        } catch (IllegalStateException e) { android.util.Log.w("Veyro", "Website blocking couldn't start now", e); }
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && "stop".equals(i.getAction())) { close(); stopSelf(); return START_NOT_STICKY; }
        if (tunnel != null) return START_NOT_STICKY;
        try {
            Builder b = new Builder().setSession("Veyro website blocking").addAddress(HERE, 30).addDnsServer(DNS).addRoute(DNS, 32).setBlocking(false).setMtu(1500);
            if (android.os.Build.VERSION.SDK_INT >= 29) b.setMetered(false);
            b.allowFamily(android.system.OsConstants.AF_INET).allowFamily(android.system.OsConstants.AF_INET6);
            tunnel = b.establish();
        } catch (RuntimeException e) { android.util.Log.w("Veyro", "Website blocking failed", e); }
        if (tunnel == null) { stopSelf(); return START_NOT_STICKY; }
        try { bell = ParcelFileDescriptor.createPipe(); } catch (IOException e) { close(); stopSelf(); return START_NOT_STICKY; }
        running = true;
        pool = new ThreadPoolExecutor(1, 8, 20, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(64), new ThreadPoolExecutor.DiscardOldestPolicy());
        pool.setCorePoolSize(4);
        pool.allowCoreThreadTimeOut(true);
        final ParcelFileDescriptor t = tunnel, b = bell[0];
        new Thread("lookups") { @Override public void run() { serve(t, b); } }.start();
        return START_NOT_STICKY;
    }

    private void serve(ParcelFileDescriptor t, ParcelFileDescriptor ring) {
        byte[] buf = new byte[4096];
        final FileOutputStream out = new FileOutputStream(t.getFileDescriptor());
        try (FileInputStream in = new FileInputStream(t.getFileDescriptor())) {
            android.system.StructPollfd a = new android.system.StructPollfd(), r = new android.system.StructPollfd();
            a.fd = t.getFileDescriptor(); r.fd = ring.getFileDescriptor();
            a.events = r.events = (short) android.system.OsConstants.POLLIN;
            while (true) {
                android.system.Os.poll(new android.system.StructPollfd[]{a, r}, -1);
                if (r.revents != 0) break;                                                // asked to stop
                int n = a.revents == 0 ? 0 : in.read(buf);
                if (n < 0) break;
                final byte[] q = DnsFilter.query(buf, n);
                String name = q == null ? null : DnsFilter.name(q);
                if (name == null) continue;
                final byte[] p = java.util.Arrays.copyOf(buf, 60);
                if (App.get().focus.isSiteBlocked(name)) write(out, DnsFilter.packet(p, DnsFilter.refusal(q)));
                else pool.execute(new Runnable() { @Override public void run() { byte[] a = ask(q); if (a != null) write(out, DnsFilter.packet(p, a)); } });
            }
        } catch (IOException | android.system.ErrnoException | RuntimeException e) { android.util.Log.i("Veyro", "Website blocking ended: " + e); }
        finally { try { t.close(); ring.close(); } catch (IOException ignored) { } }           // only now does the phone go back to normal lookups
    }
    private static void write(FileOutputStream out, byte[] p) { synchronized (out) { try { out.write(p); } catch (IOException ignored) { } } }

    /** Passes a lookup on to the network's own name server. */
    private byte[] ask(byte[] q) {
        for (InetAddress server : servers()) {
            try (DatagramSocket s = new DatagramSocket()) {
                if (!protect(s)) return null;
                s.setSoTimeout(3000);
                s.send(new DatagramPacket(q, q.length, server, 53));
                byte[] b = new byte[1452];
                DatagramPacket r = new DatagramPacket(b, b.length);
                s.receive(r);
                if (r.getLength() >= 12 && b[0] == q[0] && b[1] == q[1]) return java.util.Arrays.copyOf(b, r.getLength());
            } catch (IOException ignored) { }
        }
        return null;
    }
    private java.util.List<InetAddress> servers() {
        java.util.List<InetAddress> l = new java.util.ArrayList<>();
        ConnectivityManager m = getSystemService(ConnectivityManager.class);
        for (android.net.Network n : m.getAllNetworks()) {
            android.net.NetworkCapabilities c = m.getNetworkCapabilities(n);
            LinkProperties p = m.getLinkProperties(n);
            if (c == null || p == null || c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) || !c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue;
            for (InetAddress a : p.getDnsServers()) if (!l.contains(a)) { if (a instanceof Inet4Address) l.add(0, a); else l.add(a); }
        }
        return l;
    }

    private void close() {
        running = false;
        ParcelFileDescriptor t = tunnel;
        tunnel = null;
        if (bell != null) { try { bell[1].close(); } catch (IOException ignored) { } bell = null; }
        else if (t != null) try { t.close(); } catch (IOException ignored) { }
        if (pool != null) pool.shutdownNow();
    }
    @Override public void onRevoke() { close(); super.onRevoke(); }
    @Override public void onDestroy() { close(); super.onDestroy(); }
}
