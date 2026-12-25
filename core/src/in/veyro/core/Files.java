package in.veyro.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** One small JSON file, replaced in one step so a crash or a dead battery never leaves half a file. */
final class Files {
    private Files() {}

    static Map<String, Object> read(File f) {
        if (f == null || !f.exists()) return new LinkedHashMap<>();
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
            return Json.object(b.toString("UTF-8"));
        } catch (IOException | IllegalArgumentException e) {
            f.renameTo(new File(f.getPath() + ".broken"));              // keep it; start clean
            return new LinkedHashMap<>();
        }
    }

    static void write(File f, Object data) {
        if (f == null) return;
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(Json.write(data).getBytes("UTF-8"));
            out.getFD().sync();
        } catch (IOException e) { throw new IllegalStateException("Couldn't save: " + e.getMessage(), e); }
        if (!tmp.renameTo(f)) throw new IllegalStateException("Couldn't save " + f.getName());
    }
}
