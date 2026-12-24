package pl.pobieracz;
import android.app.DownloadManager;
import android.content.*;
import android.net.Uri;
import android.os.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.color.DynamicColors;
import android.view.*;
import android.widget.*;
import android.graphics.Color;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import com.google.android.material.color.DynamicColorsOptions;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.textfield.TextInputLayout;
import android.database.Cursor;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.List;
import java.io.*;
import java.net.*;
import org.json.*;

public class MainActivity extends AppCompatActivity {
  static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
  final CookieManager cookies = new CookieManager();
  TextView link, status;
  SharedPreferences p;
  int tab = R.id.n_home;

  protected void onCreate(Bundle b) {
    p = getSharedPreferences("p", 0);
    AppCompatDelegate.setDefaultNightMode(Integer.parseInt(p.getString("mode", "-1")));
    super.onCreate(b);
    String col = p.getString("color", "0");
    DynamicColorsOptions.Builder o = new DynamicColorsOptions.Builder();
    if (!col.equals("0")) o.setContentBasedSource(Color.parseColor(col));
    DynamicColors.applyToActivityIfAvailable(this, o.build());
    setContentView(R.layout.main);
    CookieHandler.setDefault(cookies);
    link = findViewById(R.id.link);
    status = findViewById(R.id.status);
    ((TextInputLayout) findViewById(R.id.box)).setEndIconOnClickListener(v -> paste());
    check(R.id.kind, "v");
    check(R.id.langs, getString(R.string.code));
    check(R.id.mode, p.getString("mode", "-1"));
    check(R.id.colors, col);
    each(R.id.langs, v -> AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags((String) v.getTag())));
    each(R.id.mode, v -> { p.edit().putString("mode", (String) v.getTag()).apply(); AppCompatDelegate.setDefaultNightMode(Integer.parseInt((String) v.getTag())); });
    each(R.id.colors, v -> { p.edit().putString("color", (String) v.getTag()).apply(); recreate(); });
    CompoundButton auto = findViewById(R.id.auto);
    auto.setChecked(p.getBoolean("auto", false));
    auto.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("auto", on).apply());
    CompoundButton wifi = findViewById(R.id.wifi);
    wifi.setChecked(p.getBoolean("wifi", false));
    wifi.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("wifi", on).apply());
    findViewById(R.id.cap).setOnClickListener(v -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("", captions.toString().trim())));
    BottomNavigationView nav = findViewById(R.id.nav);
    nav.setOnItemSelectedListener(i -> { show(i.getItemId()); return true; });
    findViewById(R.id.done).setOnClickListener(v -> { p.edit().putBoolean("setup", true).apply(); v.setVisibility(View.GONE); nav.setSelectedItemId(R.id.n_home); });
    boolean setup = p.getBoolean("setup", false);
    findViewById(R.id.done).setVisibility(setup ? View.GONE : View.VISIBLE);
    int first = setup || getIntent().hasExtra(Intent.EXTRA_TEXT) ? R.id.n_home : R.id.n_cfg;
    nav.setSelectedItemId(b == null ? first : b.getInt("tab"));
    show(nav.getSelectedItemId());
    findViewById(R.id.go).setOnClickListener(v -> start(((Checkable) findViewById(R.id.audio)).isChecked()));
    findViewById(R.id.files).setOnClickListener(v -> startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)));
    if (b == null) shared(getIntent());
  }

  protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); }
  protected void onNewIntent(Intent i) { super.onNewIntent(i); shared(i); ((BottomNavigationView) findViewById(R.id.nav)).setSelectedItemId(R.id.n_home); }
  public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f && p.getBoolean("auto", false) && link.length() == 0) paste(); }

  void shared(Intent i) { String t = i.getStringExtra(Intent.EXTRA_TEXT); if (t != null) link.setText(t); }
  void paste() {
    ClipData c = getSystemService(ClipboardManager.class).getPrimaryClip();
    if (c != null) { String u = String.join(" ", Tt.links(c.getItemAt(0).coerceToText(this).toString())); if (!u.isEmpty()) link.setText(u); }
  }
  void check(int group, String tag) { View v = findViewById(group).findViewWithTag(tag); if (v != null) ((Checkable) v).setChecked(true); }
  void each(int group, View.OnClickListener l) { ViewGroup g = findViewById(group); for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setOnClickListener(l); }
  void show(int id) {
    tab = id;
    findViewById(R.id.hist).setVisibility(id == R.id.n_hist ? View.VISIBLE : View.GONE);
    if (id == R.id.n_hist) history();
    findViewById(R.id.home).setVisibility(id == R.id.n_home ? View.VISIBLE : View.GONE);
    findViewById(R.id.prefs).setVisibility(id == R.id.n_cfg ? View.VISIBLE : View.GONE);
  }
  void busy(boolean on) { findViewById(R.id.busy).setVisibility(on ? View.VISIBLE : View.INVISIBLE); findViewById(R.id.go).setEnabled(!on); }

  final StringBuffer captions = new StringBuffer();

  void history() {
    LinearLayout list = findViewById(R.id.list);
    list.removeAllViews();
    DownloadManager dm = getSystemService(DownloadManager.class);
    try (Cursor c = dm.query(new DownloadManager.Query())) {
      while (c.moveToNext()) {
        long id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
        String title = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
        Button row = (Button) getLayoutInflater().inflate(R.layout.row, list, false);
        row.setText(title);
        row.setOnClickListener(v -> item(dm, id, title));
        list.addView(row);
      }
    }
    if (list.getChildCount() == 0) { TextView t = new TextView(this); t.setText(R.string.empty); list.addView(t); }
  }

  void item(DownloadManager dm, long id, String title) {
    String[] actions = {getString(R.string.open), getString(R.string.share), getString(R.string.del)};
    new MaterialAlertDialogBuilder(this).setTitle(title).setItems(actions, (d, i) -> {
      if (i == 2) { dm.remove(id); history(); return; }
      Uri u = dm.getUriForDownloadedFile(id);
      if (u == null) { Toast.makeText(this, R.string.later, Toast.LENGTH_SHORT).show(); return; }
      String type = dm.getMimeTypeForDownloadedFile(id);
      Intent in = i == 0 ? new Intent(Intent.ACTION_VIEW).setDataAndType(u, type)
          : new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, u);
      in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      try { startActivity(Intent.createChooser(in, title)); } catch (ActivityNotFoundException e) { status.setText(e.getMessage()); }
    }).show();
  }

  void start(boolean audio) {
    List<String> urls = Tt.links(link.getText().toString());
    if (urls.isEmpty()) { status.setText(R.string.bad); return; }
    busy(true);
    status.setText(R.string.wait);
    captions.setLength(0);
    new Thread(() -> {
      int done = 0;
      StringBuilder log = new StringBuilder();
      for (String url : urls) {
        try { log.append("\n@").append(fetch(url, audio)); done++; }
        catch (Exception e) { log.append('\n').append(getString(R.string.fail)).append(' ').append(url); }
      }
      String out = done + "/" + urls.size() + (done > 0 ? " · " + getString(R.string.ok) : "") + log;
      runOnUiThread(() -> {
        busy(false);
        status.setText(out);
        findViewById(R.id.cap).setVisibility(captions.toString().trim().isEmpty() ? View.GONE : View.VISIBLE);
      });
    }).start();
  }

  String fetch(String url, boolean audio) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setRequestProperty("User-Agent", UA);
    c.setConnectTimeout(15000);
    c.setReadTimeout(15000);
    ByteArrayOutputStream buf = new ByteArrayOutputStream();
    try (InputStream in = c.getInputStream()) {
      byte[] part = new byte[8192];
      for (int n; (n = in.read(part)) > 0; ) buf.write(part, 0, n);
    }
    String data = Tt.json(buf.toString("UTF-8"));
    if (data == null) throw new IOException("no data");
    JSONObject item = new JSONObject(data).getJSONObject("__DEFAULT_SCOPE__")
        .getJSONObject("webapp.video-detail").getJSONObject("itemInfo").getJSONObject("itemStruct");
    String name = item.getJSONObject("author").getString("uniqueId") + "_" + item.getString("id");
    if (audio) save(item.getJSONObject("music").getString("playUrl"), name + ".mp3");
    else if (item.has("imagePost")) {
      JSONArray a = item.getJSONObject("imagePost").getJSONArray("images");
      for (int i = 0; i < a.length(); i++)
        save(a.getJSONObject(i).getJSONObject("imageURL").getJSONArray("urlList").getString(0), name + "_" + (i + 1) + ".jpg");
    } else save(item.getJSONObject("video").getString("playAddr"), name + ".mp4");
    captions.append(item.optString("desc")).append('\n');
    return item.getJSONObject("author").getString("uniqueId");
  }

  void save(String url, String name) {
    DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url))
        .addRequestHeader("User-Agent", UA)
        .addRequestHeader("Referer", "https://www.tiktok.com/")
        .setTitle(name)
        .setAllowedOverMetered(!p.getBoolean("wifi", false))
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Kadro/" + name);
    if (Uri.parse(url).getHost().endsWith(".tiktok.com")) {
      StringBuilder s = new StringBuilder();
      for (HttpCookie k : cookies.getCookieStore().getCookies()) s.append(k.getName()).append('=').append(k.getValue()).append("; ");
      r.addRequestHeader("Cookie", s.toString());
    }
    getSystemService(DownloadManager.class).enqueue(r);
  }
}
