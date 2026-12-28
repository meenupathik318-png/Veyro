package in.veyro.app;

import android.app.Activity;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import java.io.File;
import java.io.InputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** One photo of a page: from the camera, or one you already have. It's shrunk, used for what you asked, and deleted. */
public final class Photo extends Activity {
    /** Where the camera app puts the picture. Nothing else can be read here. */
    public static final class Box extends ContentProvider {
        static File file(Context c) { return new File(c.getCacheDir(), "photo.jpg"); }
        @Override public boolean onCreate() { return true; }
        @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws java.io.FileNotFoundException { return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.parseMode(mode)); }
        @Override public String getType(Uri u) { return "image/jpeg"; }
        @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
        @Override public Uri insert(Uri u, ContentValues v) { return null; }
        @Override public int delete(Uri u, String s, String[] a) { return 0; }
        @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    }
    private static volatile CountDownLatch waiting;
    private static volatile byte[] got;
    /** Tests put a picture here instead. */
    static volatile byte[] test;

    /** Worker thread: opens camera and gallery to choose from, and waits. Null when there was no picture. */
    static byte[] take() {
        if (test != null) return test;
        got = null;
        CountDownLatch l = waiting = new CountDownLatch(1);
        try { App.get().startActivity(new Intent(App.get(), Photo.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { return null; }
        try { l.await(4, TimeUnit.MINUTES); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        waiting = null;
        byte[] b = got;
        got = null;
        return b;
    }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) return;
        Uri to = Uri.parse("content://" + getPackageName() + ".photo/page.jpg");
        Box.file(this).delete();
        Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, to).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        cam.setClipData(android.content.ClipData.newRawUri("", to));
        Intent pick = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        Intent both = Intent.createChooser(pick, "Your page").addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        both.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{cam});
        try { startActivityForResult(both, 1); } catch (RuntimeException e) { done(null); }
    }
    @Override protected void onActivityResult(int code, int result, Intent d) {
        final Uri from = result != RESULT_OK ? null : d != null && d.getData() != null ? d.getData() : Uri.fromFile(Box.file(this));
        if (from == null) { done(null); return; }
        App.WORK.execute(() -> { byte[] b = null; try { b = shrink(from); } catch (java.io.IOException | RuntimeException e) { android.util.Log.w("Veyro", "No picture", e); } Box.file(App.get()).delete(); done(b); });
    }
    private void done(byte[] b) { got = b; CountDownLatch l = waiting; if (l != null) l.countDown(); runOnUiThread(() -> { finish(); overridePendingTransition(0, 0); }); }
    private InputStream in(Uri u) throws java.io.IOException { return "file".equals(u.getScheme()) ? new java.io.FileInputStream(u.getPath()) : getContentResolver().openInputStream(u); }
    /** At most 1600 dots on the long side, the right way up. */
    private byte[] shrink(Uri u) throws java.io.IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream i = in(u)) { BitmapFactory.decodeStream(i, null, o); }
        int most = Math.max(o.outWidth, o.outHeight);
        if (most <= 0) return null;
        o = new BitmapFactory.Options();
        for (o.inSampleSize = 1; most / (o.inSampleSize * 2) >= 1600; ) o.inSampleSize *= 2;
        Bitmap b;
        try (InputStream i = in(u)) { b = BitmapFactory.decodeStream(i, null, o); }
        if (b == null) return null;
        int turn = 0;
        try (InputStream i = in(u)) { int k = new android.media.ExifInterface(i).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1); turn = k == 6 ? 90 : k == 3 ? 180 : k == 8 ? 270 : 0; } catch (java.io.IOException ignored) { }
        if (turn != 0) { Matrix m = new Matrix(); m.setRotate(turn); b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true); }
        return Hands.jpeg(b, 1600, 82);
    }
}
