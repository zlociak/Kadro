package pl.pobieracz;

import android.app.*;
import android.content.*;
import android.os.*;
import androidx.core.app.NotificationCompat;

public class Work extends Service {
  private static int active;
  private static Work self;
  private static String currentLabel = "";
  private static final Handler main = new Handler(Looper.getMainLooper());

  static void begin(Context c) {
    begin(c, "");
  }

  static void begin(Context c, String label) {
    Context a = c.getApplicationContext();
    main.post(() -> {
      active++;
      if (label != null && !label.isEmpty()) currentLabel = label;
      try {
        androidx.core.content.ContextCompat.startForegroundService(a, new Intent(a, Work.class));
        if (self != null) {
          a.getSystemService(NotificationManager.class).notify(1, buildActiveNote(a));
        }
      } catch (Exception e) {
        android.util.Log.w("Kadro", "no background service", e);
      }
    });
  }

  static void end(Context c, boolean ok) {
    Context a = c.getApplicationContext();
    main.post(() -> {
      active = Math.max(0, active - 1);
      try {
        a.getSystemService(NotificationManager.class)
            .notify(ok ? 2 : 3, note(a, a.getString(ok ? R.string.bg_ok : R.string.bg_fail), false));
      } catch (Exception e) {
        android.util.Log.w("Kadro", "notification", e);
      }
      if (active == 0) {
        currentLabel = "";
        if (self != null) self.stopSelf();
      } else if (self != null) {
        try {
          a.getSystemService(NotificationManager.class).notify(1, buildActiveNote(a));
        } catch (Exception ignored) {}
      }
    });
  }

  private static Notification buildActiveNote(Context a) {
    String text = active > 1
        ? a.getString(R.string.bg_count, active)
        : (currentLabel.isEmpty() ? a.getString(R.string.bg) : currentLabel);
    return note(a, text, true);
  }

  static Notification note(Context c, String text, boolean ongoing) {
    if (Build.VERSION.SDK_INT >= 26) {
      c.getSystemService(NotificationManager.class)
          .createNotificationChannel(new NotificationChannel("dl", "Kadro", NotificationManager.IMPORTANCE_LOW));
    }
    PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
    return new NotificationCompat.Builder(c, "dl")
        .setSmallIcon(R.drawable.ic_dl)
        .setContentTitle("Kadro")
        .setContentText(text)
        .setContentIntent(open)
        .setOngoing(ongoing)
        .setAutoCancel(!ongoing)
        .build();
  }

  @Override public int onStartCommand(Intent i, int flags, int id) {
    self = this;
    startForeground(1, buildActiveNote(this));
    if (active == 0) stopSelf();
    return START_NOT_STICKY;
  }

  @Override public void onTimeout(int startId, int fgsType) {
    // Android 15 enforces a six-hour daily limit for dataSync foreground services.
    // The downloads are owned by the activity/yt-dlp worker, so stop only this
    // notification service and let the existing work finish or report its own state.
    stopForeground(STOP_FOREGROUND_REMOVE);
    stopSelf(startId);
    super.onTimeout(startId, fgsType);
  }

  @Override public void onDestroy() {
    self = null;
    super.onDestroy();
  }

  @Override public IBinder onBind(Intent i) {
    return null;
  }
}
