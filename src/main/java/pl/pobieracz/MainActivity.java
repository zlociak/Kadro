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
import android.util.Log;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import com.google.android.material.color.DynamicColorsOptions;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.textfield.TextInputLayout;
import android.database.Cursor;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import java.util.List;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import androidx.transition.TransitionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.transition.MaterialFadeThrough;
import com.google.android.material.transition.MaterialSharedAxis;
import androidx.core.content.FileProvider;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.io.*;
import java.net.*;
import org.json.*;

public class MainActivity extends AppCompatActivity {
  static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
  final CookieManager cookies = new CookieManager();
  TextView link, status;
  SharedPreferences p;
  int tab = R.id.n_home;
  File pendingUpdate;

  protected void onCreate(Bundle b) {
    p = getSharedPreferences("p", 0);
    AppCompatDelegate.setDefaultNightMode(Integer.parseInt(p.getString("mode", "-1")));
    super.onCreate(b);
    String col = p.getString("color", "0");
    DynamicColorsOptions.Builder o = new DynamicColorsOptions.Builder();
    if (!col.equals("0")) o.setContentBasedSource(Color.parseColor(col));
    DynamicColors.applyToActivityIfAvailable(this, o.build());
    setContentView(R.layout.main);
    setupSettingsTabs();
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
    step = b != null ? b.getInt("step") : p.getBoolean("setup", false) || getIntent().hasExtra(Intent.EXTRA_TEXT) ? -1 : 0;
    nav.setSelectedItemId(step >= 0 ? R.id.n_cfg : b == null ? R.id.n_home : b.getInt("tab"));
    show(nav.getSelectedItemId());
    findViewById(R.id.done).setOnClickListener(v -> {
      if (step < 2) step++;
      else { step = -1; p.edit().putBoolean("setup", true).apply(); nav.setSelectedItemId(R.id.n_home); }
      wizard();
    });
    wizard();
    for (int id : new int[]{R.id.gallery, R.id.instant}) {
      CompoundButton sw = findViewById(id);
      String key = id == R.id.gallery ? "gallery" : "instant";
      sw.setChecked(p.getBoolean(key, false));
      sw.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean(key, on).apply());
    }
    check(R.id.icons, p.getString("icon", "0"));
    each(R.id.icons, v -> { p.edit().putString("icon", (String) v.getTag()).apply(); icon((String) v.getTag()); });
    findViewById(R.id.go).setOnClickListener(v -> { both = ((Checkable) findViewById(R.id.both)).isChecked(); start(((Checkable) findViewById(R.id.audio)).isChecked()); });
    findViewById(R.id.files).setOnClickListener(v -> startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)));
    findViewById(R.id.check).setOnClickListener(v -> updates(true));
    findViewById(R.id.about_source).setOnClickListener(v -> {
      try {
        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + REPO)));
      } catch (ActivityNotFoundException e) {
        Log.e("Kadro", "No app can open the project link", e);
        toast(R.string.about_open_fail);
      }
    });
    try {
      android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
      ((TextView) findViewById(R.id.about_version)).setText(getString(R.string.about_version, info.versionName));
    } catch (android.content.pm.PackageManager.NameNotFoundException e) {
      Log.e("Kadro", "Unable to read app version", e);
      findViewById(R.id.about_version).setVisibility(View.GONE);
    }
    if (b == null) updates(false);
    if (b == null) shared(getIntent());
  }

  protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); b.putInt("step", step); }
  protected void onNewIntent(Intent i) { super.onNewIntent(i); shared(i); ((BottomNavigationView) findViewById(R.id.nav)).setSelectedItemId(R.id.n_home); }
  protected void onResume() {
    super.onResume();
    if (pendingUpdate == null) return;
    if (getPackageManager().canRequestPackageInstalls()) {
      File f = pendingUpdate;
      pendingUpdate = null;
      openInstaller(f);
    } else {
      pendingUpdate = null;
      toast(R.string.upfail);
    }
  }
  public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f && p.getBoolean("auto", false) && link.length() == 0) paste(); }

  void shared(Intent i) { String t = i.getStringExtra(Intent.EXTRA_TEXT); if (t == null) return; link.setText(t); View go = findViewById(R.id.go); if (p.getBoolean("instant", false) && go.isEnabled()) go.post(go::performClick); }
  void paste() {
    ClipData c = getSystemService(ClipboardManager.class).getPrimaryClip();
    if (c != null) { String u = String.join(" ", Tt.links(c.getItemAt(0).coerceToText(this).toString())); if (!u.isEmpty()) link.setText(u); }
  }
  void check(int group, String tag) { View v = findViewById(group).findViewWithTag(tag); if (v != null) ((Checkable) v).setChecked(true); }
  void each(int group, View.OnClickListener l) { ViewGroup g = findViewById(group); for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setOnClickListener(l); }
  int step = -1;
  boolean both;

  static final String REPO = "zlociak/Kadro";

  void setupSettingsTabs() {
    TabLayout tabs = findViewById(R.id.settings_tabs);
    tabs.addTab(tabs.newTab().setText(R.string.settings_general).setIcon(R.drawable.ic_globe));
    tabs.addTab(tabs.newTab().setText(R.string.settings_appearance).setIcon(R.drawable.ic_palette));
    tabs.addTab(tabs.newTab().setText(R.string.settings_info).setIcon(R.drawable.ic_fg));
    tabs.selectTab(tabs.getTabAt(Math.max(0, Math.min(2, p.getInt("settings_tab", 0)))));
    tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
      public void onTabSelected(TabLayout.Tab tab) {
        if (step < 0) {
          p.edit().putInt("settings_tab", tab.getPosition()).apply();
          showSettingsPage(tab.getPosition());
        }
      }
      public void onTabUnselected(TabLayout.Tab tab) {}
      public void onTabReselected(TabLayout.Tab tab) {
        if (step < 0) ((ScrollView) findViewById(R.id.prefs_scroll)).smoothScrollTo(0, 0);
      }
    });
  }

  void showSettingsPage(int page) {
    TransitionManager.beginDelayedTransition(findViewById(R.id.settings_content), new MaterialFadeThrough());
    boolean general = page == 0;
    boolean appearance = page == 1;
    boolean info = page == 2;
    for (int id : new int[]{R.id.c_lang, R.id.auto, R.id.wifi, R.id.gallery, R.id.instant, R.id.check})
      vis(id, general);
    for (int id : new int[]{R.id.c_theme, R.id.c_color, R.id.c_icon})
      vis(id, appearance);
    vis(R.id.c_about, info);
    vis(R.id.welcome, false);
    vis(R.id.done, false);
    ((ScrollView) findViewById(R.id.prefs_scroll)).smoothScrollTo(0, 0);
  }

  void toast(int text) { runOnUiThread(() -> Toast.makeText(this, text, Toast.LENGTH_LONG).show()); }

  void updates(boolean manual) {
    new Thread(() -> {
      try (InputStream in = new URL("https://api.github.com/repos/" + REPO + "/releases/latest").openStream()) {
        JSONObject j = new JSONObject(new java.util.Scanner(in, "UTF-8").useDelimiter("\\A").next());
        String tag = j.getString("tag_name");
        if (!tag.matches("v[0-9]+")) throw new IOException("invalid release tag");
        int n = Integer.parseInt(tag.substring(1));
        JSONArray assets = j.getJSONArray("assets");
        String downloadUrl = null;
        for (int i = 0; i < assets.length(); i++) {
          JSONObject asset = assets.getJSONObject(i);
          if ("Kadro.apk".equals(asset.getString("name"))) {
            downloadUrl = asset.getString("browser_download_url");
            break;
          }
        }
        if (downloadUrl == null) throw new IOException("APK asset not found");
        final String url = downloadUrl;
        if (!url.startsWith("https://github.com/" + REPO + "/")) throw new IOException("url");
        android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
        long installedVersion = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
            ? info.getLongVersionCode() : info.versionCode;
        if (100 + n <= installedVersion) {
          if (manual) toast(R.string.latest);
          return;
        }
        runOnUiThread(() -> {
          if (isFinishing() || isDestroyed()) return;
          new MaterialAlertDialogBuilder(this).setTitle(R.string.newver).setMessage("Kadro " + n)
              .setPositiveButton(R.string.update, (d, w) -> install(url))
              .setNegativeButton(android.R.string.cancel, null).show();
        });
      } catch (Exception e) {
        Log.e("Kadro", "Update check failed", e);
        if (manual) toast(R.string.upfail);
      }
    }).start();
  }

  void install(String url) {
    toast(R.string.wait);
    new Thread(() -> {
      File f = new File(getCacheDir(), "update.apk");
      try (InputStream in = new URL(url).openStream()) {
        long bytes = Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
        if (bytes == 0) throw new IOException("empty APK");
        runOnUiThread(() -> openInstaller(f));
      } catch (Exception e) {
        Log.e("Kadro", "Update download failed", e);
        toast(R.string.upfail);
      }
    }).start();
  }

  void openInstaller(File f) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
      pendingUpdate = f;
      startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
          Uri.parse("package:" + getPackageName())));
      return;
    }
    Uri u = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
    startActivity(new Intent(Intent.ACTION_VIEW)
        .setDataAndType(u, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
  }

  void vis(int id, boolean on) { findViewById(id).setVisibility(on ? View.VISIBLE : View.GONE); }
  void wizard() {
    if (step >= 0)
      TransitionManager.beginDelayedTransition(findViewById(R.id.root), new MaterialSharedAxis(MaterialSharedAxis.X, true));
    vis(R.id.welcome, step == 0);
    vis(R.id.settings_tabs, step < 0);
    vis(R.id.done, step >= 0);
    vis(R.id.nav, step < 0);
    vis(R.id.title, step < 0);
    if (step < 0) {
      showSettingsPage(p.getInt("settings_tab", 0));
    } else {
      vis(R.id.c_lang, step == 1);
      for (int id : new int[]{R.id.c_theme, R.id.c_color, R.id.c_icon}) vis(id, step == 2);
      for (int id : new int[]{R.id.auto, R.id.wifi, R.id.gallery, R.id.instant, R.id.check}) vis(id, step == 2);
      vis(R.id.c_about, false);
    }
    ((Button) findViewById(R.id.done)).setText(step < 2 ? R.string.next : R.string.done);
  }
  void icon(String tag) {
    for (int i = 0; i < 3; i++)
      getPackageManager().setComponentEnabledSetting(new ComponentName(this, getPackageName() + ".Icon" + i), tag.equals("" + i) ? 1 : 2, PackageManager.DONT_KILL_APP);
  }
  String dir(String n) {
    if (!p.getBoolean("gallery", false)) return Environment.DIRECTORY_DOWNLOADS;
    return n.endsWith(".mp4") ? Environment.DIRECTORY_MOVIES : n.endsWith(".mp3") ? Environment.DIRECTORY_MUSIC : Environment.DIRECTORY_PICTURES;
  }
  void thumb(Bitmap bm) {
    ImageView v = findViewById(R.id.thumb);
    v.setImageBitmap(bm);
    v.setVisibility(View.VISIBLE);
    v.setAlpha(0f); v.setScaleX(.85f); v.setScaleY(.85f);
    v.animate().alpha(1).scaleX(1).scaleY(1).setDuration(450);
  }

  void show(int id) {
    TransitionManager.beginDelayedTransition(findViewById(R.id.root), new MaterialFadeThrough());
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
        ((MaterialButton) row).setIconResource(title.endsWith(".mp3") ? R.drawable.ic_audio : title.endsWith(".mp4") ? R.drawable.ic_video : R.drawable.ic_image);
        row.setAlpha(0); row.setTranslationY(60);
        row.animate().alpha(1).translationY(0).setStartDelay(Math.min(list.getChildCount(), 10) * 40L);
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
    try (InputStream in = new URL(item.getJSONObject("video").getString("cover")).openStream()) {
      Bitmap bm = BitmapFactory.decodeStream(in);
      runOnUiThread(() -> thumb(bm));
    } catch (Exception ignored) { }
    String name = item.getJSONObject("author").getString("uniqueId") + "_" + item.getString("id");
    if (audio || both) save(item.getJSONObject("music").getString("playUrl"), name + ".mp3");
    if (!audio && item.has("imagePost")) {
      JSONArray a = item.getJSONObject("imagePost").getJSONArray("images");
      for (int i = 0; i < a.length(); i++)
        save(a.getJSONObject(i).getJSONObject("imageURL").getJSONArray("urlList").getString(0), name + "_" + (i + 1) + ".jpg");
    }
    else if (!audio) save(item.getJSONObject("video").getString("playAddr"), name + ".mp4");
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
        .setDestinationInExternalPublicDir(dir(name), "Kadro/" + name);
    if (Uri.parse(url).getHost().endsWith(".tiktok.com")) {
      StringBuilder s = new StringBuilder();
      for (HttpCookie k : cookies.getCookieStore().getCookies()) if (k.getDomain() != null && k.getDomain().endsWith("tiktok.com")) s.append(k.getName()).append('=').append(k.getValue()).append("; ");
      r.addRequestHeader("Cookie", s.toString());
    }
    getSystemService(DownloadManager.class).enqueue(r);
  }
}
