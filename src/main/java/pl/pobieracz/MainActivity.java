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
import java.util.ArrayList;
import java.util.List;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.webkit.WebSettings;
import android.view.inputmethod.EditorInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import androidx.transition.TransitionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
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
  volatile long monitorGeneration = 0;
  String downloadFormat = "mp4";
  String downloadQuality = "medium";
  boolean autoStartOnReady = false;
  String lastAutoPasted = "";
  OnBackPressedCallback downloadBackCallback;
  static final String[] LANGUAGE_TAGS = {"en", "pl", "de", "es", "fr", "uk", "it", "pt", "nl", "tr", "ru", "cs", "ja", "zh", "hi"};
  static final String[] LANGUAGE_LABELS = {
      "🇬🇧 English", "🇵🇱 Polski", "🇩🇪 Deutsch", "🇪🇸 Español", "🇫🇷 Français",
      "🇺🇦 Українська", "🇮🇹 Italiano", "🇵🇹 Português", "🇳🇱 Nederlands", "🇹🇷 Türkçe",
      "🇷🇺 Русский", "🇨🇿 Čeština", "🇯🇵 日本語", "🇨🇳 中文", "🇮🇳 हिन्दी"
  };
  static final String FILES_PACKAGE = "com.google.android.apps.nbu.files";
  static final String REPO = "zlociak/Kadro";

  protected void onCreate(Bundle b) {
    p = getSharedPreferences("p", 0);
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
    each(R.id.mode, v -> {
      p.edit().putString("mode", (String) v.getTag()).apply();
      AppCompatDelegate.setDefaultNightMode(Integer.parseInt((String) v.getTag()));
    });
    each(R.id.colors, v -> {
      p.edit().putString("color", (String) v.getTag()).apply();
      recreate();
      overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    });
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
    for (int id : new int[]{R.id.gallery, R.id.instant, R.id.auto_paste}) {
      CompoundButton sw = findViewById(id);
      String key = id == R.id.gallery ? "gallery" : id == R.id.instant ? "instant" : "auto_paste";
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
      ImageView preview = findViewById(R.id.download_preview);
      preview.getLayoutParams().height = (int) (heightDp * getResources().getDisplayMetrics().density);
      preview.requestLayout();
    });
    if (compact.isChecked()) {
      ImageView preview = findViewById(R.id.download_preview);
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
    findViewById(R.id.download_cover).setOnClickListener(v -> downloadCover());
    findViewById(R.id.download_open).setOnClickListener(v -> openCompletedFile(false));
    findViewById(R.id.download_files_open).setOnClickListener(v -> openCompletedFile(true));
    findViewById(R.id.download_share).setOnClickListener(v -> shareCompletedFile());
    findViewById(R.id.download_copy_caption).setOnClickListener(v -> copyCaption());
    findViewById(R.id.download_new).setOnClickListener(v -> startNewLink());
    findViewById(R.id.history_clear).setOnClickListener(v -> confirmClearHistory());
    each(R.id.download_format, v -> {
      downloadFormat = (String) v.getTag();
      updateQualitySectionVisibility();
    });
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

  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putInt("tab", tab);
    b.putInt("step", step);
  }

  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    setIntent(i);
    ((BottomNavigationView) findViewById(R.id.nav)).setSelectedItemId(R.id.n_home);
    show(R.id.n_home);
    shared(i);
  }

  protected void onResume() {
    super.onResume();
    if (step < 0 && findViewById(R.id.download_screen).getVisibility() != View.VISIBLE) {
      findViewById(R.id.nav).setVisibility(View.VISIBLE);
      findViewById(R.id.title).setVisibility(View.VISIBLE);
      show(tab);
      maybeAutoPaste();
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

  void maybeAutoPaste() {
    if (!p.getBoolean("auto_paste", false) || tab != R.id.n_home) return;
    String current = link.getText() == null ? "" : link.getText().toString().trim();
    if (!current.isEmpty()) return;
    try {
      ClipboardManager cm = getSystemService(ClipboardManager.class);
      if (cm == null) return;
      ClipData c = cm.getPrimaryClip();
      if (c == null || c.getItemCount() == 0) return;
      CharSequence seq = c.getItemAt(0).coerceToText(this);
      if (seq == null) return;
      List<String> urls = Tt.links(seq.toString());
      if (urls.isEmpty()) return;
      String found = urls.get(0);
      if (found.equals(lastAutoPasted)) return;
      lastAutoPasted = found;
      link.setText(found);
      status.setText(R.string.pasted);
    } catch (Exception ignored) {
    }
  }

  void shared(Intent i) {
    String t = i.getStringExtra(Intent.EXTRA_TEXT);
    if (t == null) return;
    List<String> urls = Tt.links(t);
    if (urls.isEmpty()) {
      link.setText(t);
      return;
    }
    link.setText(urls.get(0));
    autoStartOnReady = p.getBoolean("instant", false);
    if (autoStartOnReady || !urls.get(0).isEmpty()) {
      if (autoStartOnReady) {
        showDownloadScreen(urls.get(0));
      } else {
        View go = findViewById(R.id.go);
        if (go.isEnabled()) go.post(go::performClick);
      }
    }
  }

  void paste() {
    ClipData c = getSystemService(ClipboardManager.class).getPrimaryClip();
    if (c == null || c.getItemCount() == 0) {
      status.setText(R.string.clipboard_no_link);
      return;
    }
    CharSequence seq = c.getItemAt(0).coerceToText(this);
    List<String> urls = Tt.links(seq == null ? "" : seq.toString());
    if (urls.isEmpty()) {
      status.setText(R.string.clipboard_no_link);
      return;
    }
    link.setText(urls.get(0));
    status.setText(R.string.pasted);
  }

  void check(int group, String tag) {
    View v = findViewById(group).findViewWithTag(tag);
    if (v != null) ((Checkable) v).setChecked(true);
  }

  void each(int group, View.OnClickListener l) {
    ViewGroup g = findViewById(group);
    for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setOnClickListener(l);
  }

  int step = -1;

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
          String chosen = LANGUAGE_TAGS[which];
          p.edit().putInt("settings_tab", 1).putString("locale", chosen).apply();
          dialog.dismiss();
          if (!chosen.equals(tag)) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(chosen));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
          }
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
      getPackageManager().setComponentEnabledSetting(
          new ComponentName(this, getPackageName() + ".Icon" + i),
          tag.equals("" + i) ? 1 : 2, PackageManager.DONT_KILL_APP);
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
    autoStartOnReady = false;
    showDownloadScreen(urls.get(0));
  }

  void resetQualityChipLabels() {
    ((Chip) findViewById(R.id.quality_best)).setText(R.string.quality_best);
    ((Chip) findViewById(R.id.quality_medium)).setText(R.string.quality_medium);
    ((Chip) findViewById(R.id.quality_low)).setText(R.string.quality_low);
  }

  void updateQualityChipLabels(JSONObject item) {
    resetQualityChipLabels();
    if (item == null || item.has("imagePost")) return;
    JSONObject video = item.optJSONObject("video");
    if (video == null) return;
    setChipLabel(R.id.quality_best, R.string.quality_best, video.optString("bestLabel", ""), video.optLong("bestSize", 0));
    setChipLabel(R.id.quality_medium, R.string.quality_medium, video.optString("mediumLabel", ""), video.optLong("mediumSize", 0));
    setChipLabel(R.id.quality_low, R.string.quality_low, video.optString("lowLabel", ""), video.optLong("lowSize", 0));
  }

  void setChipLabel(int chipId, int baseRes, String resLabel, long sizeBytes) {
    String base = getString(baseRes);
    StringBuilder sb = new StringBuilder();
    if (!resLabel.isEmpty()) sb.append(resLabel);
    else sb.append(base);
    if (sizeBytes > 0) sb.append(" • ").append(android.text.format.Formatter.formatShortFileSize(this, sizeBytes));
    ((Chip) findViewById(chipId)).setText(sb.toString());
  }

  void updateQualitySectionVisibility() {
    boolean showQuality = "mp4".equals(downloadFormat) && (pendingMedia == null || !pendingMedia.has("imagePost"));
    vis(R.id.download_quality_title, showQuality);
    vis(R.id.download_quality, showQuality);
  }

  void showDownloadScreen(String url) {
    pendingUrl = url;
    pendingMedia = null;
    resetQualityChipLabels();
    ((TextView) findViewById(R.id.download_name)).setText(R.string.preparing);
    ((TextView) findViewById(R.id.download_error)).setVisibility(View.GONE);
    ((ImageView) findViewById(R.id.download_preview)).setImageResource(R.drawable.ic_bg);
    findViewById(R.id.download_actions).setVisibility(View.GONE);
    findViewById(R.id.download_cover).setVisibility(View.GONE);
    Button startBtn = findViewById(R.id.download_start);
    startBtn.setText(R.string.download_now);
    startBtn.setVisibility(View.VISIBLE);
    startBtn.setEnabled(false);
    findViewById(R.id.download_screen).setVisibility(View.VISIBLE);
    downloadBackCallback.setEnabled(true);
    findViewById(R.id.home).setVisibility(View.GONE);
    findViewById(R.id.nav).setVisibility(View.GONE);
    findViewById(R.id.title).setVisibility(View.GONE);
    findViewById(R.id.download_progress_card).setVisibility(View.GONE);
    updateQualitySectionVisibility();
    new Thread(() -> prepareMedia(pendingUrl)).start();
  }

  void closeDownloadScreen() {
    autoStartOnReady = false;
    monitorGeneration++;
    if (p.getBoolean("rich_animation", true))
      TransitionManager.beginDelayedTransition(findViewById(R.id.root), new MaterialSharedAxis(MaterialSharedAxis.X, false));
    findViewById(R.id.download_screen).setVisibility(View.GONE);
    if (downloadBackCallback != null) downloadBackCallback.setEnabled(false);
    findViewById(R.id.home).setVisibility(View.VISIBLE);
    findViewById(R.id.nav).setVisibility(View.VISIBLE);
    findViewById(R.id.title).setVisibility(View.VISIBLE);
  }

  final StringBuffer captions = new StringBuffer();

  void confirmClearHistory() {
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.clear_history)
        .setMessage(R.string.clear_history_confirm)
        .setPositiveButton(R.string.clear_history, (d, w) -> {
          DownloadManager dm = getSystemService(DownloadManager.class);
          List<Long> ids = new ArrayList<>();
          try (Cursor c = dm.query(new DownloadManager.Query())) {
            while (c != null && c.moveToNext()) {
              ids.add(c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)));
            }
          }
          if (!ids.isEmpty()) {
            long[] arr = new long[ids.size()];
            for (int i = 0; i < ids.size(); i++) arr[i] = ids.get(i);
            dm.remove(arr);
          }
          toast(R.string.history_cleared);
          history();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  void history() {
    LinearLayout list = findViewById(R.id.list);
    list.removeAllViews();
    DownloadManager dm = getSystemService(DownloadManager.class);
    int count = 0;
    try (Cursor c = dm.query(new DownloadManager.Query())) {
      while (c != null && c.moveToNext()) {
        long id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
        String title = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
        if (title == null) title = "Kadro";
        int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
        String badge = st == DownloadManager.STATUS_SUCCESSFUL ? "✓ "
            : st == DownloadManager.STATUS_FAILED ? "✗ " : "⏳ ";
        Button row = (Button) getLayoutInflater().inflate(R.layout.row, list, false);
        row.setText(badge + title);
        ((MaterialButton) row).setIconResource(title.endsWith(".mp3") ? R.drawable.ic_audio : title.endsWith(".mp4") ? R.drawable.ic_video : R.drawable.ic_image);
        row.setAlpha(0);
        row.setTranslationY(40);
        row.animate().alpha(1).translationY(0).setStartDelay(Math.min(count, 10) * 35L);
        final String finalTitle = title;
        row.setOnClickListener(v -> item(dm, id, finalTitle));
        list.addView(row);
        count++;
      }
    }
    vis(R.id.history_clear, count > 0);
    if (count == 0) {
      TextView t = new TextView(this);
      t.setText(R.string.empty);
      t.setPadding(8, 24, 8, 8);
      list.addView(t);
    }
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
    if (!isFinishing()) toast(R.string.open_fail);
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

  void downloadCover() {
    if (pendingMedia == null) return;
    JSONObject video = pendingMedia.optJSONObject("video");
    String cover = video != null ? video.optString("cover", "") : "";
    if (cover.isEmpty()) {
      toast(R.string.cover_unavailable);
      return;
    }
    try {
      String base = Tt.safeFileName(
          pendingMedia.getJSONObject("author").optString("uniqueId", "tiktok"),
          pendingMedia.optString("desc", ""),
          pendingMedia.optString("id", "video"));
      long id = save(cover, base + "_cover.jpg");
      if (id >= 0) toast(R.string.download_complete);
    } catch (Exception e) {
      Log.e("Kadro", "Cover download failed", e);
      toast(R.string.cover_unavailable);
    }
  }

  void startNewLink() {
    pendingMedia = null;
    activeDownloadId = -1;
    autoStartOnReady = false;
    monitorGeneration++;
    link.setText("");
    status.setText("");
    findViewById(R.id.download_actions).setVisibility(View.GONE);
    findViewById(R.id.download_progress_card).setVisibility(View.GONE);
    Button startBtn = findViewById(R.id.download_start);
    startBtn.setText(R.string.download_now);
    startBtn.setVisibility(View.VISIBLE);
    startBtn.setEnabled(true);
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
      final String cover = video != null ? video.optString("cover", "") : "";
      runOnUiThread(() -> {
        ((TextView) findViewById(R.id.download_name)).setText(title);
        updateQualityChipLabels(item);
        updateQualitySectionVisibility();
        vis(R.id.download_cover, !cover.isEmpty());
        findViewById(R.id.download_start).setEnabled(true);
        if (autoStartOnReady) {
          autoStartOnReady = false;
          startDownload();
        }
      });
      if (!cover.isEmpty()) {
        try (InputStream in = new URL(cover).openStream()) {
          Bitmap bm = BitmapFactory.decodeStream(in);
          runOnUiThread(() -> {
            if (bm != null) ((ImageView) findViewById(R.id.download_preview)).setImageBitmap(bm);
          });
        } catch (Exception ignored) {
        }
      }
    } catch (Exception e) {
      Log.e("Kadro", "Media preparation failed", e);
      String reason = e.getMessage();
      if (reason == null || reason.isEmpty()) reason = e.getClass().getSimpleName();
      if (reason.length() > 450) reason = reason.substring(0, 450);
      final String detail = reason;
      runOnUiThread(() -> {
        pendingMedia = null;
        autoStartOnReady = false;
        ((TextView) findViewById(R.id.download_name)).setText(R.string.preview_unavailable_title);
        ((TextView) findViewById(R.id.download_error)).setText(getString(R.string.preview_unavailable, detail));
        findViewById(R.id.download_error).setVisibility(View.VISIBLE);
        findViewById(R.id.download_start).setEnabled(false);
      });
    }
  }

  // Keep Android User-Agent headers intact (working reliably since v24).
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
    final long gen = ++monitorGeneration;
    findViewById(R.id.download_progress_card).setVisibility(View.VISIBLE);
    findViewById(R.id.download_actions).setVisibility(View.GONE);
    Button startBtn = findViewById(R.id.download_start);
    startBtn.setEnabled(false);
    startBtn.setText(R.string.download_now);
    ((TextView) findViewById(R.id.download_remaining)).setText(R.string.size_unknown);
    new Thread(() -> {
      try {
        String baseName = Tt.safeFileName(
            pendingMedia.getJSONObject("author").optString("uniqueId", "tiktok"),
            pendingMedia.optString("desc", ""),
            pendingMedia.optString("id", "video"));
        captions.setLength(0);
        captions.append(pendingMedia.optString("desc")).append('\n');

        if ("mp3".equals(downloadFormat)) {
          String url = pendingMedia.getJSONObject("music").getString("playUrl");
          long id = save(url, baseName + ".mp3");
          activeDownloadId = id;
          if (id >= 0) monitorSingleWithFallback(gen, id, baseName + ".mp3", new ArrayList<>(), 0);
        } else if (pendingMedia.has("imagePost")) {
          JSONArray a = pendingMedia.getJSONObject("imagePost").getJSONArray("images");
          List<Long> ids = new ArrayList<>();
          for (int i = 0; i < a.length(); i++) {
            String imgUrl = a.getJSONObject(i).getJSONObject("imageURL").getJSONArray("urlList").getString(0);
            long id = save(imgUrl, baseName + "_" + (i + 1) + ".jpg");
            ids.add(id);
            activeDownloadId = id;
          }
          if (!ids.isEmpty()) monitorCarousel(gen, ids);
        } else {
          JSONObject video = pendingMedia.getJSONObject("video");
          String primary;
          if ("best".equals(downloadQuality)) {
            primary = video.optString("best", video.optString("playAddr"));
          } else if ("low".equals(downloadQuality)) {
            primary = video.optString("low", video.optString("playAddr"));
          } else {
            primary = video.optString("playAddr", video.optString("best"));
          }
          List<String> fallbacks = new ArrayList<>();
          JSONArray fbArr = video.optJSONArray("fallbacks");
          if (fbArr != null) {
            for (int i = 0; i < fbArr.length(); i++) {
              String candidate = fbArr.optString(i, "");
              if (!candidate.isEmpty() && !candidate.equals(primary) && !fallbacks.contains(candidate)) {
                fallbacks.add(candidate);
              }
            }
          }
          long id = save(primary, baseName + ".mp4");
          activeDownloadId = id;
          if (id >= 0) monitorSingleWithFallback(gen, id, baseName + ".mp4", fallbacks, 0);
        }
      } catch (Exception e) {
        Log.e("Kadro", "Download start failed", e);
        runOnUiThread(() -> {
          Button btn = findViewById(R.id.download_start);
          btn.setText(R.string.download_retry);
          btn.setVisibility(View.VISIBLE);
          btn.setEnabled(true);
          ((TextView) findViewById(R.id.download_progress_text)).setText(R.string.fail);
        });
      }
    }).start();
  }

  long save(String url, String name) {
    Uri uri = Uri.parse(url);
    DownloadManager.Request r = new DownloadManager.Request(uri)
        .addRequestHeader("User-Agent", UA)
        .addRequestHeader("Referer", "https://www.tiktok.com/")
        .setTitle(name)
        .setAllowedOverMetered(!p.getBoolean("wifi", false))
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(dir(name), "Kadro/" + name);
    String host = uri.getHost();
    if (host != null && host.endsWith(".tiktok.com")) {
      StringBuilder s = new StringBuilder();
      for (HttpCookie k : cookies.getCookieStore().getCookies()) {
        if (k.getDomain() != null && k.getDomain().endsWith("tiktok.com")) {
          s.append(k.getName()).append('=').append(k.getValue()).append("; ");
        }
      }
      if (s.length() > 0) r.addRequestHeader("Cookie", s.toString());
    }
    return getSystemService(DownloadManager.class).enqueue(r);
  }

  void monitorCarousel(long gen, List<Long> ids) {
    DownloadManager dm = getSystemService(DownloadManager.class);
    final int totalCount = ids.size();
    while (monitorGeneration == gen) {
      int done = 0;
      int failed = 0;
      for (long id : ids) {
        try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
          if (c != null && c.moveToFirst()) {
            int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            if (st == DownloadManager.STATUS_SUCCESSFUL) done++;
            else if (st == DownloadManager.STATUS_FAILED) failed++;
          }
        }
      }
      final int fDone = done;
      final int fFailed = failed;
      final int finished = done + failed;
      final int pct = totalCount > 0 ? (finished * 100) / totalCount : 0;
      runOnUiThread(() -> {
        com.google.android.material.progressindicator.LinearProgressIndicator bar =
            findViewById(R.id.download_progress);
        bar.setIndeterminate(false);
        bar.setProgressCompat(pct, true);
        ((TextView) findViewById(R.id.download_progress_text))
            .setText(getString(R.string.carousel_progress, Math.min(finished + 1, totalCount), totalCount));
        ((TextView) findViewById(R.id.download_remaining))
            .setText(finished + " / " + totalCount);
      });
      if (finished >= totalCount) {
        runOnUiThread(() -> {
          Button startBtn = findViewById(R.id.download_start);
          boolean anySuccess = fDone > 0;
          startBtn.setText(anySuccess ? R.string.download_now : R.string.download_retry);
          startBtn.setVisibility(anySuccess ? View.GONE : View.VISIBLE);
          startBtn.setEnabled(!anySuccess);
          findViewById(R.id.download_actions).setVisibility(anySuccess ? View.VISIBLE : View.GONE);
          ((TextView) findViewById(R.id.download_progress_text)).setText(
              anySuccess ? getString(R.string.carousel_done, fDone) : getString(R.string.fail));
          ((TextView) findViewById(R.id.download_remaining)).setText(
              fFailed > 0 ? (fDone + " / " + totalCount) : "");
        });
        return;
      }
      try { Thread.sleep(500); } catch (InterruptedException ignored) { return; }
    }
  }

  void monitorSingleWithFallback(long gen, long id, String fileName, List<String> fallbacks, int fallbackIndex) {
    DownloadManager dm = getSystemService(DownloadManager.class);
    long started = SystemClock.elapsedRealtime();
    while (monitorGeneration == gen && activeDownloadId == id) {
      try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
        if (c != null && c.moveToFirst()) {
          int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
          long downloaded = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
          long total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
          long reason = st == DownloadManager.STATUS_FAILED
              ? c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)) : 0;
          int progress = total > 0 ? (int) ((downloaded * 100L) / total) : -1;
          long elapsed = SystemClock.elapsedRealtime() - started;
          long remainingMillis = downloaded > 0 && total > downloaded && elapsed > 0
              ? (long) ((total - downloaded) * elapsed / downloaded) : -1;
          runOnUiThread(() -> {
            com.google.android.material.progressindicator.LinearProgressIndicator bar =
                findViewById(R.id.download_progress);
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
            TextView remaining = findViewById(R.id.download_remaining);
            if (remainingMillis >= 0) remaining.setText(getString(R.string.remaining, remainingMillis / 1000));
            else remaining.setText(R.string.size_unknown);
          });
          if (st == DownloadManager.STATUS_FAILED && fallbackIndex < fallbacks.size()) {
            dm.remove(id);
            String nextUrl = fallbacks.get(fallbackIndex);
            runOnUiThread(() -> ((TextView) findViewById(R.id.download_progress_text))
                .setText(R.string.retrying_fallback));
            long nextId = save(nextUrl, fileName);
            activeDownloadId = nextId;
            if (nextId >= 0) {
              monitorSingleWithFallback(gen, nextId, fileName, fallbacks, fallbackIndex + 1);
              return;
            }
          }
          if (st == DownloadManager.STATUS_SUCCESSFUL || st == DownloadManager.STATUS_FAILED) {
            runOnUiThread(() -> {
              Button startBtn = findViewById(R.id.download_start);
              boolean ok = st == DownloadManager.STATUS_SUCCESSFUL;
              startBtn.setText(ok ? R.string.download_now : R.string.download_retry);
              startBtn.setVisibility(ok ? View.GONE : View.VISIBLE);
              startBtn.setEnabled(!ok);
              findViewById(R.id.download_actions).setVisibility(ok ? View.VISIBLE : View.GONE);
              ((TextView) findViewById(R.id.download_progress_text)).setText(ok ? R.string.ok : R.string.fail);
              if (!ok) {
                ((TextView) findViewById(R.id.download_remaining)).setText(getString(R.string.download_failed, reason));
              }
            });
            return;
          }
        }
      }
      try { Thread.sleep(500); } catch (InterruptedException ignored) { return; }
    }
  }
}
