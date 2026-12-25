package in.veyro.core;

import java.util.Arrays;

/** The packet side of website blocking: reads a name lookup out of an IPv4/UDP packet and writes an answer back into one. */
public final class DnsFilter {
    private DnsFilter() {}
    private static int u16(byte[] b, int i) { return (b[i] & 255) << 8 | b[i + 1] & 255; }
    private static void u16(byte[] b, int i, int v) { b[i] = (byte) (v >> 8); b[i + 1] = (byte) v; }

    /** The DNS question inside the packet, or null if it isn't one. */
    public static byte[] query(byte[] p, int n) {
        if (n < 28 || (p[0] & 0xf0) != 0x40 || p[9] != 17) return null;
        int ip = (p[0] & 15) * 4;
        if (ip < 20 || n < ip + 8 + 12 || u16(p, ip + 2) != 53 || (u16(p, 6) & 0x3fff) != 0) return null;
        int len = u16(p, ip + 4) - 8;
        return len < 12 || ip + 8 + len > n ? null : Arrays.copyOfRange(p, ip + 8, ip + 8 + len);
    }

    /** "m.youtube.com" from a DNS question; null if it's malformed. */
    public static String name(byte[] q) {
        if (q.length < 17 || u16(q, 4) != 1) return null;
        StringBuilder b = new StringBuilder();
        int i = 12;
        while (i < q.length && q[i] != 0) {
            int len = q[i] & 255;
            if (len > 63 || i + 1 + len >= q.length || b.length() > 253) return null;
            if (b.length() > 0) b.append('.');
            for (int k = 1; k <= len; k++) b.append((char) (q[i + k] & 255));
            i += len + 1;
        }
        return i >= q.length ? null : b.toString().toLowerCase(java.util.Locale.ROOT);
    }

    /** "There is no such site", for a blocked name. */
    public static byte[] refusal(byte[] q) {
        int end = 12;
        while (q[end] != 0) end += (q[end] & 255) + 1;
        byte[] r = Arrays.copyOf(q, end + 5);
        r[2] = (byte) (0x80 | q[2] & 0x79);
        r[3] = (byte) 0x83;
        u16(r, 6, 0); u16(r, 8, 0); u16(r, 10, 0);
        return r;
    }

    /** Wraps a DNS answer in a packet that goes back to whoever asked. */
    public static byte[] packet(byte[] asked, byte[] answer) {
        int ip = (asked[0] & 15) * 4;
        byte[] p = new byte[28 + answer.length];
        p[0] = 0x45;
        u16(p, 2, p.length);
        p[8] = 64;
        p[9] = 17;
        System.arraycopy(asked, 16, p, 12, 4);
        System.arraycopy(asked, 12, p, 16, 4);
        int sum = 0;
        for (int i = 0; i < 20; i += 2) sum += u16(p, i);
        while (sum > 0xffff) sum = (sum & 0xffff) + (sum >> 16);
        u16(p, 10, ~sum & 0xffff);
        u16(p, 20, 53);
        System.arraycopy(asked, ip, p, 22, 2);
        u16(p, 24, 8 + answer.length);                                                    // checksum 0: allowed for UDP over IPv4
        System.arraycopy(answer, 0, p, 28, answer.length);
        return p;
    }
}
