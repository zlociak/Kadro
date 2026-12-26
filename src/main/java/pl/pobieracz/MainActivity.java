package pl.pobieracz;
import android.app.DownloadManager;
import android.app.PendingIntent;
import android.content.*;
import android.net.Uri;
import android.os.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import com.google.android.material.color.DynamicColors;
import android.view.*;
import android.widget.*;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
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
import android.provider.MediaStore;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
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
import android.graphics.drawable.GradientDrawable;
import android.content.res.AssetFileDescriptor;
import android.media.MediaMetadataRetriever;
import android.media.MediaScannerConnection;
import android.util.LruCache;
import java.util.concurrent.ExecutorService;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.util.Calendar;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.mapper.VideoInfo;
import org.json.*;

public class MainActivity extends AppCompatActivity {
  String UA;
  final CookieManager cookies = new CookieManager();
  TextView link, status;
  SharedPreferences p;
  int tab = R.id.n_home;
  File pendingUpdate;
  JSONObject pendingMedia;
  VideoInfo pendingVideoInfo;
  JSONObject pendingYtdlMeta;
  final ExecutorService thumbPool = Executors.newFixedThreadPool(2);
  final LruCache<String, Bitmap> thumbCache = new LruCache<>(48);
  String pendingUrl;
  String pendingPlatform = MediaLinks.PLATFORM_TIKTOK;
  File lastYtdlFile = null;
  String lastYtdlMime = null;
  volatile boolean ytdlReady = false;
  volatile boolean ytdlInitDone = false;
  volatile String activeYtdlProcessId = null;
  String detectedClipboardUrl = "";
  List<String> detectedQueueUrls = new ArrayList<>();
  long activeDownloadId = -1;
  volatile long monitorGeneration = 0;
  String downloadFormat = "mp4";
  String downloadQuality = "medium";
  String historyFilter = "all";
  String historyDateFilter = "all";
  String historyQuery = "";
  Uri currentPlayerUri = null;
  String historySort = "newest";
  static final Pattern YTDLP_SPEED_PATTERN = Pattern.compile("at\\s+([0-9.]+\\s*[KMG]?i?B/s)", Pattern.CASE_INSENSITIVE);
  boolean autoStartOnReady = false;
  String lastAutoPasted = "";
  OnBackPressedCallback downloadBackCallback;

  // AndroidX Media3 (ExoPlayer)
  PlayerView playerView;
  ExoPlayer exoPlayer;
  float[] playbackSpeeds = {0.5f, 1.0f, 1.5f, 2.0f};
  int speedIndex = 1;
  boolean playerRepeat = true;
  boolean playerMuted = false;

  // Android 11+ MediaStore Trash launcher
  ActivityResultLauncher<IntentSenderRequest> trashLauncher;
  List<Long> pendingTrashDownloadIds = new ArrayList<>();

  static final String[] LANGUAGE_TAGS = {"en", "pl", "es", "fr", "de"};
  static final String[] LANGUAGE_LABELS = {
      "🇬🇧 English", "🇵🇱 Polski", "🇪🇸 Español", "🇫🇷 Français", "🇩🇪 Deutsch"
  };
  static final String FILES_PACKAGE = "com.google.android.apps.nbu.files";
  static final String REPO = "zlociak/Kadro";
  static final long DAY_MS = 24L * 60L * 60L * 1000L;

