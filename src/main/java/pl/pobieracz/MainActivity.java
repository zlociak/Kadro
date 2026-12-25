package pl.pobieracz;
import android.app.DownloadManager;
import android.content.*;
import android.net.Uri;
import android.os.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import com.google.android.material.color.DynamicColors;
import android.view.*;
import android.widget.*;
import android.graphics.Color;
import android.util.Log;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.google.android.material.color.DynamicColorsOptions;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.textfield.TextInputLayout;
import android.database.Cursor;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import java.util.List;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.webkit.WebSettings;
import android.view.inputmethod.EditorInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import androidx.transition.TransitionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.transition.MaterialFadeThrough;
import com.google.android.material.transition.MaterialSharedAxis;
import com.google.android.material.snackbar.Snackbar;
import androidx.core.content.FileProvider;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.io.*;
import java.net.*;
import org.json.*;

public class MainActivity extends AppCompatActivity {
  String UA;
  final CookieManager cookies = new CookieManager();
  TextView link, status;
  SharedPreferences p;
  int tab = R.id.n_home;
  File pendingUpdate;
  JSONObject pendingMedia;
  String pendingUrl;
  long activeDownloadId = -1;
  String downloadFormat = "mp4";
  String downloadQuality = "standard";
  OnBackPressedCallback downloadBackCallback;
  static final String[] LANGUAGE_TAGS = {"en", "pl", "de", "es", "fr", "uk", "it", "pt", "nl", "tr", "ru", "cs", "ja", "zh", "hi"};
  static final String[] LANGUAGE_LABELS = {
      "🇬🇧 English", "🇵🇱 Polski", "🇩🇪 Deutsch", "🇪🇸 Español", "🇫🇷 Français",
      "🇺🇦 Українська", "🇮🇹 Italiano", "🇵🇹 Português", "🇳🇱 Nederlands", "🇹🇷 Türkçe",
      "🇷🇺 Русский", "🇨🇿 Čeština", "🇯🇵 日本語", "🇨🇳 中文", "🇮🇳 हिन्दी"
  };
  static final String FILES_PACKAGE = "com.google.android.apps.nbu.files";

