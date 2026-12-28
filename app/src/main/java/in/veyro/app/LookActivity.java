package in.veyro.app;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;

/** Android's own "allow screen capture?" question. You're asked every time: for one picture, or for as long as the conversation lasts. */
public final class LookActivity extends Activity {
    static void start(android.content.Context from, String question) {
        from.startActivity(new Intent(from, LookActivity.class).putExtra("question", question).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        if (from instanceof MainActivity) ((Activity) from).moveTaskToBack(true); else if (from instanceof TalkActivity) ((Activity) from).finish(); else if (Companion.sheet() != null) Companion.shut();
    }
    /** For a live conversation. */
    static void stay(android.content.Context from) {
        try { from.startActivity(new Intent(from, LookActivity.class).putExtra("stay", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { Talk.allowed(false); }
    }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) return;
        MediaProjectionManager m = getSystemService(MediaProjectionManager.class);
        startActivityForResult(Build.VERSION.SDK_INT >= 34 ? m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()) : m.createScreenCaptureIntent(), 1);
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        boolean stay = getIntent().getBooleanExtra("stay", false);
        if (result == RESULT_OK && data != null) startForegroundService(new Intent(this, Look.class).putExtra("data", data).putExtra("stay", stay).putExtra("question", getIntent().getStringExtra("question")));
        else if (stay) { Eyes.refused = true; Talk.allowed(false); } else TalkActivity.answer(this, "Okay, I won't look.", false);
        finish();
        overridePendingTransition(0, 0);
    }
}
