package pl.pobieracz;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;
public class PasteTile extends TileService {
  @Override public void onClick() {
    Intent i = new Intent(this, MainActivity.class).setAction("pl.pobieracz.PASTE").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE));
    else startActivityAndCollapse(i);
  }
}