  protected void onCreate(Bundle b) {
    p = getSharedPreferences("p", 0);
    String savedLocale = p.getString("locale", "");
    if (!savedLocale.isEmpty()) {
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(savedLocale));
    }
    AppCompatDelegate.setDefaultNightMode(Integer.parseInt(p.getString("mode", "-1")));
    super.onCreate(b);
    UA = WebSettings.getDefaultUserAgent(this);
    setupSystemBars();
    String col = p.getString("color", "0");
    DynamicColorsOptions.Builder o = new DynamicColorsOptions.Builder();
    if (!col.equals("0")) o.setContentBasedSource(Color.parseColor(col));
    DynamicColors.applyToActivityIfAvailable(this, o.build());
    setContentView(R.layout.main);
    applySystemBarInsets();
    setupSettingsTabs();
    CookieHandler.setDefault(cookies);
    link = findViewById(R.id.link);
    status = findViewById(R.id.status);
    ((TextInputLayout) findViewById(R.id.box)).setEndIconOnClickListener(v -> paste());
    ((android.widget.EditText) link).setOnEditorActionListener((v, actionId, event) -> {
      boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
          && event.getAction() == KeyEvent.ACTION_UP;
      if (actionId == EditorInfo.IME_ACTION_GO || enter) {
        submitLink();
        return true;
      }
      return false;
    });
    check(R.id.mode, p.getString("mode", "-1"));
    check(R.id.colors, col);
    refreshLanguagePicker();
    findViewById(R.id.language_picker).setOnClickListener(v -> chooseLanguage());
    each(R.id.mode, v -> { p.edit().putString("mode", (String) v.getTag()).apply(); AppCompatDelegate.setDefaultNightMode(Integer.parseInt((String) v.getTag())); });
    each(R.id.colors, v -> { p.edit().putString("color", (String) v.getTag()).apply(); recreate(); });
    CompoundButton wifi = findViewById(R.id.wifi);
    wifi.setChecked(p.getBoolean("wifi", false));
    wifi.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("wifi", on).apply());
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
    CompoundButton autoUpdates = findViewById(R.id.auto_updates);
    autoUpdates.setChecked(p.getBoolean("auto_updates", false));
    autoUpdates.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("auto_updates", on).apply());
    CompoundButton compact = findViewById(R.id.compact_mode);
    compact.setChecked(p.getBoolean("compact_mode", false));
    compact.setOnCheckedChangeListener((v, on) -> {
      p.edit().putBoolean("compact_mode", on).apply();
      int heightDp = on ? 180 : 220;
      ImageView preview = (ImageView) findViewById(R.id.download_preview);
      preview.getLayoutParams().height = (int) (heightDp * getResources().getDisplayMetrics().density);
      preview.requestLayout();
    });
    if (compact.isChecked()) {
      ImageView preview = (ImageView) findViewById(R.id.download_preview);
      preview.getLayoutParams().height = (int) (180 * getResources().getDisplayMetrics().density);
    }
    CompoundButton richAnimation = findViewById(R.id.rich_animation);
    richAnimation.setChecked(p.getBoolean("rich_animation", true));
    richAnimation.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("rich_animation", on).apply());
    findViewById(R.id.check).setOnClickListener(v -> updates(true));
    check(R.id.icons, p.getString("icon", "0"));
    each(R.id.icons, v -> { p.edit().putString("icon", (String) v.getTag()).apply(); icon((String) v.getTag()); });
    findViewById(R.id.go).setOnClickListener(v -> submitLink());
    findViewById(R.id.download_back).setOnClickListener(v -> closeDownloadScreen());
    downloadBackCallback = new OnBackPressedCallback(false) {
      @Override public void handleOnBackPressed() { closeDownloadScreen(); }
    };
    getOnBackPressedDispatcher().addCallback(this, downloadBackCallback);
    findViewById(R.id.download_start).setOnClickListener(v -> startDownload());
    findViewById(R.id.download_open).setOnClickListener(v -> openCompletedFile(false));
    findViewById(R.id.download_files_open).setOnClickListener(v -> openCompletedFile(true));
    findViewById(R.id.download_share).setOnClickListener(v -> shareCompletedFile());
    findViewById(R.id.download_copy_caption).setOnClickListener(v -> copyCaption());
    findViewById(R.id.download_new).setOnClickListener(v -> startNewLink());
    each(R.id.download_format, v -> { downloadFormat = (String) v.getTag(); });
    check(R.id.download_format, "mp4");
    each(R.id.download_quality, v -> {
      downloadQuality = (String) v.getTag();
      p.edit().putString("download_quality", downloadQuality).apply();
    });
    downloadQuality = p.getString("download_quality", "medium");
    if (!"best".equals(downloadQuality) && !"medium".equals(downloadQuality) && !"low".equals(downloadQuality)) {
      downloadQuality = "medium";
    }
    check(R.id.download_quality, downloadQuality);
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
      ((TextView) findViewById(R.id.about_engine)).setText(getString(R.string.about_engine, info.versionName));
    } catch (android.content.pm.PackageManager.NameNotFoundException e) {
      Log.e("Kadro", "Unable to read app version", e);
      findViewById(R.id.about_version).setVisibility(View.GONE);
    }
    if (b == null && p.getBoolean("auto_updates", false)) updates(false);
    if (b == null) shared(getIntent());
  }

  protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); b.putInt("step", step); }
  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    setIntent(i);
    shared(i);
    ((BottomNavigationView) findViewById(R.id.nav)).setSelectedItemId(R.id.n_home);
    show(R.id.n_home);
  }
  protected void onResume() {
    super.onResume();
    if (step < 0 && findViewById(R.id.download_screen).getVisibility() != View.VISIBLE) {
      findViewById(R.id.nav).setVisibility(View.VISIBLE);
      findViewById(R.id.title).setVisibility(View.VISIBLE);
      show(tab);
    }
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
  void shared(Intent i) { String t = i.getStringExtra(Intent.EXTRA_TEXT); if (t == null) return; link.setText(t); View go = findViewById(R.id.go); if (p.getBoolean("instant", false) && go.isEnabled()) go.post(go::performClick); }
  void paste() {
    ClipData c = getSystemService(ClipboardManager.class).getPrimaryClip();
    if (c == null || c.getItemCount() == 0) {
      status.setText(R.string.clipboard_no_link);
      return;
    }
    List<String> urls = Tt.links(c.getItemAt(0).coerceToText(this).toString());
    if (urls.isEmpty()) {
      status.setText(R.string.clipboard_no_link);
      return;
    }
    link.setText(urls.get(0));
    status.setText(R.string.pasted);
  }
  void check(int group, String tag) { View v = findViewById(group).findViewWithTag(tag); if (v != null) ((Checkable) v).setChecked(true); }
  void each(int group, View.OnClickListener l) { ViewGroup g = findViewById(group); for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setOnClickListener(l); }
  int step = -1;

  static final String REPO = "zlociak/Kadro";

  void refreshLanguagePicker() {
    LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
    String tag = locales.isEmpty() ? getString(R.string.code) : locales.get(0).getLanguage();
    int selected = 0;
    for (int i = 0; i < LANGUAGE_TAGS.length; i++) {
      if (LANGUAGE_TAGS[i].equals(tag)) {
        selected = i;
        break;
      }
    }
    ((MaterialButton) findViewById(R.id.language_picker))
        .setText(getString(R.string.language_selected, LANGUAGE_LABELS[selected]));
  }

  void chooseLanguage() {
    LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
    String tag = locales.isEmpty() ? getString(R.string.code) : locales.get(0).getLanguage();
    int selected = 0;
    for (int i = 0; i < LANGUAGE_TAGS.length; i++) {
      if (LANGUAGE_TAGS[i].equals(tag)) {
        selected = i;
        break;
      }
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.lang)
        .setSingleChoiceItems(LANGUAGE_LABELS, selected, (dialog, which) -> {
          p.edit().putInt("settings_tab", 1).apply();
          p.edit().putString("locale", LANGUAGE_TAGS[which]).apply();
          AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(LANGUAGE_TAGS[which]));
          dialog.dismiss();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  void setupSystemBars() {
    WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
    getWindow().setStatusBarColor(Color.TRANSPARENT);
    getWindow().setNavigationBarColor(Color.TRANSPARENT);
    WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
    boolean light = (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
        != android.content.res.Configuration.UI_MODE_NIGHT_YES;
    controller.setAppearanceLightStatusBars(light);
    controller.setAppearanceLightNavigationBars(light);
  }

  void applySystemBarInsets() {
    View root = findViewById(R.id.root);
    int left = root.getPaddingLeft();
    int top = root.getPaddingTop();
    int right = root.getPaddingRight();
    int bottom = root.getPaddingBottom();
    androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
      androidx.core.graphics.Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
      view.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom);
      return windowInsets;
    });
    androidx.core.view.ViewCompat.requestApplyInsets(root);
  }

  void setupSettingsTabs() {
    TabLayout tabs = findViewById(R.id.settings_tabs);
    tabs.addTab(tabs.newTab().setText(R.string.settings_general).setIcon(R.drawable.ic_globe));
    tabs.addTab(tabs.newTab().setText(R.string.settings_appearance).setIcon(R.drawable.ic_palette));
    tabs.addTab(tabs.newTab().setText(R.string.settings_info).setIcon(R.drawable.ic_info));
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
    vis(R.id.general_card, general);
    for (int id : new int[]{R.id.c_theme, R.id.c_color, R.id.c_icon, R.id.c_lang})
      vis(id, appearance);
    vis(R.id.c_about, info);
    vis(R.id.welcome, false);
    vis(R.id.done, false);
    ((ScrollView) findViewById(R.id.prefs_scroll)).smoothScrollTo(0, 0);
  }

  void toast(int text) { runOnUiThread(() -> Toast.makeText(this, text, Toast.LENGTH_LONG).show()); }

  void updates(boolean manual) {
void updates(boolean manual) {
    new Thread(() -> {
      try (InputStream in = new URL("https://api.github.com/repos/" + REPO + "/releases/latest").openStream()) {
        JSONObject j = new JSONObject(new java.util.Scanner(in, "UTF-8").useDelimiter("\\A").next());
        String tag = j.optString("tag_name", "");
        String body = j.optString("body", "");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("code=([0-9]+)").matcher(body);
        if (!m.find()) throw new IOException("release code not found");
        long remoteCode = Long.parseLong(m.group(1));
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
        if (remoteCode <= installedVersion) {
          if (manual) toast(R.string.latest);
          return;
        }
        String label = tag.isEmpty() ? ("code " + remoteCode) : tag;
        runOnUiThread(() -> {
          if (isFinishing() || isDestroyed()) return;
          new MaterialAlertDialogBuilder(this).setTitle(R.string.newver).setMessage("Kadro " + label)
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
      vis(R.id.general_card, false);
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
  void show(int id) {
    if (p.getBoolean("rich_animation", true))
      TransitionManager.beginDelayedTransition(findViewById(R.id.root), new MaterialFadeThrough());
    tab = id;
    if (step < 0) {
      findViewById(R.id.nav).setVisibility(View.VISIBLE);
      findViewById(R.id.title).setVisibility(View.VISIBLE);
    }
    findViewById(R.id.download_screen).setVisibility(View.GONE);
    findViewById(R.id.hist).setVisibility(id == R.id.n_hist ? View.VISIBLE : View.GONE);
    if (id == R.id.n_hist) history();
    findViewById(R.id.home).setVisibility(id == R.id.n_home ? View.VISIBLE : View.GONE);
    findViewById(R.id.prefs).setVisibility(id == R.id.n_cfg ? View.VISIBLE : View.GONE);
  }

  void submitLink() {
    String entered = link.getText() == null ? "" : link.getText().toString().trim();
    if (entered.isEmpty()) {
      status.setText(R.string.bad);
      return;
    }
    List<String> urls = Tt.links(entered);
    if (urls.isEmpty()) {
      link.setText("");
      status.setText("");
      Snackbar.make(findViewById(R.id.root), R.string.invalid_removed, Snackbar.LENGTH_LONG)
          .setAction(R.string.undo, v -> link.setText(entered))
          .show();
      return;
    }
    link.setText(urls.get(0));
    status.setText("");
    showDownloadScreen(urls.get(0));
  }

  void showDownloadScreen(String url) {
    pendingUrl = url;
    ((TextView) findViewById(R.id.download_name)).setText(R.string.preparing);
    ((TextView) findViewById(R.id.download_error)).setVisibility(View.GONE);
    ((ImageView) findViewById(R.id.download_preview)).setImageResource(R.drawable.ic_bg);
    findViewById(R.id.download_actions).setVisibility(View.GONE);
    findViewById(R.id.download_start).setVisibility(View.VISIBLE);
    findViewById(R.id.download_screen).setVisibility(View.VISIBLE);
    downloadBackCallback.setEnabled(true);
    findViewById(R.id.home).setVisibility(View.GONE);
    findViewById(R.id.nav).setVisibility(View.GONE);
    findViewById(R.id.title).setVisibility(View.GONE);
    findViewById(R.id.download_progress_card).setVisibility(View.GONE);
    ((Button) findViewById(R.id.download_start)).setEnabled(true);
    new Thread(() -> prepareMedia(pendingUrl)).start();
  }

  void closeDownloadScreen() {
    if (p.getBoolean("rich_animation", true))
      TransitionManager.beginDelayedTransition(findViewById(R.id.root), new MaterialSharedAxis(MaterialSharedAxis.X, false));
    findViewById(R.id.download_screen).setVisibility(View.GONE);
    if (downloadBackCallback != null) downloadBackCallback.setEnabled(false);
    findViewById(R.id.home).setVisibility(View.VISIBLE);
    findViewById(R.id.nav).setVisibility(View.VISIBLE);
    findViewById(R.id.title).setVisibility(View.VISIBLE);
  }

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
    String[] actions = {getString(R.string.open), getString(R.string.open_in_files),
        getString(R.string.share), getString(R.string.del)};
    new MaterialAlertDialogBuilder(this).setTitle(title).setItems(actions, (d, i) -> {
      if (i == 3) { dm.remove(id); history(); return; }
      Uri u = dm.getUriForDownloadedFile(id);
      if (u == null) { Toast.makeText(this, R.string.later, Toast.LENGTH_SHORT).show(); return; }
      String type = dm.getMimeTypeForDownloadedFile(id);
      if (i == 0 || i == 1) openFile(u, type, i == 1);
      else shareFile(u, type, title);
    }).show();
  }

  void openCompletedFile(boolean inFiles) {
    DownloadManager dm = getSystemService(DownloadManager.class);
    Uri uri = dm.getUriForDownloadedFile(activeDownloadId);
    if (uri == null) {
      toast(R.string.later);
      return;
    }
    openFile(uri, dm.getMimeTypeForDownloadedFile(activeDownloadId), inFiles);
  }

  void openFile(Uri uri, String mimeType, boolean inFiles) {
    String type = mimeType == null || mimeType.isEmpty() ? "application/octet-stream" : mimeType;
    Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    if (inFiles) intent.setPackage(FILES_PACKAGE);
    if (inFiles) {
      try {
        startActivity(intent);
        return;
      } catch (ActivityNotFoundException ignored) {
        intent.setPackage(null);
      }
      try {
        startActivity(Intent.createChooser(intent, getString(R.string.open_in_files)));
        return;
      } catch (ActivityNotFoundException e) {
        Log.e("Kadro", "No app can open downloaded media", e);
      }
    } else {
      try {
        if (intent.resolveActivity(getPackageManager()) == null) {
          toast(R.string.open_fail);
          return;
        }
        startActivity(intent);
        return;
      } catch (ActivityNotFoundException e) {
        Log.e("Kadro", "No app can open downloaded media", e);
      }
    }
    if (!isFinishing()) {
      toast(R.string.open_fail);
    }
  }

  void shareCompletedFile() {
    DownloadManager dm = getSystemService(DownloadManager.class);
    Uri uri = dm.getUriForDownloadedFile(activeDownloadId);
    if (uri == null) {
      toast(R.string.later);
      return;
    }
    shareFile(uri, dm.getMimeTypeForDownloadedFile(activeDownloadId), getString(R.string.download_title));
  }

  void shareFile(Uri uri, String mimeType, String title) {
    String type = mimeType == null || mimeType.isEmpty() ? "*/*" : mimeType;
    Intent intent = new Intent(Intent.ACTION_SEND).setType(type)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    try {
      startActivity(Intent.createChooser(intent, title));
    } catch (ActivityNotFoundException e) {
      Log.e("Kadro", "No app can share downloaded media", e);
      toast(R.string.open_fail);
    }
  }

  void copyCaption() {
    String caption = pendingMedia == null ? "" : pendingMedia.optString("desc");
    if (caption.isEmpty()) {
      toast(R.string.no_caption);
      return;
    }
    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Kadro caption", caption));
    toast(R.string.caption_copied);
  }

  void startNewLink() {
    pendingMedia = null;
    activeDownloadId = -1;
    link.setText("");
    status.setText("");
    findViewById(R.id.download_actions).setVisibility(View.GONE);
    findViewById(R.id.download_progress_card).setVisibility(View.GONE);
    findViewById(R.id.download_start).setVisibility(View.VISIBLE);
    findViewById(R.id.download_start).setEnabled(true);
    closeDownloadScreen();
    link.requestFocus();
  }

  void prepareMedia(String url) {
    try {
      JSONObject item = fetchItem(url);
      pendingMedia = item;
      String titleValue = item.optString("desc");
      if (titleValue.isEmpty()) titleValue = item.getJSONObject("author").getString("uniqueId");
      final String title = titleValue;
      JSONObject video = item.optJSONObject("video");
      String cover = video != null ? video.optString("cover") : null;
      runOnUiThread(() -> ((TextView) findViewById(R.id.download_name)).setText(title));
      if (cover != null && !cover.isEmpty()) {
        try (InputStream in = new URL(cover).openStream()) {
          Bitmap bm = BitmapFactory.decodeStream(in);
          runOnUiThread(() -> {
            if (bm != null) ((ImageView) findViewById(R.id.download_preview)).setImageBitmap(bm);
          });
        }
      }
      runOnUiThread(() -> findViewById(R.id.download_start).setEnabled(true));
    } catch (Exception e) {
      Log.e("Kadro", "Media preparation failed", e);
      String reason = e.getMessage();
      if (reason == null || reason.isEmpty()) reason = e.getClass().getSimpleName();
      if (reason.length() > 450) reason = reason.substring(0, 450);
      final String detail = reason;
      runOnUiThread(() -> {
        pendingMedia = null;
        ((TextView) findViewById(R.id.download_name)).setText(R.string.preview_unavailable_title);
        ((TextView) findViewById(R.id.download_error)).setText(getString(R.string.preview_unavailable, detail));
        findViewById(R.id.download_error).setVisibility(View.VISIBLE);
        findViewById(R.id.download_start).setEnabled(false);
      });
    }
  }

  JSONObject fetchItem(String url) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setInstanceFollowRedirects(true);
    c.setRequestProperty("User-Agent", UA);
    c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
    c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
    c.setRequestProperty("Referer", "https://www.tiktok.com/");
    c.setConnectTimeout(15000);
    c.setReadTimeout(15000);
    int responseCode = c.getResponseCode();
    if (responseCode != HttpURLConnection.HTTP_OK) {
      c.disconnect();
      throw new IOException("HTTP " + responseCode);
    }
    String responseHost = c.getURL().getHost();
    String contentType = c.getContentType();
    ByteArrayOutputStream buf = new ByteArrayOutputStream();
    try (InputStream in = c.getInputStream()) {
      byte[] part = new byte[8192];
      for (int n; (n = in.read(part)) > 0; ) buf.write(part, 0, n);
    } finally {
      c.disconnect();
    }
    return Tt.item(buf.toString("UTF-8"), responseHost, responseCode, contentType);
  }

  void startDownload() {
    if (pendingMedia == null) {
      toast(R.string.wait);
      return;
    }
    findViewById(R.id.download_progress_card).setVisibility(View.VISIBLE);
    findViewById(R.id.download_actions).setVisibility(View.GONE);
    findViewById(R.id.download_start).setEnabled(false);
    ((TextView) findViewById(R.id.download_remaining)).setText(R.string.size_unknown);
    new Thread(() -> {
      try {
        String name = pendingMedia.getJSONObject("author").getString("uniqueId") + "_" + pendingMedia.getString("id");
        captions.setLength(0);
        captions.append(pendingMedia.optString("desc")).append('\n');
        if ("mp3".equals(downloadFormat)) {
          String url = pendingMedia.getJSONObject("music").getString("playUrl");
          activeDownloadId = save(url, name + ".mp3");
        } else if (pendingMedia.has("imagePost")) {
          JSONArray a = pendingMedia.getJSONObject("imagePost").getJSONArray("images");
          for (int i = 0; i < a.length(); i++)
            activeDownloadId = save(a.getJSONObject(i).getJSONObject("imageURL").getJSONArray("urlList").getString(0), name + "_" + (i + 1) + ".jpg");
        } else {
          JSONObject video = pendingMedia.getJSONObject("video");
          String url;
          if ("best".equals(downloadQuality) && video.has("downloadAddr")) {
            url = video.getString("downloadAddr");
          } else if ("low".equals(downloadQuality) && video.has("low")) {
            url = video.getString("low");
          } else {
            url = video.getString("playAddr");
          }
          activeDownloadId = save(url, name + ".mp4");
        }
        if (activeDownloadId >= 0) monitorDownload(activeDownloadId);
      } catch (Exception e) {
        Log.e("Kadro", "Download start failed", e);
        runOnUiThread(() -> {
          findViewById(R.id.download_start).setEnabled(true);
          ((TextView) findViewById(R.id.download_progress_text)).setText(R.string.fail);
        });
      }
    }).start();
  }

  String fetch(String url, boolean audio) throws Exception {
    JSONObject item = fetchItem(url);
    String name = item.getJSONObject("author").getString("uniqueId") + "_" + item.getString("id");
    if (audio) save(item.getJSONObject("music").getString("playUrl"), name + ".mp3");
    if (!audio && item.has("imagePost")) {
      JSONArray a = item.getJSONObject("imagePost").getJSONArray("images");
      for (int i = 0; i < a.length(); i++)
        save(a.getJSONObject(i).getJSONObject("imageURL").getJSONArray("urlList").getString(0), name + "_" + (i + 1) + ".jpg");
    }
    else if (!audio) save(item.getJSONObject("video").getString("playAddr"), name + ".mp4");
    captions.append(item.optString("desc")).append('\n');
    return item.getJSONObject("author").getString("uniqueId");
  }

  long save(String url, String name) {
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
    return getSystemService(DownloadManager.class).enqueue(r);
  }

  void monitorDownload(long id) {
    DownloadManager dm = getSystemService(DownloadManager.class);
    long started = SystemClock.elapsedRealtime();
    while (activeDownloadId == id) {
      try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
        if (c != null && c.moveToFirst()) {
          int status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
          long downloaded = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
          long total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
          long reason = status == DownloadManager.STATUS_FAILED
              ? c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)) : 0;
          int progress = total > 0 ? (int) ((downloaded * 100L) / total) : -1;
          long elapsed = SystemClock.elapsedRealtime() - started;
          long remainingMillis = downloaded > 0 && total > downloaded && elapsed > 0
              ? (long) ((total - downloaded) * elapsed / downloaded) : -1;
          runOnUiThread(() -> {
            com.google.android.material.progressindicator.LinearProgressIndicator bar =
                (com.google.android.material.progressindicator.LinearProgressIndicator) findViewById(R.id.download_progress);
            if (progress >= 0) {
              bar.setIndeterminate(false);
              bar.setProgressCompat(progress, true);
            } else {
              bar.setIndeterminate(true);
            }
            String downloadedText = android.text.format.Formatter.formatShortFileSize(this, downloaded);
            String sizeText = total > 0
                ? downloadedText + " / " + android.text.format.Formatter.formatShortFileSize(this, total)
                : downloadedText;
            ((TextView) findViewById(R.id.download_progress_text)).setText(sizeText);
            TextView remaining = (TextView) findViewById(R.id.download_remaining);
            if (remainingMillis >= 0) remaining.setText(getString(R.string.remaining, remainingMillis / 1000));
            else remaining.setText(R.string.size_unknown);
          });
          if (status == DownloadManager.STATUS_SUCCESSFUL || status == DownloadManager.STATUS_FAILED) {
            runOnUiThread(() -> {
              findViewById(R.id.download_start).setVisibility(
                  status == DownloadManager.STATUS_SUCCESSFUL ? View.GONE : View.VISIBLE);
              findViewById(R.id.download_start).setEnabled(status == DownloadManager.STATUS_FAILED);
              findViewById(R.id.download_actions).setVisibility(
                  status == DownloadManager.STATUS_SUCCESSFUL ? View.VISIBLE : View.GONE);
              ((TextView) findViewById(R.id.download_progress_text)).setText(
                  status == DownloadManager.STATUS_SUCCESSFUL ? R.string.ok : R.string.fail);
              if (status == DownloadManager.STATUS_FAILED)
                ((TextView) findViewById(R.id.download_remaining)).setText(getString(R.string.download_failed, reason));
            });
            return;
          }
        }
      }
      try { Thread.sleep(500); } catch (InterruptedException ignored) { return; }
    }
  }
}
