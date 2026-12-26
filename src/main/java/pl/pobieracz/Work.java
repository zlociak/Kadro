package pl.pobieracz;
import android.app.*;
import android.content.*;
import android.os.*;
import androidx.core.app.NotificationCompat;
public class Work extends Service {
  private static int active;
  private static Work self;
  private static final Handler main = new Handler(Looper.getMainLooper());
  static void begin(Context c) {
    Context a = c.getApplicationContext();
    main.post(() -> {
      active++;
      try { androidx.core.content.ContextCompat.startForegroundService(a, new Intent(a, Work.class)); }
      catch (Exception e) { android.util.Log.w("Kadro", "no background service", e); }
    });
  }
  static void end(Context c, boolean ok) {
    Context a = c.getApplicationContext();
    main.post(() -> {
      active = Math.max(0, active - 1);
      try { a.getSystemService(NotificationManager.class).notify(ok ? 2 : 3, note(a, ok ? R.string.bg_ok : R.string.bg_fail, false)); }
      catch (Exception e) { android.util.Log.w("Kadro", "notification", e); }
      if (active == 0 && self != null) self.stopSelf();
    });
  }
  static Notification note(Context c, int text, boolean ongoing) {
    if (Build.VERSION.SDK_INT >= 26) c.getSystemService(NotificationManager.class)
        .createNotificationChannel(new NotificationChannel("dl", "Kadro", NotificationManager.IMPORTANCE_LOW));
    PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
    return new NotificationCompat.Builder(c, "dl").setSmallIcon(R.drawable.ic_dl).setContentTitle("Kadro")
        .setContentText(c.getString(text)).setContentIntent(open).setOngoing(ongoing).setAutoCancel(!ongoing).build();
  }
  @Override public int onStartCommand(Intent i, int flags, int id) {
    self = this;
    startForeground(1, note(this, R.string.bg, true));
    if (active == 0) stopSelf();
    return START_NOT_STICKY;
  }
  @Override public void onDestroy() { self = null; super.onDestroy(); }
  @Override public IBinder onBind(Intent i) { return null; }
}
