package in.veyro.app;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;

/** Android's own "allow screen capture?" question. You're asked every time, and one picture is taken. */
public final class LookActivity extends Activity {
    static void start(android.content.Context from, String question) {
        from.startActivity(new Intent(from, LookActivity.class).putExtra("question", question).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        if (from instanceof MainActivity) ((Activity) from).moveTaskToBack(true); else if (from instanceof TalkActivity) ((Activity) from).finish(); else if (Companion.sheet() != null) Companion.shut();
    }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) return;
        MediaProjectionManager m = getSystemService(MediaProjectionManager.class);
        startActivityForResult(Build.VERSION.SDK_INT >= 34 ? m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()) : m.createScreenCaptureIntent(), 1);
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (result == RESULT_OK && data != null) startForegroundService(new Intent(this, Look.class).putExtra("data", data).putExtra("question", getIntent().getStringExtra("question")));
        else TalkActivity.answer(this, "Okay, I won't look.", false);
        finish();
        overridePendingTransition(0, 0);
    }
}