  protected void onCreate(Bundle b) {
    p = getSharedPreferences("p", 0);
    AppCompatDelegate.setDefaultNightMode(Integer.parseInt(p.getString("mode", "-1")));
    super.onCreate(b);
    installCrashLogger();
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
    initYtdlEngine();

    trashLauncher = registerForActivityResult(
        new ActivityResultContracts.StartIntentSenderForResult(),
        result -> {
          if (result.getResultCode() == RESULT_OK) {
            if (!pendingTrashDownloadIds.isEmpty()) {
              DownloadManager dm = getSystemService(DownloadManager.class);
              long[] arr = new long[pendingTrashDownloadIds.size()];
              for (int i = 0; i < pendingTrashDownloadIds.size(); i++) arr[i] = pendingTrashDownloadIds.get(i);
              try { dm.remove(arr); } catch (Exception ignored) {}
            }
            toast(R.string.moved_to_trash);
          }
          pendingTrashDownloadIds.clear();
          history();
          refreshRecentDownloads();
          refreshAutoCleanInfo();
        });


    link = findViewById(R.id.link);
    status = findViewById(R.id.status);
    playerView = findViewById(R.id.player_view);
    playerMuted = p.getBoolean("player_muted", false);
    findViewById(R.id.player_close).setOnClickListener(v -> closePlayer());
    findViewById(R.id.player_speed).setOnClickListener(v -> cyclePlayerSpeed());
    findViewById(R.id.player_repeat).setOnClickListener(v -> togglePlayerRepeat());
    findViewById(R.id.player_snapshot).setOnClickListener(v -> capturePlayerSnapshot());
    findViewById(R.id.player_mute).setOnClickListener(v -> togglePlayerMute());
    updatePlayerControlLabels();

    ((TextInputLayout) findViewById(R.id.box)).setEndIconOnClickListener(v -> paste());
    findViewById(R.id.link_history).setOnClickListener(v -> showRecentLinksDialog());
    refreshLinkHistoryButton();
    findViewById(R.id.link_clear).setOnClickListener(v -> {
      link.setText("");
      status.setText("");
      detectedQueueUrls.clear();
      vis(R.id.queue_all, false);
      checkClipboardBanner();
    });
    ((android.widget.EditText) link).addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
      public void onTextChanged(CharSequence s, int start, int before, int count) {}
      public void afterTextChanged(Editable s) {
        String text = s == null ? "" : s.toString().trim();
        vis(R.id.link_clear, !text.isEmpty());
        List<String> urls = MediaLinks.links(text);
        detectedQueueUrls = urls;
        if (urls.size() >= 2) {
          ((MaterialButton) findViewById(R.id.queue_all)).setText(getString(R.string.queue_download_all_n, urls.size()));
          vis(R.id.queue_all, true);
        } else {
          vis(R.id.queue_all, false);
        }
        if (!text.isEmpty()) vis(R.id.clipboard_card, false);
      }
    });
    ((android.widget.EditText) link).setOnEditorActionListener((v, actionId, event) -> {
      boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
          && event.getAction() == KeyEvent.ACTION_UP;
      if (actionId == EditorInfo.IME_ACTION_GO || enter) {
        submitLink();
        return true;
      }
      return false;
    });
    findViewById(R.id.clipboard_action).setOnClickListener(v -> {
      if (!detectedClipboardUrl.isEmpty()) {
        link.setText(detectedClipboardUrl);
        vis(R.id.clipboard_card, false);
        autoStartOnReady = false;
        showDownloadScreen(detectedClipboardUrl);
      }
    });
    findViewById(R.id.queue_all).setOnClickListener(v -> startQueueDownload());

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
    step = b != null ? b.getInt("step") : p.getBoolean("setup", false) || getIntent().hasExtra(Intent.EXTRA_TEXT) ? -1 : 0;
    int initialTab = step >= 0 ? R.id.n_cfg : b == null ? R.id.n_home : b.getInt("tab");
    nav.setSelectedItemId(initialTab);
    nav.setOnItemSelectedListener(i -> { show(i.getItemId(), true); return true; });
    findViewById(R.id.done).setOnClickListener(v -> {
      if (step < 2) {
        step++;
        wizard();
      } else {
        step = -1;
        p.edit().putBoolean("setup", true).apply();
        wizard();
        nav.setSelectedItemId(R.id.n_home);
      }
    });
    show(initialTab, false);
    wizard();
    uiReady = true;
    for (int id : new int[]{R.id.gallery, R.id.instant, R.id.auto_paste}) {
      CompoundButton sw = findViewById(id);
      String key = id == R.id.gallery ? "gallery" : id == R.id.instant ? "instant" : "auto_paste";
      sw.setChecked(p.getBoolean(key, false));
      sw.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean(key, on).apply());
    }
    CompoundButton autoUpdates = findViewById(R.id.auto_updates);
    autoUpdates.setChecked(p.getBoolean("auto_updates", true));
    autoUpdates.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("auto_updates", on).apply());

    // Auto-clean Manager
    int acDays = p.getInt("autoclean_days", 0);
    check(R.id.autoclean_days, String.valueOf(acDays));
    each(R.id.autoclean_days, v -> {
      int chosen = Integer.parseInt((String) v.getTag());
      int current = p.getInt("autoclean_days", 0);
      if (chosen > 0 && current == 0) {
        new MaterialAlertDialogBuilder(this)
            .setTitle(R.string.autoclean_warn_title)
            .setMessage(getString(R.string.autoclean_warn_msg, chosen))
            .setPositiveButton(R.string.autoclean_enable, (d, w) -> {
              p.edit().putInt("autoclean_days", chosen).apply();
              refreshAutoCleanInfo();
            })
            .setNegativeButton(android.R.string.cancel, (d, w) -> check(R.id.autoclean_days, "0"))
            .setOnCancelListener(d -> check(R.id.autoclean_days, "0"))
            .show();
      } else {
        p.edit().putInt("autoclean_days", chosen).apply();
        refreshAutoCleanInfo();
      }
    });
    findViewById(R.id.autoclean_now).setOnClickListener(v -> runAutoClean(true));
    refreshAutoCleanInfo();

    CompoundButton hapticsSw = findViewById(R.id.haptics);
    hapticsSw.setChecked(p.getBoolean("haptics", true));
    hapticsSw.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("haptics", on).apply());
    CompoundButton sponsorSw = findViewById(R.id.sponsorblock);
    sponsorSw.setChecked(p.getBoolean("sponsorblock", false));
    sponsorSw.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("sponsorblock", on).apply());
    findViewById(R.id.check).setOnClickListener(v -> checkAllUpdates());
    findViewById(R.id.version_history).setOnClickListener(v -> showVersionHistoryDialog());
    CompoundButton ytAudioDefault = findViewById(R.id.yt_audio_default);
    ytAudioDefault.setChecked(p.getBoolean("yt_audio_default", false));
    ytAudioDefault.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("yt_audio_default", on).apply());
    CompoundButton shortNames = findViewById(R.id.short_names);
    shortNames.setChecked(p.getBoolean("short_names", false));
    shortNames.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("short_names", on).apply());
    findViewById(R.id.go).setOnClickListener(v -> submitLink());
    findViewById(R.id.paste_and_go).setOnClickListener(v -> pasteAndGo());
    findViewById(R.id.history_sort).setOnClickListener(v -> showHistorySortDialog());
    findViewById(R.id.open_downloads_dir).setOnClickListener(v -> openDownloadsFolder());
    findViewById(R.id.download_back).setOnClickListener(v -> closeDownloadScreen());
    downloadBackCallback = new OnBackPressedCallback(false) {
      @Override public void handleOnBackPressed() {
        if (findViewById(R.id.player_overlay).getVisibility() == View.VISIBLE) {
          closePlayer();
        } else {
          closeDownloadScreen();
        }
      }
    };
    getOnBackPressedDispatcher().addCallback(this, downloadBackCallback);
    findViewById(R.id.download_start).setOnClickListener(v -> startDownload());
    findViewById(R.id.download_play).setOnClickListener(v -> playCompletedFile());
    findViewById(R.id.download_open).setOnClickListener(v -> openCompletedFile(false));
    findViewById(R.id.download_files_open).setOnClickListener(v -> openCompletedFile(true));
    findViewById(R.id.download_share).setOnClickListener(v -> shareCompletedFile());
    findViewById(R.id.download_copy_caption).setOnClickListener(v -> copyCaption());
    findViewById(R.id.download_new).setOnClickListener(v -> startNewLink());
    findViewById(R.id.history_clear).setOnClickListener(v -> confirmClearHistory());

    ((android.widget.EditText) findViewById(R.id.history_search)).addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
      public void onTextChanged(CharSequence s, int start, int before, int count) {}
      public void afterTextChanged(Editable s) {
        historyQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
        history();
      }
    });

    each(R.id.history_filter, v -> {
      historyFilter = (String) v.getTag();
      history();
    });
    each(R.id.history_date_filter, v -> {
      historyDateFilter = (String) v.getTag();
      history();
    });

    downloadFormat = p.getString("download_format", "mp4");
    if (!"mp4".equals(downloadFormat) && !"mp3".equals(downloadFormat)) downloadFormat = "mp4";
    check(R.id.download_format, downloadFormat);
    each(R.id.download_format, v -> {
      downloadFormat = (String) v.getTag();
      if (!(p.getBoolean("yt_audio_default", false) && MediaLinks.PLATFORM_YOUTUBE.equals(pendingPlatform))) {
        p.edit().putString("download_format", downloadFormat).apply();
      }
      updateQualitySectionVisibility();
    });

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
    findViewById(R.id.about_report_bug).setOnClickListener(v -> openGithubIssues());
    try {
      android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
      ((TextView) findViewById(R.id.about_version)).setText(getString(R.string.about_version, info.versionName));
      ((TextView) findViewById(R.id.about_engine)).setText(getString(R.string.about_engine, info.versionName));
    } catch (android.content.pm.PackageManager.NameNotFoundException e) {
      Log.e("Kadro", "Unable to read app version", e);
      findViewById(R.id.about_version).setVisibility(View.GONE);
    }

    if (b == null && p.getBoolean("auto_updates", true)) {
      long lastCheck = p.getLong("last_update_check", 0);
      if (System.currentTimeMillis() - lastCheck >= DAY_MS) {
        p.edit().putLong("last_update_check", System.currentTimeMillis()).apply();
        updates(false);
      }
    }
    if (b == null) shared(getIntent());
    if (b == null) maybeShowLastCrash();
    startExtras(b);
  }

  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putInt("tab", tab);
    b.putInt("step", step);
  }

  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    setIntent(i);
    pasteWanted = "pl.pobieracz.PASTE".equals(i.getAction());
    ((BottomNavigationView) findViewById(R.id.nav)).setSelectedItemId(R.id.n_home);
    show(R.id.n_home);
    shared(i);
  }

  protected void onPause() {
    super.onPause();
    if (exoPlayer != null) exoPlayer.pause();
  }

  protected void onStop() {
    super.onStop();
    releasePlayer();
  }

  protected void onDestroy() {
    if (isFinishing()) cancelActiveYtdl();
    releasePlayer();
    thumbPool.shutdownNow();
    super.onDestroy();
  }

  protected void onResume() {
    super.onResume();
    if (step < 0 && findViewById(R.id.download_screen).getVisibility() != View.VISIBLE
        && findViewById(R.id.player_overlay).getVisibility() != View.VISIBLE) {
      ensureChromeVisible();
      if (tab == R.id.n_cfg) {
        vis(R.id.settings_tabs, true);
        vis(R.id.done, false);
        vis(R.id.welcome, false);
      }
      maybeAutoPaste();
      checkClipboardBanner();
      refreshLinkHistoryButton();
      refreshRecentDownloads();
      refreshAutoCleanInfo();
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

  // ---- Auto-Clean Manager (moves old downloads safely to Trash) ----
  static class CleanCandidate {
    final long downloadId;
    final Uri uri;
    final long size;
    CleanCandidate(long downloadId, Uri uri, long size) {
      this.downloadId = downloadId;
      this.uri = uri;
      this.size = size;
    }
  }

  List<CleanCandidate> findOldDownloads(int days) {
    List<CleanCandidate> out = new ArrayList<>();
    if (days <= 0) return out;
    long cutoff = System.currentTimeMillis() - (days * DAY_MS);
    DownloadManager dm = getSystemService(DownloadManager.class);
    try (Cursor c = dm.query(new DownloadManager.Query())) {
      while (c != null && c.moveToNext()) {
        int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
        if (st != DownloadManager.STATUS_SUCCESSFUL) continue;
        long modified = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP));
        if (modified <= 0 || modified >= cutoff) continue;
        long id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
        long size = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
        Uri u = dm.getUriForDownloadedFile(id);
        if (u != null) out.add(new CleanCandidate(id, u, Math.max(0, size)));
      }
    } catch (Exception ignored) {
    }
    return out;
  }

  void refreshAutoCleanInfo() {
    TextView info = findViewById(R.id.autoclean_info);
    View btn = findViewById(R.id.autoclean_now);
    int days = p.getInt("autoclean_days", 0);
    if (days <= 0) {
      info.setText(R.string.autoclean_status_off);
      btn.setVisibility(View.GONE);
      return;
    }
    List<CleanCandidate> old = findOldDownloads(days);
    long bytes = 0;
    for (CleanCandidate cc : old) bytes += cc.size;
    if (old.isEmpty()) {
      info.setText(getString(R.string.autoclean_none, days));
      btn.setVisibility(View.GONE);
    } else {
      info.setText(getString(R.string.autoclean_ready, old.size(), days,
          android.text.format.Formatter.formatShortFileSize(this, bytes)));
      btn.setVisibility(View.VISIBLE);
    }
  }

  void runAutoClean(boolean manual) {
    int days = p.getInt("autoclean_days", 0);
    if (days <= 0) return;
    List<CleanCandidate> old = findOldDownloads(days);
    if (old.isEmpty()) {
      if (manual) toast(R.string.autoclean_nothing);
      return;
    }
    List<Uri> uris = new ArrayList<>();
    List<Long> ids = new ArrayList<>();
    for (CleanCandidate cc : old) {
      uris.add(cc.uri);
      ids.add(cc.downloadId);
    }
    moveUrisToTrash(uris, ids);
  }

  void moveUrisToTrash(List<Uri> uris, List<Long> downloadIds) {
    if (uris.isEmpty()) return;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      try {
        PendingIntent pi = MediaStore.createTrashRequest(getContentResolver(), uris, true);
        pendingTrashDownloadIds = new ArrayList<>(downloadIds);
        trashLauncher.launch(new IntentSenderRequest.Builder(pi.getIntentSender()).build());
        return;
      } catch (Exception e) {
        Log.e("Kadro", "createTrashRequest failed", e);
      }
    }
    // Fallback for Android 8-10 or non-MediaStore URIs
    toast(R.string.trash_manual_hint);
  }

  // ---- Built-in AndroidX Media3 (ExoPlayer) ----
  void openInAppPlayer(Uri uri, String title) {
    if (uri == null) {
      toast(R.string.later);
      return;
    }
    releasePlayer();
    currentPlayerUri = uri;
    boolean isAudioFile = title != null && title.toLowerCase(Locale.ROOT).endsWith(".mp3");
    findViewById(R.id.player_snapshot).setVisibility(isAudioFile ? View.GONE : View.VISIBLE);
    ((TextView) findViewById(R.id.player_title)).setText(title == null ? "Kadro" : title);
    findViewById(R.id.player_overlay).setVisibility(View.VISIBLE);
    findViewById(R.id.nav).setVisibility(View.GONE);
    findViewById(R.id.title).setVisibility(View.GONE);
    if (downloadBackCallback != null) downloadBackCallback.setEnabled(true);
    try {
      exoPlayer = new ExoPlayer.Builder(this).build();
      exoPlayer.setRepeatMode(playerRepeat ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
      exoPlayer.setPlaybackSpeed(playbackSpeeds[speedIndex]);
      exoPlayer.setVolume(playerMuted ? 0f : 1f);
      playerView.setPlayer(exoPlayer);
      exoPlayer.setMediaItem(MediaItem.fromUri(uri));
      exoPlayer.prepare();
      exoPlayer.play();
      updatePlayerControlLabels();
    } catch (Exception e) {
      Log.e("Kadro", "ExoPlayer failed", e);
      closePlayer();
      toast(R.string.open_fail);
    }
  }

  void cyclePlayerSpeed() {
    speedIndex = (speedIndex + 1) % playbackSpeeds.length;
    if (exoPlayer != null) exoPlayer.setPlaybackSpeed(playbackSpeeds[speedIndex]);
    updatePlayerControlLabels();
  }

  void togglePlayerRepeat() {
    playerRepeat = !playerRepeat;
    if (exoPlayer != null) exoPlayer.setRepeatMode(playerRepeat ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
    updatePlayerControlLabels();
  }

  void togglePlayerMute() {
    playerMuted = !playerMuted;
    p.edit().putBoolean("player_muted", playerMuted).apply();
    if (exoPlayer != null) exoPlayer.setVolume(playerMuted ? 0f : 1f);
    updatePlayerControlLabels();
  }

  void updatePlayerControlLabels() {
    float s = playbackSpeeds[speedIndex];
    String speedText = (s == (int) s ? ((int) s) : s) + "×";
    ((MaterialButton) findViewById(R.id.player_speed)).setText(speedText);
    MaterialButton rep = findViewById(R.id.player_repeat);
    rep.setAlpha(playerRepeat ? 1.0f : 0.45f);
    MaterialButton mute = findViewById(R.id.player_mute);
    mute.setText(playerMuted ? "🔇" : "🔊");
  }

  void releasePlayer() {
    if (exoPlayer != null) {
      try {
        exoPlayer.stop();
        exoPlayer.clearMediaItems();
        exoPlayer.release();
      } catch (Exception ignored) {}
      exoPlayer = null;
    }
    if (playerView != null) playerView.setPlayer(null);
    currentPlayerUri = null;
  }

  void closePlayer() {
    releasePlayer();
    findViewById(R.id.player_overlay).setVisibility(View.GONE);
    boolean onDownload = findViewById(R.id.download_screen).getVisibility() == View.VISIBLE;
    if (!onDownload) {
      ensureChromeVisible();
      if (downloadBackCallback != null) downloadBackCallback.setEnabled(false);
    }
  }

  void initYtdlEngine() {
    new Thread(() -> {
      try {
        YoutubeDL.getInstance().init(getApplicationContext());
        FFmpeg.getInstance().init(getApplicationContext());
        ytdlReady = true;
      } catch (Throwable e) {
        Log.e("Kadro", "yt-dlp/FFmpeg init failed", e);
        ytdlReady = false;
      } finally {
        ytdlInitDone = true;
      }
    }).start();
  }

  void cancelActiveYtdl() {
    String proc = activeYtdlProcessId;
    activeYtdlProcessId = null;
    if (proc != null) {
      new Thread(() -> {
        try {
          YoutubeDL.getInstance().destroyProcessById(proc);
        } catch (Throwable ignored) {}
      }).start();
    }
  }

  boolean isAlive() {
    return !isFinishing() && !isDestroyed();
  }

  void haptic(boolean success) {
    if (!p.getBoolean("haptics", true)) return;
    View root = findViewById(R.id.root);
    if (root == null) return;
    int flag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        ? (success ? android.view.HapticFeedbackConstants.CONFIRM : android.view.HapticFeedbackConstants.REJECT)
        : android.view.HapticFeedbackConstants.LONG_PRESS;
    root.performHapticFeedback(flag);
  }

  void hideKeyboard() {
    try {
      View focus = getCurrentFocus();
      if (focus == null) focus = findViewById(R.id.root);
      if (focus != null) {
        focus.clearFocus();
        android.view.inputmethod.InputMethodManager imm = getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
      }
    } catch (Exception ignored) {}
  }

  void pasteAndGo() {
    String clip = "";
    try {
      ClipboardManager cm = getSystemService(ClipboardManager.class);
      if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
        CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
        if (cs != null) clip = cs.toString().trim();
      }
    } catch (Exception ignored) {}
    if (clip.isEmpty()) {
      toast(R.string.bad);
      return;
    }
    link.setText(clip);
    hideKeyboard();
    submitLink();
  }

  void openDownloadsFolder() {
    try {
      startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
    } catch (Exception e) {
      try {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload"), "vnd.android.document/directory");
        startActivity(i);
      } catch (Exception ignored) {
        toast(R.string.later);
      }
    }
  }

  void showHistorySortDialog() {
    String[] labels = {
      getString(R.string.sort_newest),
      getString(R.string.sort_oldest),
      getString(R.string.sort_largest),
      getString(R.string.sort_name)
    };
    String[] keys = {"newest", "oldest", "largest", "name"};
    int checked = 0;
    for (int i = 0; i < keys.length; i++) if (keys[i].equals(historySort)) checked = i;
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.sort_label)
        .setSingleChoiceItems(labels, checked, (d, which) -> {
          historySort = keys[which];
          d.dismiss();
          history();
        })
        .show();
  }


  void showVersionHistoryDialog() {
    View btn = findViewById(R.id.version_history);
    if (btn != null) btn.setEnabled(false);
    toast(R.string.version_history_loading);
    new Thread(() -> {
      List<String> labels = new ArrayList<>();
      List<String> apkUrls = new ArrayList<>();
      List<String> pageUrls = new ArrayList<>();
      List<Long> codes = new ArrayList<>();
      long installedVersion = 0;
      try {
        android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
        installedVersion = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
            ? info.getLongVersionCode() : info.versionCode;
      } catch (Exception ignored) {}
      String error = null;
      try (InputStream in = new URL("https://api.github.com/repos/" + REPO + "/releases?per_page=15").openStream()) {
        String raw = new java.util.Scanner(in, "UTF-8").useDelimiter("\\A").next();
        JSONArray arr = new JSONArray(raw);
        for (int i = 0; i < arr.length(); i++) {
          JSONObject rel = arr.getJSONObject(i);
          String tag = rel.optString("tag_name", "");
          String htmlUrl = rel.optString("html_url", "https://github.com/" + REPO + "/releases");
          String body = rel.optString("body", "");
          long code = -1;
          java.util.regex.Matcher m = java.util.regex.Pattern.compile("code=([0-9]+)").matcher(body);
          if (m.find()) {
            try { code = Long.parseLong(m.group(1)); } catch (Exception ignored) {}
          }
          String apk = null;
          JSONArray assets = rel.optJSONArray("assets");
          if (assets != null) {
            for (int a = 0; a < assets.length(); a++) {
              JSONObject asset = assets.getJSONObject(a);
              if ("Kadro.apk".equals(asset.optString("name", ""))) {
                String u = asset.optString("browser_download_url", "");
                if (u.startsWith("https://github.com/" + REPO + "/")) apk = u;
                break;
              }
            }
          }
          if (apk == null) continue;
          String pub = rel.optString("published_at", "");
          String datePart = pub.length() >= 10 ? (" • " + pub.substring(0, 10)) : "";
          String curMark = (code > 0 && code == installedVersion)
              ? (" (" + getString(R.string.version_current_tag) + ")") : "";
          labels.add(tag + curMark + datePart);
          apkUrls.add(apk);
          pageUrls.add(htmlUrl);
          codes.add(code);
        }
      } catch (Exception e) {
        error = e.getMessage();
        Log.e("Kadro", "Release list failed", e);
      }
      final String fError = error;
      final long fInstalled = installedVersion;
      runOnUiThread(() -> {
        if (!isAlive()) return;
        if (btn != null) btn.setEnabled(true);
        if (fError != null) {
          haptic(false);
          toast(R.string.version_history_fail);
          return;
        }
        if (labels.isEmpty()) {
          toast(R.string.version_history_empty);
          return;
        }
        new MaterialAlertDialogBuilder(this)
            .setTitle(R.string.version_history)
            .setItems(labels.toArray(new String[0]), (d, idx) -> {
              String apk = apkUrls.get(idx);
              String page = pageUrls.get(idx);
              long code = codes.get(idx);
              String msg = labels.get(idx);
              if (code > 0 && code < fInstalled) {
                msg += "\n\n" + getString(R.string.version_downgrade_note);
              }
              new MaterialAlertDialogBuilder(this)
                  .setTitle(labels.get(idx))
                  .setMessage(msg)
                  .setPositiveButton(R.string.version_download_apk, (d2, w2) -> install(apk))
                  .setNeutralButton(R.string.version_open_page, (d2, w2) -> {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(page))); }
                    catch (Exception ignored) { toast(R.string.later); }
                  })
                  .setNegativeButton(android.R.string.cancel, null)
                  .show();
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
      });
    }).start();
  }

  void checkAllUpdates() {
    View btn = findViewById(R.id.check);
    btn.setEnabled(false);
    toast(R.string.check_both_running);
    new Thread(() -> {
      boolean ytdlUpdated = false;
      boolean ytdlOk = true;
      try {
        if (!ytdlReady) {
          YoutubeDL.getInstance().init(getApplicationContext());
          FFmpeg.getInstance().init(getApplicationContext());
          ytdlReady = true;
          ytdlInitDone = true;
        }
        YoutubeDL.UpdateStatus st = YoutubeDL.getInstance()
            .updateYoutubeDL(getApplicationContext(), YoutubeDL.UpdateChannel._STABLE);
        ytdlUpdated = (st == YoutubeDL.UpdateStatus.DONE);
      } catch (Throwable e) {
        ytdlOk = false;
        Log.e("Kadro", "yt-dlp update failed", e);
      }

      boolean appUpdateFound = false;
      boolean appCheckOk = true;
      String appLabel = "";
      String appUrl = null;
      try (InputStream in = new URL("https://api.github.com/repos/" + REPO + "/releases/latest").openStream()) {
        JSONObject rj = new JSONObject(new java.util.Scanner(in, "UTF-8").useDelimiter("\\A").next());
        String tag = rj.optString("tag_name", "");
        String body = rj.optString("body", "");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("code=([0-9]+)").matcher(body);
        if (m.find()) {
          long remoteCode = Long.parseLong(m.group(1));
          JSONArray assets = rj.getJSONArray("assets");
          for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if ("Kadro.apk".equals(asset.getString("name"))) {
              String u = asset.getString("browser_download_url");
              if (u.startsWith("https://github.com/" + REPO + "/")) appUrl = u;
              break;
            }
          }
          android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
          long installedVersion = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
              ? info.getLongVersionCode() : info.versionCode;
          if (appUrl != null && remoteCode > installedVersion) {
            appUpdateFound = true;
            appLabel = tag.isEmpty() ? ("code " + remoteCode) : tag;
          }
        } else {
          appCheckOk = false;
        }
      } catch (Exception e) {
        appCheckOk = false;
        Log.e("Kadro", "App update check failed", e);
      }

      final boolean fYtdlUpdated = ytdlUpdated;
      final boolean fYtdlOk = ytdlOk;
      final boolean fAppFound = appUpdateFound;
      final boolean fAppOk = appCheckOk;
      final String fAppLabel = appLabel;
      final String fAppUrl = appUrl;
      runOnUiThread(() -> {
        if (!isAlive()) return;
        btn.setEnabled(true);
        String ytdlMsg = !fYtdlOk ? getString(R.string.check_both_ytdl_fail)
            : (fYtdlUpdated ? getString(R.string.engine_updated) : getString(R.string.engine_up_to_date));
        if (fAppFound && fAppUrl != null) {
          haptic(true);
          new MaterialAlertDialogBuilder(this)
              .setTitle(R.string.newver)
              .setMessage(getString(R.string.check_both_new_app, "Kadro " + fAppLabel, ytdlMsg))
              .setPositiveButton(R.string.update, (d, w) -> install(fAppUrl))
              .setNegativeButton(android.R.string.cancel, null)
              .show();
        } else if (!fAppOk && !fYtdlOk) {
          haptic(false);
          toast(R.string.check_both_app_fail);
        } else if (!fAppOk) {
          Toast.makeText(this, getString(R.string.check_both_app_fail) + " " + ytdlMsg, Toast.LENGTH_LONG).show();
        } else if (fYtdlUpdated) {
          haptic(true);
          toast(R.string.check_both_ytdl_updated);
        } else if (!fYtdlOk) {
          toast(R.string.check_both_ytdl_fail);
        } else {
          haptic(true);
          toast(R.string.check_both_ok);
        }
      });
    }).start();
  }

  void updatePlatformBadge(TextView badge, String platform) {
    if (badge == null) return;
    if (platform == null || platform.isEmpty()) {
      badge.setVisibility(View.GONE);
      return;
    }
    badge.setText(platform);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(MediaLinks.badgeColor(platform));
    float r = 12f * getResources().getDisplayMetrics().density;
    bg.setCornerRadius(r);
    badge.setBackground(bg);
    badge.setVisibility(View.VISIBLE);
  }

  String formatDuration(int seconds) {
    if (seconds <= 0) return "";
    int h = seconds / 3600;
    int m = (seconds % 3600) / 60;
    int s = seconds % 60;
    if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
    return String.format(Locale.ROOT, "%d:%02d", m, s);
  }

  Uri getActiveCompletedUri() {
    if (activeDownloadId >= 0) {
      try {
        Uri u = getSystemService(DownloadManager.class).getUriForDownloadedFile(activeDownloadId);
        if (u != null) return u;
      } catch (Exception ignored) {}
    }
    if (lastYtdlFile != null && lastYtdlFile.exists()) {
      try {
        return FileProvider.getUriForFile(this, getPackageName() + ".files", lastYtdlFile);
      } catch (Exception ignored) {}
    }
    return null;
  }

  String getActiveCompletedMime() {
    if (activeDownloadId >= 0) {
      try {
        String m = getSystemService(DownloadManager.class).getMimeTypeForDownloadedFile(activeDownloadId);
        if (m != null && !m.isEmpty()) return m;
      } catch (Exception ignored) {}
    }
    return lastYtdlMime != null ? lastYtdlMime : ("mp3".equals(downloadFormat) ? "audio/mpeg" : "video/mp4");
  }

  void capturePlayerSnapshot() {
    if (exoPlayer == null || currentPlayerUri == null) {
      toast(R.string.snapshot_failed);
      return;
    }
    final Uri uri = currentPlayerUri;
    final long posUs = Math.max(0L, exoPlayer.getCurrentPosition() * 1000L);
    new Thread(() -> {
      MediaMetadataRetriever mmr = new MediaMetadataRetriever();
      Bitmap frame = null;
      try {
        mmr.setDataSource(this, uri);
        frame = mmr.getFrameAtTime(posUs, MediaMetadataRetriever.OPTION_CLOSEST);
        if (frame == null) frame = mmr.getFrameAtTime(posUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
      } catch (Exception e) {
        Log.e("Kadro", "Snapshot extraction failed", e);
      } finally {
        try { mmr.release(); } catch (Exception ignored) {}
      }
      if (frame == null) {
        toast(R.string.snapshot_failed);
        return;
      }
      String name = "Kadro_frame_" + System.currentTimeMillis() + ".jpg";
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          ContentValues cv = new ContentValues();
          cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
          cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
          cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Kadro");
          Uri out = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
          if (out == null) throw new IOException("MediaStore insert failed");
          try (OutputStream os = getContentResolver().openOutputStream(out)) {
            if (os == null || !frame.compress(Bitmap.CompressFormat.JPEG, 92, os)) {
              throw new IOException("Compress failed");
            }
          }
        } else {
          File outDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Kadro");
          if (!outDir.exists()) outDir.mkdirs();
          File outFile = new File(outDir, name);
          try (FileOutputStream fos = new FileOutputStream(outFile)) {
            if (!frame.compress(Bitmap.CompressFormat.JPEG, 92, fos)) {
              throw new IOException("Compress failed");
            }
          }
          MediaScannerConnection.scanFile(this, new String[]{outFile.getAbsolutePath()}, new String[]{"image/jpeg"}, null);
        }
        toast(R.string.snapshot_saved);
      } catch (Exception e) {
        Log.e("Kadro", "Snapshot save failed", e);
        toast(R.string.snapshot_failed);
      }
    }).start();
  }

  String makeFileName(String author, String desc, String id) {
    if (p.getBoolean("short_names", false)) {
      return Tt.safeFileName(author, "", id);
    }
    return Tt.safeFileName(author, desc, id);
  }

  boolean isOnWifi() {
    try {
      ConnectivityManager cm = getSystemService(ConnectivityManager.class);
      if (cm == null) return true;
      Network net = cm.getActiveNetwork();
      if (net == null) return false;
      NetworkCapabilities caps = cm.getNetworkCapabilities(net);
      return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    } catch (Exception ignored) {
      return true;
    }
  }

  List<String> loadRecentLinks() {
    List<String> out = new ArrayList<>();
    try {
      JSONArray arr = new JSONArray(p.getString("link_history", "[]"));
      for (int i = 0; i < arr.length(); i++) {
        String u = arr.optString(i, "");
        if (!u.isEmpty() && !out.contains(u)) out.add(u);
      }
    } catch (Exception ignored) {}
    return out;
  }

  void recordRecentLink(String url) {
    if (url == null || url.trim().isEmpty()) return;
    List<String> list = loadRecentLinks();
    list.remove(url);
    list.add(0, url);
    while (list.size() > 5) list.remove(list.size() - 1);
    JSONArray arr = new JSONArray();
    for (String u : list) arr.put(u);
    p.edit().putString("link_history", arr.toString()).apply();
    runOnUiThread(this::refreshLinkHistoryButton);
  }

  void refreshLinkHistoryButton() {
    View btn = findViewById(R.id.link_history);
    if (btn != null) btn.setVisibility(loadRecentLinks().isEmpty() ? View.GONE : View.VISIBLE);
  }

  void showRecentLinksDialog() {
    List<String> list = loadRecentLinks();
    if (list.isEmpty()) {
      toast(R.string.recent_links_empty);
      return;
    }
    String[] labels = new String[list.size()];
    for (int i = 0; i < list.size(); i++) {
      String u = list.get(i);
      String shortU = u.length() > 48 ? u.substring(0, 48) + "…" : u;
      labels[i] = MediaLinks.platform(u) + " • " + shortU;
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.recent_links)
        .setItems(labels, (d, which) -> {
          String chosen = list.get(which);
          link.setText(chosen);
          vis(R.id.clipboard_card, false);
          autoStartOnReady = false;
          showDownloadScreen(chosen);
        })
        .setNeutralButton(R.string.recent_links_clear, (d, w) -> {
          p.edit().remove("link_history").apply();
          refreshLinkHistoryButton();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  void playCompletedFile() {
    Uri uri = getActiveCompletedUri();
    if (uri == null) {
      toast(R.string.later);
      return;
    }
    String mime = getActiveCompletedMime();
    if (mime != null && mime.startsWith("image/")) {
      openFile(uri, mime, false);
      return;
    }
    String title = ((TextView) findViewById(R.id.download_name)).getText().toString();
    openInAppPlayer(uri, title);
  }

  // ---- Clipboard, Link & Queue ----
  String readClipboardTikTokUrl() {
    try {
      ClipboardManager cm = getSystemService(ClipboardManager.class);
      if (cm == null) return "";
      ClipData c = cm.getPrimaryClip();
      if (c == null || c.getItemCount() == 0) return "";
      CharSequence seq = c.getItemAt(0).coerceToText(this);
      if (seq == null) return "";
      List<String> urls = MediaLinks.links(seq.toString());
      return urls.isEmpty() ? "" : urls.get(0);
    } catch (Exception ignored) {
      return "";
    }
  }

  void checkClipboardBanner() {
    if (tab != R.id.n_home) {
      vis(R.id.clipboard_card, false);
      return;
    }
    String current = link.getText() == null ? "" : link.getText().toString().trim();
    if (!current.isEmpty()) {
      vis(R.id.clipboard_card, false);
      return;
    }
    String found = readClipboardTikTokUrl();
    detectedClipboardUrl = found;
    if (!found.isEmpty()) {
      updatePlatformBadge(findViewById(R.id.clipboard_platform), MediaLinks.platform(found));
    }
    vis(R.id.clipboard_card, !found.isEmpty());
  }

  void maybeAutoPaste() {
    if (!p.getBoolean("auto_paste", false) || tab != R.id.n_home) return;
    String current = link.getText() == null ? "" : link.getText().toString().trim();
    if (!current.isEmpty()) return;
    String found = readClipboardTikTokUrl();
    if (found.isEmpty() || found.equals(lastAutoPasted)) return;
    lastAutoPasted = found;
    link.setText(found);
    status.setText(R.string.pasted);
  }

  void shared(Intent i) {
    String t = i.getStringExtra(Intent.EXTRA_TEXT);
    if (t == null) return;
    List<String> urls = MediaLinks.links(t);
    if (urls.isEmpty()) {
      link.setText(t);
      return;
    }
    link.setText(urls.get(0));
    autoStartOnReady = p.getBoolean("instant", false);
    if (autoStartOnReady) {
      showDownloadScreen(urls.get(0));
    } else {
      View go = findViewById(R.id.go);
      if (go.isEnabled()) go.post(go::performClick);
    }
  }

  void paste() {
    String found = readClipboardTikTokUrl();
    if (found.isEmpty()) {
      status.setText(R.string.clipboard_no_link);
      return;
    }
    link.setText(found);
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
  boolean uiReady = false;
  static final String FB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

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
            boolean night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            getWindow().getDecorView().setBackgroundColor(Color.parseColor(night ? "#141218" : "#FEF7FF"));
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
          showSettingsPage(tab.getPosition(), uiReady);
        }
      }
      public void onTabUnselected(TabLayout.Tab tab) {}
      public void onTabReselected(TabLayout.Tab tab) {
        if (step < 0) ((ScrollView) findViewById(R.id.prefs_scroll)).smoothScrollTo(0, 0);
      }
    });
  }

  void showSettingsPage(int page) {
    showSettingsPage(page, uiReady);
  }

  void showSettingsPage(int page, boolean animate) {
    View content = findViewById(R.id.settings_content);
    View prefs = findViewById(R.id.prefs);
    TransitionManager.endTransitions((android.view.ViewGroup) content);
    if (animate && prefs.getVisibility() == View.VISIBLE && step < 0) {
      TransitionManager.beginDelayedTransition((android.view.ViewGroup) content, new MaterialFadeThrough());
    }
    boolean general = page == 0;
    boolean appearance = page == 1;
    boolean info = page == 2;
    vis(R.id.general_card, general);
    vis(R.id.c_autoclean, general);
    if (general) refreshAutoCleanInfo();
    for (int id : new int[]{R.id.c_theme, R.id.c_color, R.id.c_lang})
      vis(id, appearance);
    vis(R.id.c_about, info);
    vis(R.id.welcome, false);
    vis(R.id.done, false);
    ((ScrollView) findViewById(R.id.prefs_scroll)).scrollTo(0, 0);
  }

  void ensureChromeVisible() {
    View nav = findViewById(R.id.nav);
    View title = findViewById(R.id.title);
    if (nav != null) { nav.setAlpha(1f); nav.setTranslationX(0f); nav.setTranslationY(0f); nav.setVisibility(View.VISIBLE); }
    if (title != null) { title.setAlpha(1f); title.setTranslationX(0f); title.setTranslationY(0f); title.setVisibility(View.VISIBLE); }
  }

  void installCrashLogger() {
    final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
      try {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        String report = sw.toString();
        if (report.length() > 4000) report = report.substring(0, 4000);
        File f = new File(getFilesDir(), "last_crash.txt");
        try (FileOutputStream fos = new FileOutputStream(f)) {
          fos.write(report.getBytes("UTF-8"));
        }
      } catch (Throwable ignored) {}
      if (prev != null) prev.uncaughtException(t, e);
    });
  }

  void openGithubIssues() {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + REPO + "/issues")));
    } catch (ActivityNotFoundException e) {
      Log.e("Kadro", "No app can open GitHub Issues link", e);
      toast(R.string.about_open_fail);
    }
  }

  void maybeShowLastCrash() {
    File f = new File(getFilesDir(), "last_crash.txt");
    if (!f.exists()) return;
    try {
      String report = new String(Files.readAllBytes(f.toPath()), "UTF-8");
      f.delete();
      if (report.trim().isEmpty()) return;
      final String text = report;
      new MaterialAlertDialogBuilder(this)
          .setTitle(R.string.crash_dialog_title)
          .setMessage(text)
          .setPositiveButton(R.string.copy_caption, (d, w) -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Kadro crash", text));
            toast(R.string.caption_copied);
          })
          .setNeutralButton(R.string.crash_report_github, (d, w) -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Kadro crash", text));
            openGithubIssues();
          })
          .setNegativeButton(android.R.string.ok, null)
          .show();
    } catch (Throwable ignored) {
      f.delete();
    }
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
    android.view.ViewGroup root = findViewById(R.id.root);
    TransitionManager.endTransitions(root);
    if (uiReady && step >= 0)
      TransitionManager.beginDelayedTransition(root, new MaterialSharedAxis(MaterialSharedAxis.X, true));
    if (step < 0) {
      vis(R.id.welcome, false);
      vis(R.id.done, false);
      vis(R.id.settings_tabs, true);
      ensureChromeVisible();
      showSettingsPage(p.getInt("settings_tab", 0), false);
    } else {
      vis(R.id.welcome, step == 0);
      vis(R.id.settings_tabs, false);
      vis(R.id.done, true);
      vis(R.id.nav, false);
      vis(R.id.title, false);
      vis(R.id.c_lang, step == 1);
      for (int id : new int[]{R.id.c_theme, R.id.c_color}) vis(id, step == 2);
      vis(R.id.general_card, false);
      vis(R.id.c_autoclean, false);
      vis(R.id.c_about, false);
      ((Button) findViewById(R.id.done)).setText(step < 2 ? R.string.next : R.string.done);
    }
  }

  String dir(String n) {
    if (!p.getBoolean("gallery", false)) return Environment.DIRECTORY_DOWNLOADS;
    return n.endsWith(".mp4") ? Environment.DIRECTORY_MOVIES : n.endsWith(".mp3") ? Environment.DIRECTORY_MUSIC : Environment.DIRECTORY_PICTURES;
  }

  void show(int id) {
    show(id, uiReady);
  }

  void show(int id, boolean animate) {
    android.view.ViewGroup root = findViewById(R.id.root);
    TransitionManager.endTransitions(root);
    if (animate && uiReady && step < 0)
      TransitionManager.beginDelayedTransition(root, new MaterialFadeThrough());
    tab = id;
    hideKeyboard();
    if (step < 0) {
      ensureChromeVisible();
    }
    releasePlayer();
    findViewById(R.id.download_screen).setVisibility(View.GONE);
    findViewById(R.id.player_overlay).setVisibility(View.GONE);
    findViewById(R.id.hist).setVisibility(id == R.id.n_hist ? View.VISIBLE : View.GONE);
    if (id == R.id.n_hist) history();
    findViewById(R.id.home).setVisibility(id == R.id.n_home ? View.VISIBLE : View.GONE);
    if (id == R.id.n_home) {
      refreshRecentDownloads();
      checkClipboardBanner();
    }
    findViewById(R.id.prefs).setVisibility(id == R.id.n_cfg ? View.VISIBLE : View.GONE);
    if (id == R.id.n_cfg && step < 0) {
      vis(R.id.welcome, false);
      vis(R.id.done, false);
      vis(R.id.settings_tabs, true);
      showSettingsPage(p.getInt("settings_tab", 0), false);
    }
  }

  void submitLink() {
    List<String> found = MediaLinks.links(link.getText().toString());
    if (found.size() == 1 && found.get(0).contains("youtube.com/playlist?")) { hideKeyboard(); playlist(found.get(0)); return; }
    hideKeyboard();
    String entered = link.getText() == null ? "" : link.getText().toString().trim();
    if (entered.isEmpty()) {
      status.setText(R.string.bad);
      return;
    }
    List<String> urls = MediaLinks.links(entered);
    if (urls.isEmpty()) {
      link.setText("");
      status.setText("");
      Snackbar.make(findViewById(R.id.root), R.string.invalid_removed, Snackbar.LENGTH_LONG)
          .setAction(R.string.undo, v -> link.setText(entered))
          .show();
      return;
    }
    if (urls.size() >= 2) {
      detectedQueueUrls = urls;
      startQueueDownload();
      return;
    }
    link.setText(urls.get(0));
    status.setText("");
    autoStartOnReady = false;
    showDownloadScreen(urls.get(0));
  }

  boolean pasteWanted;

  @Override public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    if (focus && pasteWanted && step < 0) { pasteWanted = false; pasteAndGo(); }
  }

  void startExtras(Bundle b) {
    if (b == null) pasteWanted = "pl.pobieracz.PASTE".equals(getIntent().getAction());
    List<String> need = new ArrayList<>();
    if (Build.VERSION.SDK_INT <= 29) need.add(android.Manifest.permission.WRITE_EXTERNAL_STORAGE);
    if (Build.VERSION.SDK_INT >= 33) need.add(android.Manifest.permission.POST_NOTIFICATIONS);
    need.removeIf(x -> checkSelfPermission(x) == android.content.pm.PackageManager.PERMISSION_GRANTED);
    if (b == null && !need.isEmpty()) requestPermissions(need.toArray(new String[0]), 7);
    long now = System.currentTimeMillis();
    if (b == null && now - p.getLong("engine_at", 0) > 7L * 24 * 3600 * 1000 && isOnWifi()) {
      new Thread(() -> {
        try {
          if (!waitForYtdlReady()) return;
          YoutubeDL.getInstance().updateYoutubeDL(getApplicationContext(), YoutubeDL.UpdateChannel._STABLE);
          p.edit().putLong("engine_at", now).apply();
        } catch (Throwable e) { Log.w("Kadro", "engine update", e); }
      }).start();
    }
  }

  void playlist(String url) {
    toast(R.string.wait);
    new Thread(() -> {
      try {
        if (!waitForYtdlReady()) throw new IOException("engine");
        YoutubeDLRequest req = new YoutubeDLRequest(url);
        req.addOption("--flat-playlist");
        req.addOption("--dump-single-json");
        req.addOption("--playlist-end", "25");
        JSONArray entries = new JSONObject(YoutubeDL.getInstance().execute(req, null, null).getOut()).getJSONArray("entries");
        List<String> urls = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++)
          urls.add("https://www.youtube.com/watch?v=" + entries.getJSONObject(i).getString("id"));
        if (urls.isEmpty()) throw new IOException("empty playlist");
        runOnUiThread(() -> {
          if (isFinishing() || isDestroyed()) return;
          new MaterialAlertDialogBuilder(this).setMessage(getString(R.string.playlist_q, urls.size()))
              .setPositiveButton(R.string.queue_continue, (d, w) -> {
                detectedQueueUrls.clear();
                detectedQueueUrls.addAll(urls);
                startQueueDownload(true);
              })
              .setNegativeButton(android.R.string.cancel, null).show();
        });
      } catch (Throwable e) {
        Log.e("Kadro", "playlist", e);
        runOnUiThread(() -> toast(R.string.fail));
      }
    }).start();
  }

  void startQueueDownload() {
    startQueueDownload(false);
  }

  void startQueueDownload(boolean confirmedMobile) {
    final List<String> queue = new ArrayList<>(detectedQueueUrls);
    if (queue.isEmpty()) return;
    if (!confirmedMobile && queue.size() >= 2 && !isOnWifi()) {
      new MaterialAlertDialogBuilder(this)
          .setTitle(R.string.queue_mobile_title)
          .setMessage(getString(R.string.queue_mobile_msg, queue.size()))
          .setPositiveButton(R.string.queue_continue, (d, w) -> startQueueDownload(true))
          .setNegativeButton(android.R.string.cancel, null)
          .show();
      return;
    }
    for (String u : queue) recordRecentLink(u);
    final String fmt = downloadFormat;
    final String qual = downloadQuality;
    toast(R.string.queue_started);
    vis(R.id.queue_all, false);
    status.setText(getString(R.string.queue_progress, queue.size()));
    Work.begin(this);
    new Thread(() -> {
      int queued = 0;
      for (String u : queue) {
        try {
          if (MediaLinks.isTikTok(u)) {
            try {
              JSONObject item = fetchItem(u);
              String baseName = makeFileName(
                  item.getJSONObject("author").optString("uniqueId", "tiktok"),
                  item.optString("desc", ""),
                  item.optString("id", "video"));
              if ("mp3".equals(fmt)) {
                save(item.getJSONObject("music").getString("playUrl"), baseName + ".mp3");
              } else if (item.has("imagePost")) {
                JSONArray a = item.getJSONObject("imagePost").getJSONArray("images");
                for (int i = 0; i < a.length(); i++) {
                  save(a.getJSONObject(i).getJSONObject("imageURL").getJSONArray("urlList").getString(0),
                      baseName + "_" + (i + 1) + ".jpg");
                }
              } else {
                JSONObject video = item.getJSONObject("video");
                String vUrl = "best".equals(qual) ? video.optString("best", video.optString("playAddr"))
                    : "low".equals(qual) ? video.optString("low", video.optString("playAddr"))
                    : video.optString("playAddr", video.optString("best"));
                save(vUrl, baseName + ".mp4");
              }
              queued++;
              continue;
            } catch (Exception ttErr) {
              Log.w("Kadro", "TikTok parser fallback to yt-dlp for queue item", ttErr);
            }
          }
          if (waitForYtdlReady()) {
            YoutubeDLRequest infoReq = new YoutubeDLRequest(u);
            infoReq.addOption("--no-playlist");
            VideoInfo vi = YoutubeDL.getInstance().getInfo(infoReq);
            String ext = "mp3".equals(fmt) ? "mp3" : "mp4";
            String baseName = makeFileName(
                vi.getUploader() != null ? vi.getUploader() : MediaLinks.platform(u).toLowerCase(Locale.ROOT),
                vi.getTitle() != null ? vi.getTitle() : "",
                vi.getId() != null ? vi.getId() : "media");
            File outDir = new File(Environment.getExternalStoragePublicDirectory(dir("." + ext)), "Kadro");
            if (!outDir.exists()) outDir.mkdirs();
            YoutubeDLRequest dlReq = buildYtdlDownloadRequest(u, fmt, qual, outDir, baseName);
            YoutubeDL.getInstance().execute(dlReq, "q_" + System.nanoTime(), null);
            File saved = findDownloadedFile(outDir, baseName, ext);
            if (saved != null) registerYtdlFile(saved, ext);
            queued++;
          }
        } catch (Exception e) {
          Log.e("Kadro", "Queue item failed: " + u, e);
        }
      }
      Work.end(this, queued > 0);
      final int doneCount = queued;
      runOnUiThread(() -> {
        status.setText(getString(R.string.queue_done, doneCount, queue.size()));
        refreshRecentDownloads();
      });
    }).start();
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

  void updateYtdlQualityChipLabels() {
    ((Chip) findViewById(R.id.quality_best)).setText(R.string.youtube_quality_best);
    ((Chip) findViewById(R.id.quality_medium)).setText(R.string.youtube_quality_medium);
    ((Chip) findViewById(R.id.quality_low)).setText(R.string.youtube_quality_low);
  }

  void setChipLabel(int chipId, int baseRes, String resLabel, long sizeBytes) {
    StringBuilder sb = new StringBuilder(resLabel.isEmpty() ? getString(baseRes) : resLabel);
    if (sizeBytes > 0) sb.append(" • ").append(android.text.format.Formatter.formatShortFileSize(this, sizeBytes));
    ((Chip) findViewById(chipId)).setText(sb.toString());
  }

  void updateQualitySectionVisibility() {
    boolean isImage = pendingMedia != null && pendingMedia.has("imagePost");
    boolean showQuality = "mp4".equals(downloadFormat) && !isImage;
    vis(R.id.download_quality_title, showQuality);
    vis(R.id.download_quality, showQuality);
    boolean isYt = MediaLinks.PLATFORM_YOUTUBE.equals(pendingPlatform);
    vis(R.id.download_options_card, !isImage);
    vis(R.id.download_subtitles, isYt && "mp4".equals(downloadFormat));
  }

  void saveUrlForDownload(long dmId, String url) {
    if (dmId < 0 || url == null || url.isEmpty()) return;
    try {
      JSONObject map = new JSONObject(p.getString("dl_url_map", "{}"));
      map.put(String.valueOf(dmId), url);
      if (map.length() > 200) {
        String first = map.keys().next();
        map.remove(first);
      }
      p.edit().putString("dl_url_map", map.toString()).apply();
    } catch (Exception ignored) {}
  }

  String getUrlForDownload(long dmId) {
    try {
      JSONObject map = new JSONObject(p.getString("dl_url_map", "{}"));
      return map.optString(String.valueOf(dmId), "");
    } catch (Exception ignored) {
      return "";
    }
  }

  long findExistingDownloadForUrl(String url) {
    if (url == null || url.isEmpty()) return -1;
    try {
      JSONObject map = new JSONObject(p.getString("dl_url_map", "{}"));
      DownloadManager dm = getSystemService(DownloadManager.class);
      java.util.Iterator<String> keys = map.keys();
      while (keys.hasNext()) {
        String k = keys.next();
        if (url.equals(map.optString(k))) {
          long id = Long.parseLong(k);
          Uri u = dm.getUriForDownloadedFile(id);
          if (u != null && isUriReadable(u)) return id;
        }
      }
    } catch (Exception ignored) {}
    return -1;
  }

  void showDownloadScreen(String url) {
    showDownloadScreenInternal(url, false);
  }

  void showDownloadScreenInternal(String url, boolean skipDupCheck) {
    hideKeyboard();
    if (!skipDupCheck) {
      long existingId = findExistingDownloadForUrl(url);
      if (existingId >= 0 && isAlive()) {
        new MaterialAlertDialogBuilder(this)
            .setTitle(R.string.duplicate_title)
            .setMessage(R.string.duplicate_msg)
            .setPositiveButton(R.string.duplicate_again, (d, w) -> showDownloadScreenInternal(url, true))
            .setNegativeButton(R.string.duplicate_open, (d, w) -> {
              DownloadManager dm = getSystemService(DownloadManager.class);
              Uri u = dm.getUriForDownloadedFile(existingId);
              if (u != null) openFile(u, dm.getMimeTypeForDownloadedFile(existingId), false);
            })
            .show();
        return;
      }
    }
    TextView tsStart = findViewById(R.id.download_trim_start);
    TextView tsEnd = findViewById(R.id.download_trim_end);
    if (tsStart != null) tsStart.setText("");
    if (tsEnd != null) tsEnd.setText("");
    CompoundButton subSw = findViewById(R.id.download_subtitles);
    if (subSw != null) subSw.setChecked(false);
    pendingUrl = url;
    pendingMedia = null;
    pendingVideoInfo = null;
    pendingYtdlMeta = null;
    lastYtdlFile = null;
    lastYtdlMime = null;
    activeDownloadId = -1;
    pendingPlatform = MediaLinks.platform(url);
    recordRecentLink(url);
    if (p.getBoolean("yt_audio_default", false) && MediaLinks.PLATFORM_YOUTUBE.equals(pendingPlatform)) {
      downloadFormat = "mp3";
      check(R.id.download_format, "mp3");
    } else {
      String savedFmt = p.getString("download_format", "mp4");
      if (!"mp4".equals(savedFmt) && !"mp3".equals(savedFmt)) savedFmt = "mp4";
      downloadFormat = savedFmt;
      check(R.id.download_format, savedFmt);
    }
    updatePlatformBadge(findViewById(R.id.download_platform), pendingPlatform);
    pendingYtdlMeta = null;
    findViewById(R.id.download_info_card).setVisibility(View.GONE);
    TextView dur = findViewById(R.id.download_duration);
    dur.setText("");
    dur.setVisibility(View.GONE);
    resetQualityChipLabels();
    ((TextView) findViewById(R.id.download_name)).setText(R.string.preparing);
    ((TextView) findViewById(R.id.download_error)).setVisibility(View.GONE);
    ((ImageView) findViewById(R.id.download_preview)).setImageResource(R.drawable.ic_bg);
    findViewById(R.id.download_actions).setVisibility(View.GONE);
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
    cancelActiveYtdl();
    releasePlayer();
    android.view.ViewGroup root = findViewById(R.id.root);
    TransitionManager.endTransitions(root);
    if (uiReady)
      TransitionManager.beginDelayedTransition(root, new MaterialSharedAxis(MaterialSharedAxis.X, false));
    findViewById(R.id.download_screen).setVisibility(View.GONE);
    if (downloadBackCallback != null) downloadBackCallback.setEnabled(false);
    findViewById(R.id.home).setVisibility(View.VISIBLE);
    ensureChromeVisible();
    refreshRecentDownloads();
    checkClipboardBanner();
  }

  final StringBuffer captions = new StringBuffer();

  String formatCount(long n) {
    if (n >= 1_000_000L) return String.format(Locale.ROOT, "%.1fM", n / 1_000_000.0);
    if (n >= 1_000L) return String.format(Locale.ROOT, "%.1fK", n / 1_000.0);
    return String.valueOf(n);
  }

  void populateDownloadInfo(String author, int durationSec, long views, long likes, long comments, long shares) {
    View card = findViewById(R.id.download_info_card);
    TextView authorView = findViewById(R.id.download_author);
    TextView durView = findViewById(R.id.download_duration);
    TextView statsView = findViewById(R.id.download_stats);

    String cleanAuthor = author == null ? "" : author.trim();
    if (!cleanAuthor.isEmpty() && !cleanAuthor.startsWith("@") && !"TikTok".equalsIgnoreCase(cleanAuthor)) {
      cleanAuthor = "@" + cleanAuthor;
    }
    authorView.setText(cleanAuthor);

    String durText = formatDuration(durationSec);
    if (!durText.isEmpty()) {
      durView.setText(durText);
      durView.setVisibility(View.VISIBLE);
    } else {
      durView.setVisibility(View.GONE);
    }

    List<String> parts = new ArrayList<>();
    if (views > 0) parts.add(getString(R.string.info_views, formatCount(views)));
    if (likes > 0) parts.add(getString(R.string.info_likes, formatCount(likes)));
    if (comments > 0) parts.add(getString(R.string.info_comments, formatCount(comments)));
    if (shares > 0) parts.add(getString(R.string.info_shares, formatCount(shares)));

    if (!parts.isEmpty()) {
      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < parts.size(); i++) {
        if (i > 0) sb.append(" • ");
        sb.append(parts.get(i));
      }
      statsView.setText(sb.toString());
      statsView.setVisibility(View.VISIBLE);
    } else {
      statsView.setVisibility(View.GONE);
    }

    boolean any = !cleanAuthor.isEmpty() || !durText.isEmpty() || !parts.isEmpty();
    card.setVisibility(any ? View.VISIBLE : View.GONE);
  }

  void updateYtdlQualityChipLabelsWithSizes(long bestBytes, long medBytes, long lowBytes) {
    setChipLabel(R.id.quality_best, R.string.youtube_quality_best, "", bestBytes);
    setChipLabel(R.id.quality_medium, R.string.youtube_quality_medium, "", medBytes);
    setChipLabel(R.id.quality_low, R.string.youtube_quality_low, "", lowBytes);
  }

  long[] computeYtdlBucketSizes(JSONObject json) {
    long bestV = 0, medV = 0, lowV = 0, bestAudio = 0;
    double duration = json.optDouble("duration", 0);
    JSONArray formats = json.optJSONArray("formats");
    if (formats == null) return new long[]{0, 0, 0};
    for (int i = 0; i < formats.length(); i++) {
      JSONObject f = formats.optJSONObject(i);
      if (f == null) continue;
      String vcodec = f.optString("vcodec", "none");
      String acodec = f.optString("acodec", "none");
      long sz = f.optLong("filesize", 0);
      if (sz <= 0) sz = f.optLong("filesize_approx", 0);
      if (sz <= 0 && duration > 0) {
        double tbr = f.optDouble("tbr", 0);
        if (tbr > 0) sz = (long) ((tbr * 1000.0 * duration) / 8.0);
      }
      if ("none".equals(vcodec) && !"none".equals(acodec)) {
        if (sz > bestAudio) bestAudio = sz;
        continue;
      }
      if (!"none".equals(vcodec) && sz > 0) {
        int h = f.optInt("height", 0);
        boolean hasAudio = !"none".equals(acodec);
        long total = hasAudio ? sz : sz;
        if (total > bestV) bestV = total;
        if (h > 0 && h <= 720 && total > medV) medV = total;
        if (h > 0 && h <= 480 && total > lowV) lowV = total;
      }
    }
    long outBest = bestV > 0 ? bestV + (bestAudio > 0 ? bestAudio : 0) : 0;
    long outMed = medV > 0 ? medV + (bestAudio > 0 ? bestAudio : 0) : 0;
    long outLow = lowV > 0 ? lowV + (bestAudio > 0 ? bestAudio : 0) : 0;
    return new long[]{outBest, outMed, outLow};
  }

  boolean isUriReadable(Uri uri) {
    if (uri == null) return false;
    try (AssetFileDescriptor afd = getContentResolver().openAssetFileDescriptor(uri, "r")) {
      return afd != null && afd.getLength() != 0;
    } catch (Throwable e) {
      return false;
    }
  }

  void loadHistoryThumbnail(Uri uri, boolean isVideo, boolean isPhoto, ImageView thumbView, ImageView iconView) {
    if (uri == null || (!isVideo && !isPhoto)) {
      thumbView.setVisibility(View.GONE);
      iconView.setVisibility(View.VISIBLE);
      return;
    }
    final String key = uri.toString();
    thumbView.setTag(key);
    thumbView.setVisibility(View.GONE);
    iconView.setVisibility(View.VISIBLE);

    if (thumbPool.isShutdown()) return;
    try {
      thumbPool.execute(() -> {
        try {
      if (!isUriReadable(uri)) {
        thumbCache.remove(key);
        return;
      }
      Bitmap bm = thumbCache.get(key);
      if (bm == null) {
        if (isVideo) {
          MediaMetadataRetriever mmr = new MediaMetadataRetriever();
          try {
            mmr.setDataSource(this, uri);
            bm = mmr.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
          } catch (Exception ignored) {
          } finally {
            try { mmr.release(); } catch (Exception ignored) {}
          }
        } else if (isPhoto) {
          try (InputStream boundsIn = getContentResolver().openInputStream(uri)) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(boundsIn, null, opts);
            int sample = 1;
            while (opts.outWidth / sample > 220 || opts.outHeight / sample > 220) sample *= 2;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
              BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
              decodeOpts.inSampleSize = sample;
              bm = BitmapFactory.decodeStream(in, null, decodeOpts);
            }
          } catch (Exception ignored) {}
        }
        if (bm != null) {
          int w = bm.getWidth();
          int h = bm.getHeight();
          if (w > 240 || h > 240) {
            float scale = 240f / Math.max(w, h);
            bm = Bitmap.createScaledBitmap(bm, Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), true);
          }
          thumbCache.put(key, bm);
        }
      }
      final Bitmap finalBm = bm;
      if (finalBm != null) {
        runOnUiThread(() -> {
          if (key.equals(thumbView.getTag())) {
            thumbView.setImageBitmap(finalBm);
            thumbView.setVisibility(View.VISIBLE);
            iconView.setVisibility(View.GONE);
          }
        });
      }
        } catch (Throwable ignored) {}
      });
    } catch (Throwable ignored) {}
  }

  View inflateMediaCard(ViewGroup parent, String title, String subtitle, int iconRes, View.OnClickListener onClick) {
    View card = getLayoutInflater().inflate(R.layout.row, parent, false);
    ((TextView) card.findViewById(R.id.row_title)).setText(title);
    ((TextView) card.findViewById(R.id.row_subtitle)).setText(subtitle);
    ((ImageView) card.findViewById(R.id.row_icon)).setImageResource(iconRes);
    card.setOnClickListener(onClick);
    return card;
  }

  void refreshRecentDownloads() {
    LinearLayout recentList = findViewById(R.id.recent_list);
    recentList.removeAllViews();
    DownloadManager dm = getSystemService(DownloadManager.class);
    DateFormat df = DateFormat.getDateInstance(DateFormat.SHORT);
    int added = 0;
    try (Cursor c = dm.query(new DownloadManager.Query())) {
      if (c != null && c.moveToLast()) {
        do {
          int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
          if (st != DownloadManager.STATUS_SUCCESSFUL) continue;
          long id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
          String title = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
          if (title == null) title = "Kadro";
          long size = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
          long ts = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP));
          String sub = (size > 0 ? android.text.format.Formatter.formatShortFileSize(this, size) + " • " : "")
              + (ts > 0 ? df.format(new Date(ts)) : "");
          int icon = title.endsWith(".mp3") ? R.drawable.ic_audio
              : title.endsWith(".mp4") ? R.drawable.ic_play
              : R.drawable.ic_image;
          final String fTitle = title;
          Uri rowUri = dm.getUriForDownloadedFile(id);
          boolean isVid = title.endsWith(".mp4");
          boolean isImg = title.endsWith(".jpg") || title.endsWith(".jpeg") || title.endsWith(".png") || title.endsWith(".webp");
          View card = inflateMediaCard(recentList, title, sub, icon, v -> {
            Uri u = dm.getUriForDownloadedFile(id);
            String mime = dm.getMimeTypeForDownloadedFile(id);
            if (u != null && mime != null && (mime.startsWith("video/") || mime.startsWith("audio/"))) {
              openInAppPlayer(u, fTitle);
            } else {
              item(dm, id, fTitle);
            }
          });
          loadHistoryThumbnail(rowUri, isVid, isImg, card.findViewById(R.id.row_thumb), card.findViewById(R.id.row_icon));
          recentList.addView(card);
          added++;
        } while (added < 3 && c.moveToPrevious());
      }
    } catch (Exception ignored) {
    }
    vis(R.id.recent_section, added > 0);
  }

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
          refreshRecentDownloads();
          refreshAutoCleanInfo();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  static class HistRow {
    long id, size, ts;
    int status;
    String title;
    boolean isAudio, isVideo, isPhoto;
  }

  void history() {
    LinearLayout list = findViewById(R.id.list);
    list.removeAllViews();
    DownloadManager dm = getSystemService(DownloadManager.class);
    DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
    int totalCount = 0, videoCount = 0, audioCount = 0;
    long totalBytes = 0;
    List<HistRow> rows = new ArrayList<>();
    try (Cursor c = dm.query(new DownloadManager.Query())) {
      if (c != null && c.moveToFirst()) {
        do {
          HistRow r = new HistRow();
          r.id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
          r.title = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
          if (r.title == null) r.title = "Kadro";
          r.status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
          r.size = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
          r.ts = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP));
          r.isAudio = r.title.endsWith(".mp3");
          r.isVideo = r.title.endsWith(".mp4");
          r.isPhoto = r.title.endsWith(".jpg") || r.title.endsWith(".jpeg") || r.title.endsWith(".png") || r.title.endsWith(".webp");
          totalCount++;
          if (r.isVideo) videoCount++;
          if (r.isAudio) audioCount++;
          if (r.size > 0) totalBytes += r.size;

          if ("video".equals(historyFilter) && !r.isVideo) continue;
          if ("audio".equals(historyFilter) && !r.isAudio) continue;
          if ("photo".equals(historyFilter) && !r.isPhoto) continue;
          if (!"all".equals(historyDateFilter) && r.ts > 0) {
            if ("today".equals(historyDateFilter)) {
              Calendar cal = Calendar.getInstance();
              cal.set(Calendar.HOUR_OF_DAY, 0);
              cal.set(Calendar.MINUTE, 0);
              cal.set(Calendar.SECOND, 0);
              cal.set(Calendar.MILLISECOND, 0);
              if (r.ts < cal.getTimeInMillis()) continue;
            } else if ("week".equals(historyDateFilter)) {
              if (r.ts < System.currentTimeMillis() - (7L * DAY_MS)) continue;
            }
          }
          if (!historyQuery.isEmpty() && !r.title.toLowerCase(Locale.ROOT).contains(historyQuery)) continue;
          rows.add(r);
        } while (c.moveToNext());
      }
    }
    java.util.Collections.sort(rows, (a, b) -> {
      if ("oldest".equals(historySort)) return Long.compare(a.ts, b.ts);
      if ("largest".equals(historySort)) return Long.compare(b.size, a.size);
      if ("name".equals(historySort)) return a.title.compareToIgnoreCase(b.title);
      return Long.compare(b.ts, a.ts);
    });
    int shownCount = 0;
    for (HistRow r : rows) {
      String badge = r.status == DownloadManager.STATUS_SUCCESSFUL ? "✓"
          : r.status == DownloadManager.STATUS_FAILED ? "✗" : "⏳";
      StringBuilder sub = new StringBuilder(badge);
      if (r.size > 0) sub.append(" • ").append(android.text.format.Formatter.formatShortFileSize(this, r.size));
      if (r.ts > 0) sub.append(" • ").append(df.format(new Date(r.ts)));
      Uri rowUri = r.status == DownloadManager.STATUS_SUCCESSFUL ? dm.getUriForDownloadedFile(r.id) : null;
      View card = inflateMediaCard(list, r.title, sub.toString(),
          r.isAudio ? R.drawable.ic_audio : r.isVideo ? R.drawable.ic_video : R.drawable.ic_image,
          v -> item(dm, r.id, r.title));
      loadHistoryThumbnail(rowUri, r.isVideo, r.isPhoto, card.findViewById(R.id.row_thumb), card.findViewById(R.id.row_icon));
      card.setAlpha(0);
      card.setTranslationY(24);
      card.animate().alpha(1).translationY(0).setStartDelay(Math.min(shownCount, 8) * 30L);
      list.addView(card);
      shownCount++;
    }
    TextView stats = findViewById(R.id.history_stats);
    if (totalCount > 0) {
      stats.setText(getString(R.string.history_stats_fmt_v2, totalCount,
          android.text.format.Formatter.formatShortFileSize(this, totalBytes), videoCount, audioCount));
    } else {
      stats.setText("");
    }
    vis(R.id.history_clear, totalCount > 0);
    if (shownCount == 0) {
      TextView t = new TextView(this);
      t.setText(R.string.empty);
      t.setPadding(8, 24, 8, 8);
      list.addView(t);
    }
  }

  void item(DownloadManager dm, long id, String title) {
    String[] actions = {
        getString(R.string.play_in_app),
        getString(R.string.open),
        getString(R.string.open_in_files),
        getString(R.string.share),
        getString(R.string.copy_link),
        getString(R.string.move_to_trash)
    };
    new MaterialAlertDialogBuilder(this).setTitle(title).setItems(actions, (d, i) -> {
      if (i == 4) {
        String srcUrl = getUrlForDownload(id);
        if (srcUrl == null || srcUrl.isEmpty()) {
          toast(R.string.no_source_link);
        } else {
          ClipboardManager cm = getSystemService(ClipboardManager.class);
          if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Kadro", srcUrl));
          toast(R.string.link_copied);
        }
        return;
      }
      Uri u = dm.getUriForDownloadedFile(id);
      if (i == 5) {
        if (u != null) {
          List<Uri> ul = new ArrayList<>(); ul.add(u);
          List<Long> il = new ArrayList<>(); il.add(id);
          moveUrisToTrash(ul, il);
        } else {
          dm.remove(id);
          history();
          refreshRecentDownloads();
        }
        return;
      }
      if (u == null) { Toast.makeText(this, R.string.later, Toast.LENGTH_SHORT).show(); return; }
      String type = dm.getMimeTypeForDownloadedFile(id);
      if (i == 0 && type != null && (type.startsWith("video/") || type.startsWith("audio/"))) {
        openInAppPlayer(u, title);
      } else if (i == 0 || i == 1 || i == 2) {
        openFile(u, type, i == 2);
      } else {
        shareFile(u, type, title);
      }
    }).show();
  }

  void openCompletedFile(boolean inFiles) {
    Uri uri = getActiveCompletedUri();
    if (uri == null) {
      toast(R.string.later);
      return;
    }
    openFile(uri, getActiveCompletedMime(), inFiles);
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
    Uri uri = getActiveCompletedUri();
    if (uri == null) {
      toast(R.string.later);
      return;
    }
    shareFile(uri, getActiveCompletedMime(), getString(R.string.download_title));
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
    String caption = "";
    if (pendingMedia != null) {
      caption = pendingMedia.optString("desc", "");
    } else if (pendingYtdlMeta != null) {
      caption = pendingYtdlMeta.optString("description", "");
      if (caption.isEmpty()) caption = pendingYtdlMeta.optString("title", "");
    } else if (pendingVideoInfo != null) {
      if (pendingVideoInfo.getDescription() != null && !pendingVideoInfo.getDescription().isEmpty()) {
        caption = pendingVideoInfo.getDescription();
      } else if (pendingVideoInfo.getTitle() != null) {
        caption = pendingVideoInfo.getTitle();
      }
    }
    if (caption.isEmpty()) {
      toast(R.string.copy_caption_empty);
      return;
    }
    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Kadro caption", caption));
    toast(R.string.caption_copied);
  }

  void startNewLink() {
    pendingMedia = null;
    pendingVideoInfo = null;
    lastYtdlFile = null;
    lastYtdlMime = null;
    activeDownloadId = -1;
    cancelActiveYtdl();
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

  boolean waitForYtdlReady() {
    long deadline = SystemClock.elapsedRealtime() + 15000L;
    while (!ytdlInitDone && SystemClock.elapsedRealtime() < deadline) {
      try { Thread.sleep(200); } catch (InterruptedException ignored) { return false; }
    }
    return ytdlReady;
  }

  void loadPreviewBitmap(String coverUrl) {
    if (coverUrl == null || coverUrl.isEmpty()) return;
    try (InputStream in = new URL(coverUrl).openStream()) {
      Bitmap bm = BitmapFactory.decodeStream(in);
      if (bm != null && !isFinishing() && !isDestroyed()) {
        runOnUiThread(() -> {
          if (!isFinishing() && !isDestroyed()) {
            ((ImageView) findViewById(R.id.download_preview)).setImageBitmap(bm);
          }
        });
      }
    } catch (Exception ignored) {
    }
  }

  String cleanFacebookUrl(String candidate) {
    try {
      if (candidate == null || candidate.isEmpty()) return candidate;
      Uri nu = Uri.parse(candidate);
      Uri.Builder b = nu.buildUpon().clearQuery();
      for (String key : nu.getQueryParameterNames()) {
        if ("rdid".equals(key) || "_fb_noscript".equals(key) || "share_url".equals(key)
            || "_rdr".equals(key) || "mibextid".equals(key) || "sfnsn".equals(key)) continue;
        String val = nu.getQueryParameter(key);
        if (val != null) b.appendQueryParameter(key, val);
      }
      return b.build().toString();
    } catch (Exception ignored) {
      return candidate;
    }
  }

  String unwrapFacebookLoginNext(String candidate) {
    String cur = candidate;
    for (int i = 0; i < 3; i++) {
      try {
        if (cur == null || !cur.contains("/login")) break;
        Uri u = Uri.parse(cur);
        String next = u.getQueryParameter("next");
        if (next == null || next.isEmpty()) break;
        cur = cleanFacebookUrl(next);
      } catch (Exception ignored) {
        break;
      }
    }
    return cleanFacebookUrl(cur);
  }

  String extractFacebookCanonicalFromHtml(String html) {
    if (html == null || html.isEmpty()) return null;
    String[] patterns = {
      "<meta[^>]+property=[\"']og:url[\"'][^>]+content=[\"']([^\"']+)[\"']",
      "<link[^>]+rel=[\"']canonical[\"'][^>]+href=[\"']([^\"']+)[\"']"
    };
    for (String pat : patterns) {
      java.util.regex.Matcher m = java.util.regex.Pattern.compile(pat, java.util.regex.Pattern.CASE_INSENSITIVE).matcher(html);
      if (m.find()) {
        String found = m.group(1).replace("&amp;", "&");
        if (!found.contains("/login") && (found.contains("/reel/") || found.contains("/videos/") || found.contains("/watch") || found.contains("story.php"))) {
          return cleanFacebookUrl(found);
        }
      }
    }
    return null;
  }

  void addStoryPhpCandidates(List<String> out, String u) {
    try {
      if (u == null || !u.contains("story.php")) return;
      Uri uri = Uri.parse(u);
      String fbid = uri.getQueryParameter("story_fbid");
      String id = uri.getQueryParameter("id");
      if (fbid != null && fbid.matches("\\d+")) {
        if (id != null && id.matches("\\d+")) {
          String vUrl = "https://www.facebook.com/" + id + "/videos/" + fbid + "/";
          if (!out.contains(vUrl)) out.add(vUrl);
        }
        String wUrl = "https://www.facebook.com/watch/?v=" + fbid;
        if (!out.contains(wUrl)) out.add(wUrl);
        String rUrl = "https://www.facebook.com/reel/" + fbid + "/";
        if (!out.contains(rUrl)) out.add(rUrl);
      }
    } catch (Exception ignored) {}
  }

  List<String> facebookCandidateUrls(String url) {
    List<String> out = new ArrayList<>();
    String cleaned = unwrapFacebookLoginNext(url);
    String current = cleaned;
    String htmlCanonical = null;
    for (int hop = 0; hop < 6; hop++) {
      HttpURLConnection c = null;
      try {
        c = (HttpURLConnection) new URL(current).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setRequestMethod("GET");
        c.setRequestProperty("User-Agent", FB_UA);
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        c.setRequestProperty("Sec-Fetch-Mode", "navigate");
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        int code = c.getResponseCode();
        String loc = c.getHeaderField("Location");
        if (loc != null && !loc.isEmpty() && code >= 300 && code < 400) {
          if (!loc.startsWith("http")) loc = new URL(new URL(current), loc).toString();
          if (loc.contains("/login")) {
            String unwrapped = unwrapFacebookLoginNext(loc);
            if (!unwrapped.equals(loc) && !unwrapped.contains("/login")) {
              current = unwrapped;
              break;
            }
            break;
          }
          current = cleanFacebookUrl(loc);
          continue;
        }
        if (code >= 200 && code < 300) {
          BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
          StringBuilder sb = new StringBuilder();
          String line;
          int read = 0;
          while ((line = br.readLine()) != null && read < 120000) {
            sb.append(line).append('\n');
            read += line.length();
          }
          br.close();
          htmlCanonical = extractFacebookCanonicalFromHtml(sb.toString());
        }
        break;
      } catch (Exception ignored) {
        break;
      } finally {
        if (c != null) c.disconnect();
      }
    }
    String resolved = unwrapFacebookLoginNext(current);
    if (htmlCanonical != null && !out.contains(htmlCanonical)) out.add(htmlCanonical);
    if (resolved != null && !resolved.contains("/login") && !out.contains(resolved)) out.add(resolved);
    addStoryPhpCandidates(out, resolved);
    if (htmlCanonical != null) addStoryPhpCandidates(out, htmlCanonical);
    if (!cleaned.contains("/login") && !out.contains(cleaned)) out.add(cleaned);
    addStoryPhpCandidates(out, cleaned);
    if (out.isEmpty()) out.add(url);
    return out;
  }

  String resolveFacebookUrl(String url) {
    if (!MediaLinks.PLATFORM_FACEBOOK.equals(MediaLinks.platform(url))) return url;
    List<String> cands = facebookCandidateUrls(url);
    return cands.isEmpty() ? url : cands.get(0);
  }

  void applyYtdlPlatformOptions(YoutubeDLRequest req, String url) {
    if (MediaLinks.PLATFORM_FACEBOOK.equals(MediaLinks.platform(url))) {
      req.addOption("--user-agent", FB_UA);
      req.addOption("--add-header", "Accept-Language:en-US,en;q=0.9");
    }
  }

  void prepareMedia(String url) {
    boolean isTikTok = MediaLinks.isTikTok(url);
    Exception firstTikTokError = null;
    if (isTikTok) {
      try {
        JSONObject item = fetchItem(url);
        pendingMedia = item;
        pendingVideoInfo = null;
        String titleValue = item.optString("desc");
        if (titleValue.isEmpty()) titleValue = item.getJSONObject("author").getString("uniqueId");
        final String title = titleValue;
        final JSONObject authorObj = item.optJSONObject("author");
        final String ttAuthor = authorObj != null ? authorObj.optString("uniqueId", "") : "";
        JSONObject video = item.optJSONObject("video");
        final String cover = video != null ? video.optString("cover", "") : "";
        final int ttDur = video != null ? video.optInt("duration", 0) : 0;
        final JSONObject stObj = item.optJSONObject("stats");
        final long ttViews = stObj != null ? stObj.optLong("views", 0) : 0;
        final long ttLikes = stObj != null ? stObj.optLong("likes", 0) : 0;
        final long ttComments = stObj != null ? stObj.optLong("comments", 0) : 0;
        final long ttShares = stObj != null ? stObj.optLong("shares", 0) : 0;
        runOnUiThread(() -> {
          ((TextView) findViewById(R.id.download_name)).setText(title);
          populateDownloadInfo(ttAuthor, ttDur, ttViews, ttLikes, ttComments, ttShares);
          updateQualityChipLabels(item);
          updateQualitySectionVisibility();
          findViewById(R.id.download_start).setEnabled(true);
          if (autoStartOnReady) {
            autoStartOnReady = false;
            startDownload();
          }
        });
        loadPreviewBitmap(cover);
        return;
      } catch (Exception e) {
        firstTikTokError = e;
        Log.w("Kadro", "TikTok parser failed, trying yt-dlp fallback", e);
      }
    }

    try {
      if (!ytdlInitDone) {
        runOnUiThread(() -> ((TextView) findViewById(R.id.download_name)).setText(R.string.engine_initializing));
      }
      if (!waitForYtdlReady()) {
        throw new IOException("yt-dlp engine unavailable");
      }
      List<String> candidates = MediaLinks.PLATFORM_FACEBOOK.equals(MediaLinks.platform(url))
          ? facebookCandidateUrls(url) : java.util.Collections.singletonList(url);
      String rawJson = null;
      Throwable lastErr = null;
      String winningUrl = candidates.get(0);
      for (String cand : candidates) {
        try {
          YoutubeDLRequest req = new YoutubeDLRequest(cand);
          req.addOption("--no-playlist");
          req.addOption("--dump-json");
          applyYtdlPlatformOptions(req, cand);
          rawJson = YoutubeDL.getInstance().execute(req, null, null).getOut();
          winningUrl = cand;
          break;
        } catch (Throwable te) {
          lastErr = te;
          Log.w("Kadro", "yt-dlp candidate failed: " + cand, te);
        }
      }
      if (rawJson == null) throw (lastErr != null ? lastErr : new IOException("No response from yt-dlp"));
      pendingUrl = winningUrl;
      JSONObject meta = new JSONObject(rawJson);
      pendingYtdlMeta = meta;
      pendingVideoInfo = null;
      pendingMedia = null;
      String rawTitle = meta.optString("title", "");
      String uploader = meta.optString("uploader", meta.optString("channel", ""));
      final String title = !rawTitle.isEmpty() ? rawTitle : (!uploader.isEmpty() ? uploader : pendingPlatform);
      final int durSec = (int) Math.round(meta.optDouble("duration", 0));
      final long views = meta.optLong("view_count", 0);
      final long likes = meta.optLong("like_count", 0);
      final long comments = meta.optLong("comment_count", 0);
      final long shares = meta.optLong("repost_count", 0);
      final long[] bucketSizes = computeYtdlBucketSizes(meta);
      final String thumb = meta.optString("thumbnail", "");
      runOnUiThread(() -> {
        ((TextView) findViewById(R.id.download_name)).setText(title);
        populateDownloadInfo(uploader, durSec, views, likes, comments, shares);
        updateYtdlQualityChipLabelsWithSizes(bucketSizes[0], bucketSizes[1], bucketSizes[2]);
        updateQualitySectionVisibility();
        findViewById(R.id.download_start).setEnabled(true);
        if (autoStartOnReady) {
          autoStartOnReady = false;
          startDownload();
        }
      });
      loadPreviewBitmap(thumb);
    } catch (Throwable e) {
      Log.e("Kadro", "Media preparation failed", e);
      Throwable shown = firstTikTokError != null && !ytdlReady ? firstTikTokError : e;
      String reason = shown.getMessage();
      if (reason == null || reason.isEmpty()) reason = shown.getClass().getSimpleName();
      if (reason.length() > 450) reason = reason.substring(0, 450);
      final String detail = reason;
      final boolean isYtdlErr = !isTikTok || ytdlReady;
      runOnUiThread(() -> {
        pendingMedia = null;
        pendingVideoInfo = null;
        pendingYtdlMeta = null;
        autoStartOnReady = false;
        ((TextView) findViewById(R.id.download_name)).setText(R.string.preview_unavailable_title);
        ((TextView) findViewById(R.id.download_error)).setText(
            getString(isYtdlErr ? R.string.preview_unavailable_ytdl : R.string.preview_unavailable, detail));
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

  YoutubeDLRequest buildYtdlDownloadRequest(String url, String fmt, String qual, File outDir, String baseName) {
    YoutubeDLRequest request = new YoutubeDLRequest(url);
    request.addOption("--no-playlist");
    applyYtdlPlatformOptions(request, url);
    // Optional SponsorBlock (OFF by default) for YouTube
    if (p.getBoolean("sponsorblock", false) && MediaLinks.PLATFORM_YOUTUBE.equals(MediaLinks.platform(url))) {
      request.addOption("--sponsorblock-remove", "sponsor,intro,outro,selfpromo");
    }
    // Optional Trim (start - end)
    try {
      TextView startEt = findViewById(R.id.download_trim_start);
      TextView endEt = findViewById(R.id.download_trim_end);
      String ts = startEt == null || startEt.getText() == null ? "" : startEt.getText().toString().trim();
      String te = endEt == null || endEt.getText() == null ? "" : endEt.getText().toString().trim();
      if (!ts.isEmpty() || !te.isEmpty()) {
        String sVal = ts.isEmpty() ? "0:00" : ts;
        String eVal = te.isEmpty() ? "inf" : te;
        if (sVal.matches("[0-9:]+") && (eVal.equals("inf") || eVal.matches("[0-9:]+"))) {
          request.addOption("--download-sections", "*" + sVal + "-" + eVal);
          request.addOption("--force-keyframes-at-cuts");
        }
      }
    } catch (Exception ignored) {}
    // Optional Subtitles (.srt) for YouTube video
    try {
      CompoundButton subSw = findViewById(R.id.download_subtitles);
      if (subSw != null && subSw.isChecked() && "mp4".equals(fmt)
          && MediaLinks.PLATFORM_YOUTUBE.equals(MediaLinks.platform(url))) {
        String loc = p.getString("locale", "");
        String lang = (loc.isEmpty() || "en".equals(loc)) ? "en" : (loc + ",en");
        request.addOption("--write-subs");
        request.addOption("--write-auto-subs");
        request.addOption("--sub-lang", lang);
        request.addOption("--convert-subs", "srt");
      }
    } catch (Exception ignored) {}
    request.addOption("-o", new File(outDir, baseName + ".%(ext)s").getAbsolutePath());
    if ("mp3".equals(fmt)) {
      request.addOption("-x");
      request.addOption("--audio-format", "mp3");
      request.addOption("--audio-quality", "0");
    } else {
      String selector;
      if ("best".equals(qual)) {
        selector = "bv*[ext=mp4]+ba[ext=m4a]/b[ext=mp4]/b";
      } else if ("low".equals(qual)) {
        selector = "bv*[height<=480][ext=mp4]+ba[ext=m4a]/b[height<=480][ext=mp4]/b";
      } else {
        selector = "bv*[height<=720][ext=mp4]+ba[ext=m4a]/b[height<=720][ext=mp4]/b";
      }
      request.addOption("-f", selector);
      request.addOption("--merge-output-format", "mp4");
    }
    return request;
  }

  File findDownloadedFile(File outDir, String baseName, String ext) {
    File exact = new File(outDir, baseName + "." + ext);
    if (exact.exists() && exact.length() > 0) return exact;
    File[] matches = outDir.listFiles((d, name) -> name.startsWith(baseName + "."));
    if (matches != null && matches.length > 0) {
      File newest = matches[0];
      for (File f : matches) {
        if (f.lastModified() > newest.lastModified()) newest = f;
      }
      return newest;
    }
    return null;
  }

  long registerYtdlFile(File file, String ext) {
    String mime = "mp3".equals(ext) ? "audio/mpeg" : "video/mp4";
    lastYtdlFile = file;
    lastYtdlMime = mime;
    try {
      MediaScannerConnection.scanFile(this, new String[]{file.getAbsolutePath()}, new String[]{mime}, null);
    } catch (Exception ignored) {}
    try {
      DownloadManager dm = getSystemService(DownloadManager.class);
      long id = dm.addCompletedDownload(file.getName(), "Kadro", true, mime, file.getAbsolutePath(), file.length(), true);
      if (id >= 0) {
        saveUrlForDownload(id, pendingUrl);
        haptic(true);
        return id;
      }
    } catch (Exception e) {
      Log.w("Kadro", "addCompletedDownload skipped", e);
    }
    return -1;
  }

  void startYtdlDownload(long gen) {
    final JSONObject meta = pendingYtdlMeta;
    final String url = pendingUrl;
    final String fmt = downloadFormat;
    final String qual = downloadQuality;
    final String ext = "mp3".equals(fmt) ? "mp3" : "mp4";
    final String processId = "kadro_" + gen;
    activeYtdlProcessId = processId;
    Work.begin(this);
    new Thread(() -> {
      boolean ok = false;
      try {
        String uploader = meta != null ? meta.optString("uploader", meta.optString("channel", "")) : "";
        String author = !uploader.isEmpty() ? uploader : pendingPlatform.toLowerCase(Locale.ROOT);
        String title = meta != null ? meta.optString("title", "") : "";
        String idStr = meta != null ? meta.optString("id", "media") : "media";
        String baseName = makeFileName(author, title, idStr);
        File outDir = new File(Environment.getExternalStoragePublicDirectory(dir("." + ext)), "Kadro");
        if (!outDir.exists()) outDir.mkdirs();
        YoutubeDLRequest request = buildYtdlDownloadRequest(url, fmt, qual, outDir, baseName);
        for (int attempt = 0; ; attempt++) { try {
        YoutubeDL.getInstance().execute(request, processId, (progress, etaInSeconds, line) -> {
          if (monitorGeneration != gen) return kotlin.Unit.INSTANCE;
          final int pct = (int) Math.max(0, Math.min(100, progress));
          final long eta = etaInSeconds;
          String speed = "";
          if (line != null) {
            Matcher sm = YTDLP_SPEED_PATTERN.matcher(line);
            if (sm.find()) speed = sm.group(1);
          }
          final String fSpeed = speed;
          runOnUiThread(() -> {
            com.google.android.material.progressindicator.LinearProgressIndicator bar =
                findViewById(R.id.download_progress);
            if (progress >= 0) {
              bar.setIndeterminate(false);
              bar.setProgressCompat(pct, true);
              String label = pct + "%" + (fSpeed.isEmpty() ? "" : " • " + fSpeed);
              ((TextView) findViewById(R.id.download_progress_text)).setText(label);
            } else {
              bar.setIndeterminate(true);
              ((TextView) findViewById(R.id.download_progress_text)).setText(
                  fSpeed.isEmpty() ? getString(R.string.downloading) : getString(R.string.downloading) + " • " + fSpeed);
            }
            TextView remaining = findViewById(R.id.download_remaining);
            if (eta > 0 && eta < 3600) {
              remaining.setText(formatEta(eta));
            } else {
              remaining.setText(R.string.size_unknown);
            }
          });
          return kotlin.Unit.INSTANCE;
        });
        break;
        } catch (Exception ex) {
          if (attempt > 0 || monitorGeneration != gen || activeYtdlProcessId == null) throw ex;
          YoutubeDL.getInstance().updateYoutubeDL(getApplicationContext(), YoutubeDL.UpdateChannel._STABLE);
        } }
        if (monitorGeneration != gen) return;
        File saved = findDownloadedFile(outDir, baseName, ext);
        if (saved == null) throw new IOException("Output file not found");
        long dmId = registerYtdlFile(saved, ext);
        activeDownloadId = dmId;
        ok = true;
        runOnUiThread(() -> {
          Button startBtn = findViewById(R.id.download_start);
          startBtn.setText(R.string.download_now);
          startBtn.setVisibility(View.GONE);
          startBtn.setEnabled(false);
          findViewById(R.id.download_actions).setVisibility(View.VISIBLE);
          com.google.android.material.progressindicator.LinearProgressIndicator bar =
              findViewById(R.id.download_progress);
          bar.setIndeterminate(false);
          bar.setProgressCompat(100, true);
          ((TextView) findViewById(R.id.download_progress_text)).setText(R.string.ok);
          ((TextView) findViewById(R.id.download_remaining)).setText("");
          refreshRecentDownloads();
        });
      } catch (Throwable e) {
        if (monitorGeneration != gen) return;
        Log.e("Kadro", "yt-dlp download failed", e);
        String yMsg = e.getMessage();
        if (yMsg == null || yMsg.trim().isEmpty()) yMsg = e.getClass().getSimpleName();
        if (yMsg.length() > 140) yMsg = yMsg.substring(0, 140);
        final String fYMsg = yMsg;
        runOnUiThread(() -> {
          Button btn = findViewById(R.id.download_start);
          btn.setText(R.string.download_retry);
          btn.setVisibility(View.VISIBLE);
          btn.setEnabled(true);
          ((TextView) findViewById(R.id.download_progress_text)).setText(R.string.fail);
          ((TextView) findViewById(R.id.download_remaining)).setText(fYMsg);
        });
      } finally {
        if (processId.equals(activeYtdlProcessId)) activeYtdlProcessId = null;
        Work.end(this, ok);
      }
    }).start();
  }

  void startDownload() {
    if (pendingMedia == null && pendingYtdlMeta == null) {
      toast(R.string.wait);
      return;
    }
    if (pendingYtdlMeta != null) {
      final long gen = ++monitorGeneration;
      findViewById(R.id.download_progress_card).setVisibility(View.VISIBLE);
      findViewById(R.id.download_actions).setVisibility(View.GONE);
      Button startBtn = findViewById(R.id.download_start);
      startBtn.setEnabled(false);
      startBtn.setText(R.string.download_now);
      ((TextView) findViewById(R.id.download_remaining)).setText(R.string.size_unknown);
      startYtdlDownload(gen);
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
        String baseName = makeFileName(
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
            primary = video.optString("best", "");
          } else if ("low".equals(downloadQuality)) {
            primary = video.optString("low", "");
          } else {
            primary = video.optString("playAddr", "");
          }
          if (primary.isEmpty()) primary = video.optString("best", "");
          if (primary.isEmpty()) primary = video.optString("playAddr", "");
          if (primary.isEmpty()) primary = video.optString("downloadAddr", "");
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
      } catch (Throwable e) {
        Log.e("Kadro", "Download start failed", e);
        String msg = e.getMessage();
        if (msg == null || msg.trim().isEmpty()) msg = e.getClass().getSimpleName();
        if (msg.length() > 140) msg = msg.substring(0, 140);
        final String fMsg = msg;
        if (MediaLinks.isTikTok(pendingUrl) && ytdlReady && monitorGeneration == gen) {
          Log.w("Kadro", "TikTok DownloadManager failed, trying yt-dlp fallback", e);
          startYtdlDownload(gen);
          return;
        }
        runOnUiThread(() -> {
          Button btn = findViewById(R.id.download_start);
          btn.setText(R.string.download_retry);
          btn.setVisibility(View.VISIBLE);
          btn.setEnabled(true);
          ((TextView) findViewById(R.id.download_progress_text)).setText(R.string.fail);
          ((TextView) findViewById(R.id.download_remaining)).setText(fMsg);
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
        .setDescription("Kadro")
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
          refreshRecentDownloads();
        });
        return;
      }
      try { Thread.sleep(350); } catch (InterruptedException ignored) { return; }
    }
  }

  String formatEta(long seconds) {
    if (seconds < 1) seconds = 1;
    if (seconds < 60) return getString(R.string.remaining, seconds);
    long mins = seconds / 60;
    long rem = seconds % 60;
    return getString(R.string.remaining_min, mins, rem);
  }

  void monitorSingleWithFallback(long gen, long id, String fileName, List<String> fallbacks, int fallbackIndex) {
    DownloadManager dm = getSystemService(DownloadManager.class);
    long lastTime = 0;
    long lastBytes = 0;
    double smoothedBps = 0;

    while (monitorGeneration == gen && activeDownloadId == id) {
      try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
        if (c != null && c.moveToFirst()) {
          int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
          long downloaded = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
          long total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
          long reason = st == DownloadManager.STATUS_FAILED
              ? c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)) : 0;
          int progress = total > 0 ? (int) ((downloaded * 100L) / total) : -1;

          long now = SystemClock.elapsedRealtime();
          long etaSeconds = -1;
          if (downloaded > 0) {
            if (lastTime == 0) {
              lastTime = now;
              lastBytes = downloaded;
            } else {
              long dt = now - lastTime;
              long db = downloaded - lastBytes;
              if (dt >= 250 && db > 0) {
                double instantBps = (db * 1000.0) / dt;
                smoothedBps = smoothedBps <= 0 ? instantBps : (smoothedBps * 0.4 + instantBps * 0.6);
                lastTime = now;
                lastBytes = downloaded;
              }
            }
            boolean enoughData = downloaded >= 65536 || progress >= 5;
            if (enoughData && smoothedBps > 1024 && total > downloaded) {
              double sec = (total - downloaded) / smoothedBps;
              if (sec > 0 && sec < 3600) {
                etaSeconds = (long) Math.ceil(sec);
              }
            }
          }
          final long fEta = etaSeconds;
          final double fBps = smoothedBps;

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
            if (fBps > 1024) {
              String speedText = android.text.format.Formatter.formatShortFileSize(this, (long) fBps) + "/s";
              sizeText += " • " + speedText;
            }
            ((TextView) findViewById(R.id.download_progress_text)).setText(sizeText);
            TextView remaining = findViewById(R.id.download_remaining);
            if (fEta >= 0) remaining.setText(formatEta(fEta));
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
              if (ok) {
                ((TextView) findViewById(R.id.download_remaining)).setText("");
                refreshRecentDownloads();
              } else {
                ((TextView) findViewById(R.id.download_remaining)).setText(getString(R.string.download_failed, reason));
              }
            });
            return;
          }
        }
      }
      try { Thread.sleep(300); } catch (InterruptedException ignored) { return; }
    }
  }
}
