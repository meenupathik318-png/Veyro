package in.veyro.app;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

/** The "Talk to Veyro" button in the notification shade. */
public final class TalkTile extends TileService {
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Override public void onClick() {
        Intent i = new Intent(this, TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 9, i, PendingIntent.FLAG_IMMUTABLE)); else startActivityAndCollapse(i);
    }
}
