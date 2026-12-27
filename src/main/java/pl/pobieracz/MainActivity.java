package pl.pobieracz;

import android.app.DownloadManager;
import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.media.MediaScannerConnection;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.util.Log;
import android.util.LruCache;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebSettings;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.FileProvider;
import androidx.core.os.LocaleListCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.transition.TransitionManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.DynamicColorsOptions;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.slider.RangeSlider;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.transition.MaterialFadeThrough;
import com.google.android.material.transition.MaterialSharedAxis;
import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.mapper.VideoInfo;
import java.io.*;
import java.net.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.Collator;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.*;

public class MainActivity extends AppCompatActivity {
  String UA;
  final CookieManager cookies = new CookieManager();
  TextView link, status;
  SharedPreferences p;
  int tab = R.id.n_home;
  int step = -1;
  boolean uiReady = false;
  boolean pasteWanted = false;
  boolean autoStartOnReady = false;
  String lastAutoPasted = "";
  String dismissedClipUrl = "";

  File pendingUpdate;
  JSONObject pendingMedia;
  VideoInfo pendingVideoInfo;
  JSONObject pendingYtdlMeta;
  int pendingDurationSec = 0;
  String pendingPreviewUrl = "";
  String pendingUrl = "";
  String pendingPlatform = MediaLinks.PLATFORM_TIKTOK;
  File lastYtdlFile = null;
  String lastYtdlMime = null;

  volatile boolean ytdlReady = false;
  volatile boolean ffmpegReady = false;
  volatile boolean ytdlInitDone = false;
  volatile String activeYtdlProcessId = null;
  long activeDownloadId = -1;
  volatile long monitorGeneration = 0;

  String detectedClipboardUrl = "";
  List<String> detectedQueueUrls = new ArrayList<>();
  String downloadMode = DownloadOptions.MODE_MP4;
  String downloadQuality = "medium";
  String mp3Bitrate = "192";
  String historyFilter = "all";
  String historyDateFilter = "all";
  String historyQuery = "";
  String historySort = "newest";

  final ExecutorService thumbPool = Executors.newFixedThreadPool(2);
  final LruCache<String, Bitmap> thumbCache = new LruCache<>(48);
  final StringBuffer captions = new StringBuffer();
  static final Pattern YTDLP_SPEED_PATTERN = Pattern.compile("at\\s+([0-9.]+\\s*[KMG]?i?B/s)", Pattern.CASE_INSENSITIVE);
  static final Pattern VERSION_CODE_PATTERN = Pattern.compile("code=([0-9]+)");

  // Queue manager
  QueueManager queueManager;
  QueueManager.Listener queueListener;
  volatile boolean queueRunning = false;

  // Player (AndroidX Media3)
  PlayerView playerView;
  ExoPlayer exoPlayer;
  Uri currentPlayerUri = null;
  boolean playerFromDownloadPreview = false;
  final float[] playbackSpeeds = {0.5f, 1.0f, 1.5f, 2.0f};
  int speedIndex = 1;
  boolean playerRepeat = true;
  boolean playerMuted = false;
  long abStartMs = -1;
  long abEndMs = -1;
  final Handler abHandler = new Handler(Looper.getMainLooper());
  final Runnable abLoopRunnable = new Runnable() {
    @Override public void run() {
      if (exoPlayer != null && exoPlayer.isPlaying() && abStartMs >= 0 && abEndMs > abStartMs) {
        if (exoPlayer.getCurrentPosition() >= abEndMs) {
          exoPlayer.seekTo(abStartMs);
        }
        if (exoPlayer.isPlaying()) abHandler.postDelayed(this, 120);
      }
    }
  };

  // Trim slider guard
  boolean updatingTrimInputs = false;

  OnBackPressedCallback downloadBackCallback;
  ActivityResultLauncher<IntentSenderRequest> trashLauncher;
  List<Long> pendingTrashDownloadIds = new ArrayList<>();

  static final String[] LANGUAGE_TAGS = {"en", "pl", "es", "fr", "de"};
  static final String[] LANGUAGE_LABELS = {
      "🇬🇧 English", "🇵🇱 Polski", "🇪🇸 Español", "🇫🇷 Français", "🇩🇪 Deutsch"
  };
  static final String[] SUB_LANG_KEYS = {"auto", "en", "pl", "es", "fr", "de"};
  static final String[] TEMPLATE_KEYS = {"author_title", "short", "title_only", "date_author"};
  static final String[] ICON_ALIASES = {".Icon0", ".Icon1", ".Icon2"};
  static final String FILES_PACKAGE = "com.google.android.apps.nbu.files";
  static final String REPO = "zlociak/Kadro";
  static final long DAY_MS = 24L * 60L * 60L * 1000L;
  static final int MAX_GIF_SECONDS = 20;
  static final int MAX_PLAYLIST_ITEMS = 50;

  @Override protected void onCreate(Bundle b) {
    p = getSharedPreferences("p", 0);
    AppCompatDelegate.setDefaultNightMode(Integer.parseInt(p.getString("mode", "-1")));
    super.onCreate(b);
    installCrashLogger();
    migrateLegacyPrefs();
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

    queueManager = new QueueManager((pid, downloadIds) -> {
      new Thread(() -> {
        DownloadManager dm = getSystemService(DownloadManager.class);
        for (Long id : downloadIds) {
          if (id == null || id < 0) continue;
          try { dm.remove(id); } catch (Throwable ignored) {}
        }
        if (pid != null) destroyYtdlProcessWithRetry(pid);
      }, "Kadro-queue-cancel").start();
    });
    queueListener = () -> runOnUiThread(() -> {
      if (isAlive()) renderQueuePanel();
    });
    queueManager.addListener(queueListener);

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
          refreshHomeStatsPill();
          refreshAutoCleanInfo();
        });

    link = findViewById(R.id.link);
    status = findViewById(R.id.status);
    playerView = findViewById(R.id.player_view);
    playerMuted = p.getBoolean("player_muted", false);

    setupPlatformStrip();
    setupPlayerControls();
    setupHomeControls();
    setupDownloadControls();
    setupSettingsControls();
    setupHistoryControls();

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

  void migrateLegacyPrefs() {
    if (!p.contains("filename_template") && p.getBoolean("short_names", false)) {
      p.edit().putString("filename_template", "short").apply();
    }
    mp3Bitrate = p.getString("mp3_bitrate", "192");
    if (!"320".equals(mp3Bitrate) && !"192".equals(mp3Bitrate) && !"128".equals(mp3Bitrate)) {
      mp3Bitrate = "192";
    }
  }

  void setupPlatformStrip() {
    LinearLayout strip = findViewById(R.id.platform_strip);
    strip.removeAllViews();
    String[] platforms = {
        MediaLinks.PLATFORM_TIKTOK, MediaLinks.PLATFORM_YOUTUBE, MediaLinks.PLATFORM_YT_MUSIC,
        MediaLinks.PLATFORM_INSTAGRAM, MediaLinks.PLATFORM_FACEBOOK, MediaLinks.PLATFORM_X,
        MediaLinks.PLATFORM_REDDIT, MediaLinks.PLATFORM_TWITCH, MediaLinks.PLATFORM_SOUNDCLOUD,
        MediaLinks.PLATFORM_VIMEO, MediaLinks.PLATFORM_PINTEREST, MediaLinks.PLATFORM_DAILYMOTION
    };
    float d = getResources().getDisplayMetrics().density;
    for (String plat : platforms) {
      TextView pill = new TextView(this);
      pill.setText(plat);
      pill.setTextColor(Color.WHITE);
      pill.setTextSize(11f);
      pill.setTypeface(pill.getTypeface(), android.graphics.Typeface.BOLD);
      pill.setPadding((int) (10 * d), (int) (4 * d), (int) (10 * d), (int) (4 * d));
      GradientDrawable bg = new GradientDrawable();
      bg.setColor(MediaLinks.badgeColor(plat));
      bg.setCornerRadius(14 * d);
      pill.setBackground(bg);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
          ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.setMarginEnd((int) (6 * d));
      pill.setLayoutParams(lp);
      strip.addView(pill);
    }
  }

  void setupHomeControls() {
    findViewById(R.id.home_stats_pill).setOnClickListener(v -> {
      BottomNavigationView nav = findViewById(R.id.nav);
      nav.setSelectedItemId(R.id.n_hist);
    });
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
    ((EditText) link).addTextChangedListener(new TextWatcher() {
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
    ((EditText) link).setOnEditorActionListener((v, actionId, event) -> {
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
        String clean = MediaLinks.cleanUrl(detectedClipboardUrl);
        link.setText(clean);
        vis(R.id.clipboard_card, false);
        if (MediaLinks.isPlaylistUrl(clean)) {
          playlist(clean);
        } else {
          autoStartOnReady = false;
          showDownloadScreen(clean);
        }
      }
    });
    findViewById(R.id.clipboard_dismiss).setOnClickListener(v -> {
      dismissedClipUrl = detectedClipboardUrl;
      vis(R.id.clipboard_card, false);
    });
    findViewById(R.id.go).setOnClickListener(v -> submitLink());
    findViewById(R.id.paste_and_go).setOnClickListener(v -> pasteAndGo());
    findViewById(R.id.queue_all).setOnClickListener(v -> startQueueDownload());
    findViewById(R.id.queue_action_btn).setOnClickListener(v -> {
      if (queueManager.hasActive()) queueManager.cancelAll();
      else queueManager.clearFinished();
    });
    findViewById(R.id.queue_retry_failed).setOnClickListener(v -> {
      List<String> failed = queueManager.failedUrls();
      if (!failed.isEmpty()) {
        queueManager.clearFailed();
        enqueueUrls(failed, true);
      }
    });
  }

  void setupDownloadControls() {
    findViewById(R.id.download_back).setOnClickListener(v -> closeDownloadScreen());
    findViewById(R.id.download_copy_clean_link).setOnClickListener(v -> {
      String clean = MediaLinks.cleanUrl(pendingUrl);
      if (clean.isEmpty()) return;
      ClipboardManager cm = getSystemService(ClipboardManager.class);
      if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Kadro", clean));
      toast(R.string.clean_link_saved);
    });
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
    findViewById(R.id.download_cancel).setOnClickListener(v -> cancelActiveDownload());
    findViewById(R.id.download_play).setOnClickListener(v -> playCompletedFile());
    findViewById(R.id.download_open).setOnClickListener(v -> openCompletedFile(false));
    findViewById(R.id.download_files_open).setOnClickListener(v -> openCompletedFile(true));
    findViewById(R.id.download_share).setOnClickListener(v -> shareCompletedFile());
    findViewById(R.id.download_copy_caption).setOnClickListener(v -> copyCaption());
    findViewById(R.id.download_new).setOnClickListener(v -> startNewLink());

    downloadMode = p.getString("download_format", DownloadOptions.MODE_MP4);
    if (!isValidMode(downloadMode)) downloadMode = DownloadOptions.MODE_MP4;
    check(R.id.download_format, downloadMode);
    each(R.id.download_format, v -> {
      downloadMode = (String) v.getTag();
      if (!(p.getBoolean("yt_audio_default", false)
          && MediaLinks.isYouTubeFamily(pendingPlatform)
          && DownloadOptions.MODE_MP3.equals(downloadMode))) {
        p.edit().putString("download_format", downloadMode).apply();
      }
      updateQualitySectionVisibility();
    });

    downloadQuality = p.getString("download_quality", "medium");
    if (!"best".equals(downloadQuality) && !"medium".equals(downloadQuality) && !"low".equals(downloadQuality)) {
      downloadQuality = "medium";
    }
    check(R.id.download_quality, downloadQuality);
    each(R.id.download_quality, v -> {
      downloadQuality = (String) v.getTag();
      p.edit().putString("download_quality", downloadQuality).apply();
    });

    check(R.id.download_mp3_bitrate, mp3Bitrate);
    each(R.id.download_mp3_bitrate, v -> {
      mp3Bitrate = (String) v.getTag();
      p.edit().putString("mp3_bitrate", mp3Bitrate).apply();
      check(R.id.mp3_bitrate_group, mp3Bitrate);
    });

    // Interactive Trim Slider + Presets
    RangeSlider slider = findViewById(R.id.download_trim_slider);
    slider.addOnChangeListener((s, value, fromUser) -> {
      if (!fromUser || updatingTrimInputs) return;
      List<Float> vals = s.getValues();
      if (vals.size() < 2) return;
      int start = Math.round(vals.get(0));
      int end = Math.round(vals.get(1));
      updatingTrimInputs = true;
      TextView tsStart = findViewById(R.id.download_trim_start);
      TextView tsEnd = findViewById(R.id.download_trim_end);
      tsStart.setText(start <= 0 ? "" : TimeUtils.formatTrimToken(start));
      tsEnd.setText((pendingDurationSec > 0 && end >= pendingDurationSec) ? "" : TimeUtils.formatTrimToken(end));
      updatingTrimInputs = false;
      updateTrimSummary(start, end);
    });

    TextWatcher trimWatcher = new TextWatcher() {
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
      public void onTextChanged(CharSequence s, int start, int before, int count) {}
      public void afterTextChanged(Editable s) {
        if (updatingTrimInputs) return;
        syncSliderFromTrimInputs();
      }
    };
    ((EditText) findViewById(R.id.download_trim_start)).addTextChangedListener(trimWatcher);
    ((EditText) findViewById(R.id.download_trim_end)).addTextChangedListener(trimWatcher);

    findViewById(R.id.trim_preset_15).setOnClickListener(v -> applyTrimPreset(0, 15));
    findViewById(R.id.trim_preset_30).setOnClickListener(v -> applyTrimPreset(0, 30));
    findViewById(R.id.trim_preset_last30).setOnClickListener(v -> {
      if (pendingDurationSec > 0) applyTrimPreset(Math.max(0, pendingDurationSec - 30), pendingDurationSec);
    });
    findViewById(R.id.trim_preset_reset).setOnClickListener(v -> applyTrimPreset(0, pendingDurationSec));
    findViewById(R.id.download_trim_preview).setOnClickListener(v -> openLiveTrimPreview());
  }

  boolean isValidMode(String m) {
    return DownloadOptions.MODE_MP4.equals(m)
        || DownloadOptions.MODE_MP3.equals(m)
        || DownloadOptions.MODE_GIF.equals(m)
        || DownloadOptions.MODE_RINGTONE.equals(m);
  }

  void setupPlayerControls() {
    findViewById(R.id.player_close).setOnClickListener(v -> closePlayer());
    findViewById(R.id.player_speed).setOnClickListener(v -> cyclePlayerSpeed());
    findViewById(R.id.player_repeat).setOnClickListener(v -> togglePlayerRepeat());
    findViewById(R.id.player_snapshot).setOnClickListener(v -> capturePlayerSnapshot());
    findViewById(R.id.player_mute).setOnClickListener(v -> togglePlayerMute());
    findViewById(R.id.player_rew).setOnClickListener(v -> skipPlayer(-10_000L));
    findViewById(R.id.player_fwd).setOnClickListener(v -> skipPlayer(10_000L));
    findViewById(R.id.player_set_a).setOnClickListener(v -> setAbPointA());
    findViewById(R.id.player_set_b).setOnClickListener(v -> setAbPointB());
    findViewById(R.id.player_clear_ab).setOnClickListener(v -> clearAbPoints());
    findViewById(R.id.player_use_ab).setOnClickListener(v -> applyAbToTrim());
    updatePlayerControlLabels();
  }

  void setupSettingsControls() {
    String col = p.getString("color", "0");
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

    // App Icon Switcher (restored!)
    String curIcon = String.valueOf(p.getInt("app_icon", 0));
    check(R.id.icon_group, curIcon);
    each(R.id.icon_group, v -> {
      int chosen = Integer.parseInt((String) v.getTag());
      switchAppIcon(chosen);
    });

    bindSwitch(R.id.wifi, "wifi", false);
    bindSwitch(R.id.gallery, "gallery", false);
    bindSwitch(R.id.instant, "instant", false);
    bindSwitch(R.id.auto_paste, "auto_paste", false);
    bindSwitch(R.id.auto_updates, "auto_updates", true);
    bindSwitch(R.id.auto_retry_engine, "auto_retry_engine", true);
    bindSwitch(R.id.yt_audio_default, "yt_audio_default", false);
    bindSwitch(R.id.embed_meta_default, "embed_meta_default", true);
    bindSwitch(R.id.haptics, "haptics", true);
    bindSwitch(R.id.sponsorblock, "sponsorblock", false);

    check(R.id.mp3_bitrate_group, mp3Bitrate);
    each(R.id.mp3_bitrate_group, v -> {
      mp3Bitrate = (String) v.getTag();
      p.edit().putString("mp3_bitrate", mp3Bitrate).apply();
      check(R.id.download_mp3_bitrate, mp3Bitrate);
    });

    refreshTemplateButton();
    findViewById(R.id.filename_template_btn).setOnClickListener(v -> showFilenameTemplateDialog());
    refreshSubLangButton();
    findViewById(R.id.sub_lang_btn).setOnClickListener(v -> showSubLangDialog());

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

    findViewById(R.id.check).setOnClickListener(v -> checkAllUpdates());
    findViewById(R.id.version_history).setOnClickListener(v -> showVersionHistoryDialog());
    findViewById(R.id.diag_copy).setOnClickListener(v -> copyDiagnostics());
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
      PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
      ((TextView) findViewById(R.id.about_version)).setText(getString(R.string.about_version, info.versionName));
      ((TextView) findViewById(R.id.about_engine)).setText(getString(R.string.about_engine, info.versionName));
    } catch (PackageManager.NameNotFoundException e) {
      findViewById(R.id.about_version).setVisibility(View.GONE);
    }
    refreshDiagnostics();
  }

  void bindSwitch(int id, String key, boolean defVal) {
    CompoundButton sw = findViewById(id);
    sw.setChecked(p.getBoolean(key, defVal));
    sw.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean(key, on).apply());
  }

  void setupHistoryControls() {
    findViewById(R.id.history_sort).setOnClickListener(v -> showHistorySortDialog());
    findViewById(R.id.open_downloads_dir).setOnClickListener(v -> openDownloadsFolder());
    findViewById(R.id.history_clear).setOnClickListener(v -> confirmClearHistory());
    ((EditText) findViewById(R.id.history_search)).addTextChangedListener(new TextWatcher() {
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
  }

  void switchAppIcon(int index) {
    if (index < 0 || index >= ICON_ALIASES.length) return;
    int prev = p.getInt("app_icon", 0);
    if (prev == index) return;
    PackageManager pm = getPackageManager();
    for (int i = 0; i < ICON_ALIASES.length; i++) {
      ComponentName cn = new ComponentName(this, getPackageName() + ICON_ALIASES[i]);
      int state = (i == index)
          ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
          : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
      pm.setComponentEnabledSetting(cn, state, PackageManager.DONT_KILL_APP);
    }
    p.edit().putInt("app_icon", index).apply();
    haptic(true);
    toast(R.string.icon_switched);
  }

  String templateLabel(String key) {
    if ("short".equals(key)) return getString(R.string.tpl_short);
    if ("title_only".equals(key)) return getString(R.string.tpl_title_only);
    if ("date_author".equals(key)) return getString(R.string.tpl_date_author);
    return getString(R.string.tpl_author_title);
  }

  void refreshTemplateButton() {
    String cur = p.getString("filename_template", "author_title");
    ((MaterialButton) findViewById(R.id.filename_template_btn))
        .setText(getString(R.string.filename_template_fmt, templateLabel(cur)));
  }

  void showFilenameTemplateDialog() {
    String cur = p.getString("filename_template", "author_title");
    String[] labels = new String[TEMPLATE_KEYS.length];
    int checked = 0;
    for (int i = 0; i < TEMPLATE_KEYS.length; i++) {
      labels[i] = templateLabel(TEMPLATE_KEYS[i]);
      if (TEMPLATE_KEYS[i].equals(cur)) checked = i;
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.filename_template_title)
        .setSingleChoiceItems(labels, checked, (d, which) -> {
          p.edit().putString("filename_template", TEMPLATE_KEYS[which]).apply();
          refreshTemplateButton();
          d.dismiss();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  String subLangLabel(String key) {
    if ("auto".equals(key)) return getString(R.string.sub_lang_auto);
    return key.toUpperCase(Locale.ROOT);
  }

  void refreshSubLangButton() {
    String cur = p.getString("sub_lang", "auto");
    ((MaterialButton) findViewById(R.id.sub_lang_btn))
        .setText(getString(R.string.sub_lang_fmt, subLangLabel(cur)));
  }

  void showSubLangDialog() {
    String cur = p.getString("sub_lang", "auto");
    String[] labels = new String[SUB_LANG_KEYS.length];
    int checked = 0;
    for (int i = 0; i < SUB_LANG_KEYS.length; i++) {
      labels[i] = subLangLabel(SUB_LANG_KEYS[i]);
      if (SUB_LANG_KEYS[i].equals(cur)) checked = i;
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.sub_lang_title)
        .setSingleChoiceItems(labels, checked, (d, which) -> {
          p.edit().putString("sub_lang", SUB_LANG_KEYS[which]).apply();
          refreshSubLangButton();
          d.dismiss();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  String effectiveSubLang() {
    String pref = p.getString("sub_lang", "auto");
    if (!"auto".equals(pref)) return "en".equals(pref) ? "en" : (pref + ",en");
    String loc = p.getString("locale", "");
    return (loc.isEmpty() || "en".equals(loc)) ? "en" : (loc + ",en");
  }

  String buildDiagnosticsText() {
    String ytdlSt = ytdlReady ? getString(R.string.diag_ready)
        : (!ytdlInitDone ? getString(R.string.diag_loading) : getString(R.string.diag_unavailable));
    String ffSt = ffmpegReady ? getString(R.string.diag_ready)
        : (!ytdlInitDone ? getString(R.string.diag_loading) : getString(R.string.diag_unavailable));
    String verName = "?";
    long verCode = 0;
    try {
      PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
      verName = info.versionName;
      verCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
    } catch (Exception ignored) {}
    return getString(R.string.diag_status_fmt, ytdlSt, ffSt, verName, verCode, Build.VERSION.RELEASE);
  }

  void refreshDiagnostics() {
    TextView tv = findViewById(R.id.diag_status);
    if (tv != null) tv.setText(buildDiagnosticsText());
  }

  void copyDiagnostics() {
    String text = "Kadro diagnostics\n" + buildDiagnosticsText()
        + "\nDevice: " + Build.MANUFACTURER + " " + Build.MODEL
        + "\nABI: " + (Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "?");
    ClipboardManager cm = getSystemService(ClipboardManager.class);
    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Kadro diagnostics", text));
    toast(R.string.diag_copied);
  }

  @Override protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putInt("tab", tab);
    b.putInt("step", step);
  }

  @Override protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    setIntent(i);
    pasteWanted = "pl.pobieracz.PASTE".equals(i.getAction());
    ((BottomNavigationView) findViewById(R.id.nav)).setSelectedItemId(R.id.n_home);
    show(R.id.n_home);
    shared(i);
  }

  @Override protected void onPause() {
    super.onPause();
    abHandler.removeCallbacks(abLoopRunnable);
    if (exoPlayer != null) exoPlayer.pause();
  }

  @Override protected void onStop() {
    super.onStop();
    if (playerView != null && findViewById(R.id.player_overlay).getVisibility() == View.VISIBLE) {
      closePlayer();
    } else {
      releasePlayer();
    }
  }

  @Override protected void onDestroy() {
    abHandler.removeCallbacks(abLoopRunnable);
    monitorGeneration++;
    cancelActiveYtdl();
    if (queueManager != null) {
      if (queueListener != null) queueManager.removeListener(queueListener);
      queueManager.cancelAll();
    }
    releasePlayer();
    thumbPool.shutdownNow();
    thumbCache.evictAll();
    super.onDestroy();
  }

  @Override protected void onResume() {
    super.onResume();
    if (exoPlayer != null && exoPlayer.isPlaying() && abStartMs >= 0 && abEndMs > abStartMs) {
      abHandler.removeCallbacks(abLoopRunnable);
      abHandler.postDelayed(abLoopRunnable, 120);
    }
    if (step < 0 && findViewById(R.id.download_screen).getVisibility() != View.VISIBLE
        && findViewById(R.id.player_overlay).getVisibility() != View.VISIBLE) {
      ensureChromeVisible();
      if (tab == R.id.n_cfg) {
        vis(R.id.settings_tabs, true);
        vis(R.id.done, false);
        vis(R.id.welcome, false);
        refreshDiagnostics();
      }
      maybeAutoPaste();
      checkClipboardBanner();
      refreshLinkHistoryButton();
      refreshRecentDownloads();
      refreshHomeStatsPill();
      refreshAutoCleanInfo();
      renderQueuePanel();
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

  @Override public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    if (focus && pasteWanted && step < 0) {
      pasteWanted = false;
      pasteAndGo();
    }
  }

  // ---- Auto-Clean Manager ----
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
    } catch (Exception ignored) {}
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
      info.setText(getString(R.string.autoclean_ready, old.size(), days, Formatter.formatShortFileSize(this, bytes)));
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
    toast(R.string.trash_manual_hint);
  }

  // ---- Media3 Player with A-B Loop & ±10s Skip ----
  void openInAppPlayer(Uri uri, String title) {
    openInAppPlayer(uri, title, false, -1, -1);
  }

  void openInAppPlayer(Uri uri, String title, boolean fromPreview, long startMs, long endMs) {
    if (uri == null) {
      toast(R.string.later);
      return;
    }
    releasePlayer();
    currentPlayerUri = uri;
    playerFromDownloadPreview = fromPreview;
    abStartMs = startMs >= 0 ? startMs : -1;
    abEndMs = (endMs > abStartMs && abStartMs >= 0) ? endMs : -1;

    boolean isAudioFile = title != null && title.toLowerCase(Locale.ROOT).endsWith(".mp3");
    findViewById(R.id.player_snapshot).setVisibility((isAudioFile || fromPreview) ? View.GONE : View.VISIBLE);
    ((TextView) findViewById(R.id.player_title)).setText(title == null ? "Kadro" : title);
    findViewById(R.id.player_overlay).setVisibility(View.VISIBLE);
    findViewById(R.id.nav).setVisibility(View.GONE);
    findViewById(R.id.title).setVisibility(View.GONE);
    if (downloadBackCallback != null) downloadBackCallback.setEnabled(true);
    updateAbButtons();
    try {
      exoPlayer = new ExoPlayer.Builder(this).build();
      exoPlayer.addListener(new Player.Listener() {
        @Override public void onIsPlayingChanged(boolean isPlaying) {
          abHandler.removeCallbacks(abLoopRunnable);
          if (isPlaying && abStartMs >= 0 && abEndMs > abStartMs) {
            abHandler.postDelayed(abLoopRunnable, 120);
          }
        }
      });
      exoPlayer.setRepeatMode(playerRepeat ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
      exoPlayer.setPlaybackSpeed(playbackSpeeds[speedIndex]);
      exoPlayer.setVolume(playerMuted ? 0f : 1f);
      playerView.setPlayer(exoPlayer);
      exoPlayer.setMediaItem(MediaItem.fromUri(uri));
      exoPlayer.prepare();
      if (abStartMs > 0) exoPlayer.seekTo(abStartMs);
      exoPlayer.play();
      updatePlayerControlLabels();
    } catch (Exception e) {
      Log.e("Kadro", "ExoPlayer failed", e);
      closePlayer();
      toast(R.string.open_fail);
    }
  }

  void skipPlayer(long deltaMs) {
    if (exoPlayer == null) return;
    long dur = exoPlayer.getDuration();
    long next = Math.max(0L, exoPlayer.getCurrentPosition() + deltaMs);
    if (dur > 0) next = Math.min(dur, next);
    exoPlayer.seekTo(next);
  }

  void setAbPointA() {
    if (exoPlayer == null) return;
    abStartMs = Math.max(0L, exoPlayer.getCurrentPosition());
    if (abEndMs >= 0 && abEndMs <= abStartMs) abEndMs = -1;
    abHandler.removeCallbacks(abLoopRunnable);
    if (exoPlayer.isPlaying() && abEndMs > abStartMs) abHandler.postDelayed(abLoopRunnable, 120);
    updateAbButtons();
    Toast.makeText(this, getString(R.string.player_ab_set_a,
        TimeUtils.formatSeconds((int) (abStartMs / 1000L))), Toast.LENGTH_SHORT).show();
  }

  void setAbPointB() {
    if (exoPlayer == null) return;
    long pos = Math.max(0L, exoPlayer.getCurrentPosition());
    if (abStartMs < 0) abStartMs = 0;
    if (pos <= abStartMs) {
      toast(R.string.player_ab_order);
      return;
    }
    abEndMs = pos;
    abHandler.removeCallbacks(abLoopRunnable);
    if (exoPlayer.isPlaying()) abHandler.postDelayed(abLoopRunnable, 120);
    updateAbButtons();
    Toast.makeText(this, getString(R.string.player_ab_set_b,
        TimeUtils.formatSeconds((int) (abEndMs / 1000L))), Toast.LENGTH_SHORT).show();
  }

  void clearAbPoints() {
    abStartMs = -1;
    abEndMs = -1;
    abHandler.removeCallbacks(abLoopRunnable);
    updateAbButtons();
  }

  void updateAbButtons() {
    boolean hasAb = abStartMs >= 0 || abEndMs >= 0;
    findViewById(R.id.player_clear_ab).setVisibility(hasAb ? View.VISIBLE : View.GONE);
    findViewById(R.id.player_use_ab).setVisibility(
        (playerFromDownloadPreview && abStartMs >= 0 && abEndMs > abStartMs) ? View.VISIBLE : View.GONE);
  }

  void applyAbToTrim() {
    if (abStartMs >= 0 && abEndMs > abStartMs) {
      int s = (int) (abStartMs / 1000L);
      int e = (int) Math.ceil(abEndMs / 1000.0);
      applyTrimPreset(s, e);
    }
    closePlayer();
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
    findViewById(R.id.player_repeat).setAlpha(playerRepeat ? 1.0f : 0.45f);
    ((MaterialButton) findViewById(R.id.player_mute)).setText(playerMuted ? "🔇" : "🔊");
  }

  void releasePlayer() {
    abHandler.removeCallbacks(abLoopRunnable);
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
    playerFromDownloadPreview = false;
    abStartMs = -1;
    abEndMs = -1;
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

  // ---- Engine Init & Local FFmpeg Execution ----
  void initYtdlEngine() {
    new Thread(() -> {
      try {
        YoutubeDL.getInstance().init(getApplicationContext());
        ytdlReady = true;
      } catch (Throwable e) {
        Log.e("Kadro", "yt-dlp init failed", e);
        ytdlReady = false;
      }
      try {
        FFmpeg.getInstance().init(getApplicationContext());
        ffmpegReady = true;
      } catch (Throwable e) {
        Log.e("Kadro", "FFmpeg init failed", e);
        ffmpegReady = false;
      }
      ytdlInitDone = true;
      runOnUiThread(() -> {
        if (isAlive()) refreshDiagnostics();
      });
    }).start();
  }

  File findFfmpegLibDir() {
    File base = new File(getNoBackupFilesDir(), "youtubedl-android/packages/ffmpeg/usr/lib");
    if (base.isDirectory()) return base;
    File alt = new File(getFilesDir(), "youtubedl-android/packages/ffmpeg/usr/lib");
    if (alt.isDirectory()) return alt;
    return null;
  }

  boolean waitForFfmpegReady() {
    long deadline = SystemClock.elapsedRealtime() + 15000L;
    while (!ytdlInitDone && SystemClock.elapsedRealtime() < deadline) {
      try { Thread.sleep(200); } catch (InterruptedException ignored) {
        Thread.currentThread().interrupt();
        return false;
      }
    }
    return ytdlInitDone && ffmpegReady;
  }

  String runLocalFfmpeg(List<String> args) throws Exception {
    return runLocalFfmpeg(args, null);
  }

  String runLocalFfmpeg(List<String> args, QueueManager.Item queueItem) throws Exception {
    if (!waitForFfmpegReady()) {
      throw new IOException("FFmpeg unavailable");
    }
    File bin = new File(getApplicationInfo().nativeLibraryDir, "libffmpeg.so");
    if (!bin.exists()) throw new IOException("libffmpeg.so missing");
    List<String> cmd = new ArrayList<>();
    cmd.add(bin.getAbsolutePath());
    cmd.add("-y");
    cmd.addAll(args);
    ProcessBuilder pb = new ProcessBuilder(cmd);
    pb.redirectErrorStream(true);
    File libDir = findFfmpegLibDir();
    if (libDir != null) {
      String prev = pb.environment().get("LD_LIBRARY_PATH");
      pb.environment().put("LD_LIBRARY_PATH",
          libDir.getAbsolutePath() + (prev != null && !prev.isEmpty() ? (":" + prev) : ""));
    }
    java.lang.Process proc = pb.start();
    boolean attached = false;
    try {
      if (queueItem != null) {
        if (!queueManager.attachLocalProcess(queueItem, proc)) {
          proc.destroyForcibly();
          throw new IOException("Queue item cancelled");
        }
        attached = true;
      }
      StringBuilder out = new StringBuilder();
      try (BufferedReader br = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
        String line;
        while ((line = br.readLine()) != null) {
          if (out.length() < 4000) out.append(line).append('\n');
        }
      }
      int exit = proc.waitFor();
      if (exit != 0) {
        throw new IOException("FFmpeg exit " + exit + ": " + out.toString().trim());
      }
      return out.toString();
    } finally {
      if (attached) queueManager.detachLocalProcess(queueItem, proc);
    }
  }

  void destroyYtdlProcessWithRetry(String processId) {
    new Thread(() -> {
      for (int attempt = 0; attempt < 10; attempt++) {
        try { YoutubeDL.getInstance().destroyProcessById(processId); } catch (Throwable ignored) {}
        if (attempt < 9) {
          try { Thread.sleep(200L); } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
          }
        }
      }
    }, "Kadro-ytdlp-cancel").start();
  }

  boolean attachQueueDownload(QueueManager.Item item, long downloadId) {
    if (downloadId < 0) return false;
    if (queueManager.attachDownloadId(item, downloadId)) return true;
    try { getSystemService(DownloadManager.class).remove(downloadId); } catch (Throwable ignored) {}
    return false;
  }

  boolean waitForQueueDownloads(QueueManager.Item item) throws InterruptedException {
    List<Long> ids = new ArrayList<>(item.downloadIds);
    if (ids.isEmpty()) return false;
    DownloadManager dm = getSystemService(DownloadManager.class);
    long lastSampleAt = SystemClock.elapsedRealtime();
    long lastDownloaded = 0L;
    long lastNotifyAt = 0L;
    while (!item.cancelled) {
      long downloaded = 0L;
      long total = 0L;
      boolean unknownTotal = false;
      int completed = 0;
      int failed = 0;
      for (Long id : ids) {
        if (id == null || id < 0) {
          failed++;
          continue;
        }
        try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
          if (c == null || !c.moveToFirst()) {
            failed++;
            continue;
          }
          int status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
          long bytes = Math.max(0L, c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)));
          long expected = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
          downloaded += bytes;
          if (expected > 0) total += expected;
          else unknownTotal = true;
          if (status == DownloadManager.STATUS_SUCCESSFUL) completed++;
          else if (status == DownloadManager.STATUS_FAILED) failed++;
        } catch (Exception queryError) {
          failed++;
        }
      }

      int finished = completed + failed;
      if (finished >= ids.size()) {
        item.progress = failed == 0 ? 100 : (!unknownTotal && total > 0
            ? (int) Math.min(99L, downloaded * 100L / total) : (completed * 100) / ids.size());
        item.speed = "";
        item.eta = -1L;
        if (failed > 0) item.error = "Download failed";
        queueManager.notifyChanged();
        return failed == 0 && completed == ids.size();
      }

      item.progress = !unknownTotal && total > 0
          ? (int) Math.max(0L, Math.min(99L, downloaded * 100L / total))
          : (completed * 100) / ids.size();
      long now = SystemClock.elapsedRealtime();
      long elapsed = now - lastSampleAt;
      long delta = downloaded - lastDownloaded;
      if (elapsed >= 700L) {
        if (delta > 0) {
          long bytesPerSecond = delta * 1000L / elapsed;
          item.speed = Formatter.formatShortFileSize(this, bytesPerSecond) + "/s";
          item.eta = !unknownTotal && total > downloaded && bytesPerSecond > 0
              ? (total - downloaded) / bytesPerSecond : -1L;
        } else {
          item.speed = "";
          item.eta = -1L;
        }
        lastSampleAt = now;
        lastDownloaded = downloaded;
      }
      if (now - lastNotifyAt >= 700L) {
        queueManager.notifyChanged();
        lastNotifyAt = now;
      }
      Thread.sleep(350L);
    }
    return false;
  }

  void cancelActiveYtdl() {
    String proc = activeYtdlProcessId;
    activeYtdlProcessId = null;
    if (proc != null) destroyYtdlProcessWithRetry(proc);
  }

  void cancelActiveDownload() {
    monitorGeneration++;
    cancelActiveYtdl();
    if (activeDownloadId >= 0) {
      try { getSystemService(DownloadManager.class).remove(activeDownloadId); } catch (Exception ignored) {}
      activeDownloadId = -1;
    }
    Button startBtn = findViewById(R.id.download_start);
    startBtn.setText(R.string.download_now);
    startBtn.setVisibility(View.VISIBLE);
    startBtn.setEnabled(pendingMedia != null || pendingYtdlMeta != null);
    findViewById(R.id.download_progress_card).setVisibility(View.GONE);
    toast(R.string.download_cancelled);
  }

  boolean isAlive() {
    return !isFinishing() && !isDestroyed();
  }

  void haptic(boolean success) {
    if (!p.getBoolean("haptics", true)) return;
    View root = findViewById(R.id.root);
    if (root == null) return;
    int flag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        ? (success ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.REJECT)
        : HapticFeedbackConstants.LONG_PRESS;
    root.performHapticFeedback(flag);
  }

  void hideKeyboard() {
    try {
      View focus = getCurrentFocus();
      if (focus == null) focus = findViewById(R.id.root);
      if (focus != null) {
        focus.clearFocus();
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
      }
    } catch (Exception ignored) {}
  }

  // ---- Clipboard, Link & Clean URL ----
  String readClipboardMediaUrl() {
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

  void pasteAndGo() {
    String found = readClipboardMediaUrl();
    if (found.isEmpty()) {
      toast(R.string.clipboard_no_link);
      return;
    }
    String clean = MediaLinks.cleanUrl(found);
    link.setText(clean);
    hideKeyboard();
    submitLink();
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
    String found = readClipboardMediaUrl();
    if (found.isEmpty() || found.equals(dismissedClipUrl)) {
      detectedClipboardUrl = "";
      vis(R.id.clipboard_card, false);
      return;
    }
    detectedClipboardUrl = found;
    updatePlatformBadge(findViewById(R.id.clipboard_platform), MediaLinks.platform(found));
    String clean = MediaLinks.cleanUrl(found);
    String shortPreview = clean.length() > 54 ? clean.substring(0, 54) + "…" : clean;
    ((TextView) findViewById(R.id.clipboard_preview)).setText(shortPreview);
    vis(R.id.clipboard_card, true);
  }

  void maybeAutoPaste() {
    if (!p.getBoolean("auto_paste", false) || tab != R.id.n_home) return;
    String current = link.getText() == null ? "" : link.getText().toString().trim();
    if (!current.isEmpty()) return;
    String found = readClipboardMediaUrl();
    if (found.isEmpty() || found.equals(lastAutoPasted)) return;
    lastAutoPasted = found;
    link.setText(MediaLinks.cleanUrl(found));
    status.setText(R.string.pasted);
  }

  void paste() {
    String found = readClipboardMediaUrl();
    if (found.isEmpty()) {
      status.setText(R.string.clipboard_no_link);
      return;
    }
    link.setText(MediaLinks.cleanUrl(found));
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
    String clean = MediaLinks.cleanUrl(urls.get(0));
    link.setText(clean);
    if (urls.size() == 1 && MediaLinks.isPlaylistUrl(clean)) {
      playlist(clean);
      return;
    }
    autoStartOnReady = p.getBoolean("instant", false);
    if (autoStartOnReady) {
      showDownloadScreen(clean);
    } else {
      View go = findViewById(R.id.go);
      if (go.isEnabled()) go.post(go::performClick);
    }
  }

  void submitLink() {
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
      List<String> cleaned = new ArrayList<>();
      for (String u : urls) cleaned.add(MediaLinks.cleanUrl(u));
      detectedQueueUrls = cleaned;
      startQueueDownload();
      return;
    }
    String clean = MediaLinks.cleanUrl(urls.get(0));
    link.setText(clean);
    status.setText("");
    if (MediaLinks.isPlaylistUrl(clean)) {
      playlist(clean);
      return;
    }
    autoStartOnReady = false;
    showDownloadScreen(clean);
  }

  // ---- YouTube Multi-Select Playlist Picker ----
  void playlist(String url) {
    toast(R.string.wait);
    new Thread(() -> {
      try {
        if (!waitForYtdlReady()) throw new IOException("engine");
        YoutubeDLRequest req = new YoutubeDLRequest(url);
        req.addOption("--flat-playlist");
        req.addOption("--dump-single-json");
        req.addOption("--playlist-end", String.valueOf(MAX_PLAYLIST_ITEMS));
        String out = YoutubeDL.getInstance().execute(req, null, null).getOut();
        JSONObject root = new JSONObject(out);
        JSONArray entries = root.optJSONArray("entries");
        if (entries == null || entries.length() == 0) throw new IOException("empty playlist");

        List<String> urls = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
          JSONObject e = entries.optJSONObject(i);
          if (e == null) continue;
          String id = e.optString("id", "");
          String entryUrl = e.optString("url", "");
          if (id.isEmpty() && entryUrl.isEmpty()) continue;
          String fullUrl = entryUrl.startsWith("http")
              ? entryUrl : ("https://www.youtube.com/watch?v=" + id);
          String title = e.optString("title", id.isEmpty() ? ("Video " + (i + 1)) : id);
          int dur = (int) Math.round(e.optDouble("duration", 0));
          String durStr = dur > 0 ? (" [" + TimeUtils.formatSeconds(dur) + "]") : "";
          urls.add(fullUrl);
          titles.add(title);
          labels.add((i + 1) + ". " + title + durStr);
        }
        if (urls.isEmpty()) throw new IOException("empty playlist");
        boolean capped = entries.length() >= MAX_PLAYLIST_ITEMS;
        runOnUiThread(() -> {
          if (!isAlive()) return;
          boolean[] checked = new boolean[urls.size()];
          Arrays.fill(checked, true);
          final androidx.appcompat.app.AlertDialog[] holder = new androidx.appcompat.app.AlertDialog[1];
          Runnable refreshBtn = () -> {
            if (holder[0] == null) return;
            int cnt = 0;
            for (boolean c : checked) if (c) cnt++;
            android.widget.Button pos = holder[0].getButton(android.content.DialogInterface.BUTTON_POSITIVE);
            if (pos != null) {
              pos.setText(getString(R.string.playlist_queue_n, cnt));
              pos.setEnabled(cnt > 0);
            }
          };
          MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
              .setTitle(getString(R.string.playlist_picker_title, urls.size())
                  + (capped ? (" • " + getString(R.string.playlist_capped, MAX_PLAYLIST_ITEMS)) : ""))
              .setMultiChoiceItems(labels.toArray(new String[0]), checked, (d, which, isChecked) -> {
                checked[which] = isChecked;
                refreshBtn.run();
              })
              .setPositiveButton(getString(R.string.playlist_queue_n, urls.size()), (d, w) -> {
                List<String> chosenUrls = new ArrayList<>();
                List<String> chosenTitles = new ArrayList<>();
                for (int i = 0; i < urls.size(); i++) {
                  if (checked[i]) {
                    chosenUrls.add(urls.get(i));
                    chosenTitles.add(titles.get(i));
                  }
                }
                if (chosenUrls.isEmpty()) {
                  toast(R.string.playlist_empty);
                  return;
                }
                enqueueUrlsWithTitles(chosenUrls, chosenTitles, false);
              })
              .setNeutralButton(R.string.playlist_select_all, null)
              .setNegativeButton(android.R.string.cancel, null);
          androidx.appcompat.app.AlertDialog dialog = builder.show();
          holder[0] = dialog;
          refreshBtn.run();
          dialog.getButton(android.content.DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v -> {
            boolean allOn = true;
            for (boolean c : checked) if (!c) { allOn = false; break; }
            boolean next = !allOn;
            ListView lv = dialog.getListView();
            for (int i = 0; i < checked.length; i++) {
              checked[i] = next;
              lv.setItemChecked(i, next);
            }
            refreshBtn.run();
          });
        });
      } catch (Throwable e) {
        Log.e("Kadro", "playlist", e);
        runOnUiThread(() -> {
          if (isAlive()) toast(R.string.fail);
        });
      }
    }).start();
  }

  // ---- Queue & Mini-Panel ----
  DownloadOptions captureCurrentOptions(boolean forQueue) {
    int trimStart = -1;
    int trimEnd = -1;
    boolean subs = false;
    boolean embedMeta = p.getBoolean("embed_meta_default", true);
    // The selected output mode is a persisted user preference and applies to queued items too.
    String mode = downloadMode;
    if (!forQueue) {
      TextView tsStart = findViewById(R.id.download_trim_start);
      TextView tsEnd = findViewById(R.id.download_trim_end);
      String sRaw = tsStart == null || tsStart.getText() == null ? "" : tsStart.getText().toString().trim();
      String eRaw = tsEnd == null || tsEnd.getText() == null ? "" : tsEnd.getText().toString().trim();
      if (!sRaw.isEmpty()) trimStart = TimeUtils.parseSeconds(sRaw);
      if (!eRaw.isEmpty()) trimEnd = TimeUtils.parseSeconds(eRaw);
      CompoundButton subSw = findViewById(R.id.download_subtitles);
      subs = subSw != null && subSw.isChecked();
      CompoundButton metaSw = findViewById(R.id.download_embed_meta);
      if (metaSw != null) embedMeta = metaSw.isChecked();
    }
    return new DownloadOptions(
        mode,
        downloadQuality,
        mp3Bitrate,
        trimStart,
        trimEnd,
        subs,
        effectiveSubLang(),
        p.getBoolean("sponsorblock", false),
        embedMeta,
        p.getString("filename_template", "author_title"),
        p.getBoolean("gallery", false));
  }

  void startQueueDownload() {
    enqueueUrls(new ArrayList<>(detectedQueueUrls), false);
  }

  void enqueueUrls(List<String> urls, boolean confirmedMobile) {
    enqueueUrlsWithTitles(urls, null, confirmedMobile);
  }

  void enqueueUrlsWithTitles(List<String> urls, List<String> titles, boolean confirmedMobile) {
    if (urls == null || urls.isEmpty()) return;
    if (!confirmedMobile && urls.size() >= 2 && !isOnWifi()) {
      new MaterialAlertDialogBuilder(this)
          .setTitle(R.string.queue_mobile_title)
          .setMessage(getString(R.string.queue_mobile_msg, urls.size()))
          .setPositiveButton(R.string.queue_continue, (d, w) -> enqueueUrlsWithTitles(urls, titles, true))
          .setNegativeButton(android.R.string.cancel, null)
          .show();
      return;
    }
    DownloadOptions opts = captureCurrentOptions(true);
    synchronized (this) {
      for (int i = 0; i < urls.size(); i++) {
        String u = MediaLinks.cleanUrl(urls.get(i));
        if (u.isEmpty()) continue;
        recordRecentLink(u);
        String t = (titles != null && i < titles.size()) ? titles.get(i) : u;
        queueManager.add(u, t);
      }
      vis(R.id.queue_all, false);
      toast(R.string.queue_started);
      startQueueWorkerIfNeeded(opts);
    }
  }

  synchronized void startQueueWorkerIfNeeded(DownloadOptions opts) {
    if (queueRunning || !queueManager.hasQueuedItems()) return;
    queueRunning = true;
    Work.begin(this, getString(R.string.bg));
    new Thread(() -> {
      int okCount = 0;
      boolean queueDrained = false;
      try {
        while (true) {
          QueueManager.Item next;
          synchronized (MainActivity.this) {
            next = queueManager.claimNextQueued();
            if (next == null) {
              // This transition is atomic with enqueueUrlsWithTitles().
              // A newly added item will either be seen here or start a new worker.
              queueRunning = false;
              queueDrained = true;
              break;
            }
          }
          queueManager.notifyChanged();
          boolean success = processQueueItem(next, opts);
          if (next.cancelled) {
            next.state = QueueManager.State.CANCELLED;
          } else if (success) {
            next.state = QueueManager.State.DONE;
            next.progress = 100;
            next.speed = "";
            next.eta = -1;
            okCount++;
          } else {
            next.state = QueueManager.State.FAILED;
            next.speed = "";
            next.eta = -1;
          }
          queueManager.notifyChanged();
        }
      } finally {
        if (!queueDrained) {
          boolean restart;
          synchronized (MainActivity.this) {
            queueRunning = false;
            restart = queueManager.hasQueuedItems();
          }
          if (restart) startQueueWorkerIfNeeded(opts);
        }
        Work.end(this, okCount > 0);
        final int finalOk = okCount;
        runOnUiThread(() -> {
          if (!isAlive()) return;
          if (finalOk > 0) haptic(true);
          refreshRecentDownloads();
          refreshHomeStatsPill();
          renderQueuePanel();
        });
      }
    }, "Kadro-queue-worker").start();
  }

  boolean processQueueItem(QueueManager.Item item, DownloadOptions opts) {
    String u = item.url;
    File queueWorkDir = null;
    File queueGifOutput = null;
    String queueBaseName = null;
    boolean keepQueueOutput = false;
    try {
      if (item.cancelled) return false;
      if (MediaLinks.isTikTok(u)) {
        try {
          JSONObject tt = fetchItem(u);
          String author = tt.getJSONObject("author").optString("uniqueId", "tiktok");
          String desc = tt.optString("desc", "");
          item.title = !desc.isEmpty() ? desc : ("@" + author);
          queueManager.notifyChanged();
          String baseName = TimeUtils.makeFileName(opts.fileTemplate, author, desc, tt.optString("id", "video"));
          if (item.cancelled) return false;
          if (DownloadOptions.MODE_GIF.equals(opts.mode)) {
            throw new IOException("GIF queue uses the yt-dlp/FFmpeg conversion path");
          }
          if (opts.isAudioOutput()) {
            long id = save(tt.getJSONObject("music").getString("playUrl"), baseName + ".mp3", u, opts);
            return attachQueueDownload(item, id) && waitForQueueDownloads(item);
          } else if (tt.has("imagePost")) {
            JSONArray a = tt.getJSONObject("imagePost").getJSONArray("images");
            boolean queuedAny = false;
            for (int i = 0; i < a.length(); i++) {
              if (item.cancelled) return false;
              String imgUrl = a.getJSONObject(i).getJSONObject("imageURL").getJSONArray("urlList").getString(0);
              long id = save(imgUrl, baseName + "_" + (i + 1) + ".jpg", u, opts);
              if (id >= 0) {
                if (!attachQueueDownload(item, id)) return false;
                queuedAny = true;
              }
            }
            return queuedAny && waitForQueueDownloads(item);
          } else {
            JSONObject video = tt.getJSONObject("video");
            String vUrl = "best".equals(opts.quality) ? video.optString("best", video.optString("playAddr"))
                : "low".equals(opts.quality) ? video.optString("low", video.optString("playAddr"))
                : video.optString("playAddr", video.optString("best"));
            long id = save(vUrl, baseName + ".mp4", u, opts);
            return attachQueueDownload(item, id) && waitForQueueDownloads(item);
          }
        } catch (Exception ttErr) {
          Log.w("Kadro", "TikTok parser fallback to yt-dlp for queue item", ttErr);
        }
      }
      if (item.cancelled) return false;
      if (!waitForYtdlReady()) {
        item.error = "yt-dlp unavailable";
        return false;
      }
      if (item.cancelled) return false;
      List<String> candidates = MediaLinks.PLATFORM_FACEBOOK.equals(item.platform)
          ? FacebookResolver.candidateUrls(u) : Collections.singletonList(u);
      VideoInfo vi = null;
      String targetUrl = u;
      Exception lastInfoError = null;
      for (String candidate : candidates) {
        if (item.cancelled) return false;
        try {
          YoutubeDLRequest infoReq = new YoutubeDLRequest(candidate);
          infoReq.addOption("--no-playlist");
          applyYtdlPlatformOptions(infoReq, candidate);
          vi = YoutubeDL.getInstance().getInfo(infoReq);
          targetUrl = candidate;
          break;
        } catch (Exception infoError) {
          lastInfoError = infoError;
          Log.w("Kadro", "Queue metadata candidate failed: " + candidate, infoError);
        }
      }
      if (vi == null) {
        if (lastInfoError != null) throw lastInfoError;
        throw new IOException("No media metadata returned");
      }
      if (item.cancelled) return false;
      String title = vi.getTitle() != null ? vi.getTitle() : "";
      if (!title.isEmpty()) item.title = title;
      boolean isGif = DownloadOptions.MODE_GIF.equals(opts.mode);
      boolean isRingtone = DownloadOptions.MODE_RINGTONE.equals(opts.mode);
      String ext = opts.outputExt();
      String downloadExt = isGif ? "mp4" : ext;
      String baseName = TimeUtils.makeFileName(
          opts.fileTemplate,
          vi.getUploader() != null ? vi.getUploader() : item.platform.toLowerCase(Locale.ROOT),
          title,
          vi.getId() != null ? vi.getId() : "media");
      File outDir = isGif
          ? new File(getCacheDir(), "queue_gif_work")
          : getOutputDir("." + downloadExt, opts.galleryFolders, isRingtone);
      if (!outDir.isDirectory() && !outDir.mkdirs()) throw new IOException("Cannot create output directory");
      baseName = uniqueLocalFileBaseName(outDir, baseName, downloadExt);
      queueWorkDir = outDir;
      queueBaseName = baseName;
      File gifDir = null;
      if (isGif) {
        gifDir = getOutputDir(".gif", true, false);
        baseName = uniqueLocalFileBaseName(gifDir, baseName, "gif");
      }
      DownloadOptions execOpts = opts;
      if (isGif) {
        int start = Math.max(0, opts.trimStartSec);
        int end = opts.trimEndSec;
        if (end < 0 || end - start > MAX_GIF_SECONDS) end = start + MAX_GIF_SECONDS;
        execOpts = new DownloadOptions(opts.mode, "low", opts.mp3Bitrate, start, end,
            false, opts.subLang, opts.sponsorBlock, false, opts.fileTemplate, opts.galleryFolders);
      }
      String pid = "q_" + item.id + "_" + System.nanoTime();
      if (!queueManager.attachProcessId(item, pid)) return false;
      YoutubeDLRequest dlReq = buildYtdlDownloadRequest(targetUrl, execOpts, outDir, baseName);
      if (item.cancelled) {
        item.processId = null;
        return false;
      }
      YoutubeDL.getInstance().execute(dlReq, pid, (progress, etaInSeconds, line) -> {
        if (item.cancelled) return kotlin.Unit.INSTANCE;
        item.progress = (int) Math.max(0, Math.min(100, progress));
        item.eta = etaInSeconds;
        if (line != null) {
          Matcher sm = YTDLP_SPEED_PATTERN.matcher(line);
          if (sm.find()) item.speed = sm.group(1);
        }
        queueManager.notifyChanged();
        return kotlin.Unit.INSTANCE;
      });
      item.processId = null;
      if (item.cancelled) return false;
      File saved = findDownloadedFile(outDir, baseName, downloadExt);
      if (saved == null) throw new IOException("Output file not found");
      if (isGif) {
        item.progress = -1;
        item.speed = "";
        item.eta = -1L;
        queueManager.notifyChanged();
        File gifOut = new File(gifDir, baseName + ".gif");
        queueGifOutput = gifOut;
        List<String> ffArgs = Arrays.asList(
            "-i", saved.getAbsolutePath(),
            "-t", String.valueOf(MAX_GIF_SECONDS),
            "-filter_complex", "[0:v]fps=12,scale=480:-1:flags=lanczos,split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse[v]",
            "-map", "[v]", "-an",
            gifOut.getAbsolutePath());
        try {
          runLocalFfmpeg(ffArgs, item);
        } catch (Throwable ffError) {
          if (item.cancelled) {
            gifOut.delete();
            saved.delete();
            return false;
          }
          throw ffError;
        }
        if (item.cancelled) {
          gifOut.delete();
          saved.delete();
          return false;
        }
        saved.delete();
        saved = gifOut;
      }
      if (item.cancelled) {
        saved.delete();
        return false;
      }
      registerYtdlFile(saved, ext, u, true);
      keepQueueOutput = true;
      return true;
    } catch (Throwable e) {
      item.processId = null;
      if (!item.cancelled) {
        String msg = e.getMessage();
        if (msg == null || msg.trim().isEmpty()) msg = e.getClass().getSimpleName();
        if (msg.length() > 90) msg = msg.substring(0, 90);
        item.error = msg;
        Log.e("Kadro", "Queue item failed: " + u, e);
      }
      return false;
    } finally {
      // Never leave partial downloads or half-written GIFs behind after a failure/cancel.
      if (!keepQueueOutput) {
        if (queueGifOutput != null) queueGifOutput.delete();
        if (queueWorkDir != null && queueBaseName != null) {
          File[] leftovers = queueWorkDir.listFiles();
          if (leftovers != null) {
            String prefix = queueBaseName + ".";
            for (File leftover : leftovers) {
              if (leftover.getName().startsWith(prefix)) leftover.delete();
            }
          }
        }
      }
    }
  }

  void renderQueuePanel() {
    if (!isAlive()) return;
    View panel = findViewById(R.id.queue_panel);
    if (panel == null) return;
    List<QueueManager.Item> list = queueManager.snapshot();
    if (list.isEmpty()) {
      panel.setVisibility(View.GONE);
      return;
    }
    panel.setVisibility(View.VISIBLE);
    int done = queueManager.countFinished();
    int failed = queueManager.countFailed();
    boolean active = queueManager.hasActive();
    ((TextView) findViewById(R.id.queue_panel_title))
        .setText(getString(R.string.queue_panel_title_fmt, done, list.size()));
    ((MaterialButton) findViewById(R.id.queue_action_btn))
        .setText(active ? R.string.queue_cancel_all : R.string.queue_clear_done);
    findViewById(R.id.queue_retry_failed).setVisibility((!active && failed > 0) ? View.VISIBLE : View.GONE);

    LinearLayout container = findViewById(R.id.queue_list);
    container.removeAllViews();
    for (QueueManager.Item it : list) {
      View row = getLayoutInflater().inflate(R.layout.queue_row, container, false);
      updatePlatformBadge(row.findViewById(R.id.q_platform), it.platform);
      ((TextView) row.findViewById(R.id.q_title)).setText(it.title);
      LinearProgressIndicator bar = row.findViewById(R.id.q_progress);
      TextView stTv = row.findViewById(R.id.q_status);
      View cancelBtn = row.findViewById(R.id.q_cancel);

      if (it.state == QueueManager.State.QUEUED) {
        bar.setVisibility(View.GONE);
        stTv.setText(R.string.queue_status_queued);
        cancelBtn.setVisibility(View.VISIBLE);
        cancelBtn.setOnClickListener(v -> queueManager.cancelItem(it.id));
      } else if (it.state == QueueManager.State.RUNNING) {
        bar.setVisibility(View.VISIBLE);
        if (it.progress >= 0) {
          bar.setIndeterminate(false);
          bar.setProgressCompat(it.progress, false);
        } else {
          bar.setIndeterminate(true);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(it.progress >= 0 ? (it.progress + "%") : getString(R.string.downloading));
        if (!it.speed.isEmpty()) sb.append(" • ").append(it.speed);
        if (it.eta > 0 && it.eta < 3600) sb.append(" • ").append(formatEta(it.eta));
        stTv.setText(sb.toString());
        cancelBtn.setVisibility(View.VISIBLE);
        cancelBtn.setOnClickListener(v -> queueManager.cancelItem(it.id));
      } else if (it.state == QueueManager.State.DONE) {
        bar.setVisibility(View.VISIBLE);
        bar.setIndeterminate(false);
        bar.setProgressCompat(100, false);
        stTv.setText("✓ " + getString(R.string.queue_status_done));
        cancelBtn.setVisibility(View.GONE);
      } else if (it.state == QueueManager.State.CANCELLED) {
        bar.setVisibility(View.GONE);
        stTv.setText(R.string.queue_status_cancelled);
        cancelBtn.setVisibility(View.GONE);
      } else {
        bar.setVisibility(View.GONE);
        stTv.setText("✗ " + getString(R.string.queue_status_failed, it.error));
        cancelBtn.setVisibility(View.GONE);
      }
      container.addView(row);
    }
  }

  // ---- Download Screen & Live Trim ----
  void updatePlatformBadge(TextView badge, String platform) {
    if (badge == null) return;
    if (platform == null || platform.isEmpty()) {
      badge.setVisibility(View.GONE);
      return;
    }
    badge.setText(platform);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(MediaLinks.badgeColor(platform));
    bg.setCornerRadius(12f * getResources().getDisplayMetrics().density);
    badge.setBackground(bg);
    badge.setVisibility(View.VISIBLE);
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

  void updateYtdlQualityChipLabelsWithSizes(long bestBytes, long medBytes, long lowBytes) {
    setChipLabel(R.id.quality_best, R.string.youtube_quality_best, "", bestBytes);
    setChipLabel(R.id.quality_medium, R.string.youtube_quality_medium, "", medBytes);
    setChipLabel(R.id.quality_low, R.string.youtube_quality_low, "", lowBytes);
  }

  void setChipLabel(int chipId, int baseRes, String resLabel, long sizeBytes) {
    StringBuilder sb = new StringBuilder(resLabel.isEmpty() ? getString(baseRes) : resLabel);
    if (sizeBytes > 0) sb.append(" • ").append(Formatter.formatShortFileSize(this, sizeBytes));
    ((Chip) findViewById(chipId)).setText(sb.toString());
  }

  void updateQualitySectionVisibility() {
    boolean isImage = pendingMedia != null && pendingMedia.has("imagePost");
    boolean showQuality = DownloadOptions.MODE_MP4.equals(downloadMode) && !isImage;
    boolean showBitrate = (DownloadOptions.MODE_MP3.equals(downloadMode)
        || DownloadOptions.MODE_RINGTONE.equals(downloadMode)) && !isImage;
    vis(R.id.download_quality_title, showQuality);
    vis(R.id.download_quality, showQuality);
    vis(R.id.download_bitrate_section, showBitrate);

    TextView modeHint = findViewById(R.id.download_mode_hint);
    if (DownloadOptions.MODE_GIF.equals(downloadMode)) {
      modeHint.setText(R.string.gif_hint);
      modeHint.setVisibility(View.VISIBLE);
    } else if (DownloadOptions.MODE_RINGTONE.equals(downloadMode)) {
      modeHint.setText(R.string.ringtone_hint);
      modeHint.setVisibility(View.VISIBLE);
    } else {
      modeHint.setVisibility(View.GONE);
    }

    boolean isYt = MediaLinks.isYouTubeFamily(pendingPlatform);
    vis(R.id.download_options_card, !isImage);
    vis(R.id.download_subtitles, isYt && DownloadOptions.MODE_MP4.equals(downloadMode));
    vis(R.id.download_embed_meta, DownloadOptions.MODE_MP3.equals(downloadMode)
        || DownloadOptions.MODE_MP4.equals(downloadMode)
        || DownloadOptions.MODE_RINGTONE.equals(downloadMode));
    vis(R.id.download_trim_preview, !isImage && !pendingPreviewUrl.isEmpty());
  }

  void configureTrimSlider(int durationSec) {
    pendingDurationSec = Math.max(0, durationSec);
    RangeSlider slider = findViewById(R.id.download_trim_slider);
    View presets = findViewById(R.id.trim_presets_scroll);
    if (pendingDurationSec >= 2) {
      updatingTrimInputs = true;
      slider.setValueFrom(0f);
      slider.setValueTo((float) pendingDurationSec);
      slider.setStepSize(1f);
      slider.setValues(0f, (float) pendingDurationSec);
      slider.setVisibility(View.VISIBLE);
      presets.setVisibility(View.VISIBLE);
      vis(R.id.trim_preset_last30, pendingDurationSec > 35);
      vis(R.id.trim_preset_30, pendingDurationSec > 30);
      updatingTrimInputs = false;
      updateTrimSummary(0, pendingDurationSec);
    } else {
      slider.setVisibility(View.GONE);
      presets.setVisibility(View.GONE);
      vis(R.id.download_trim_summary, false);
    }
    vis(R.id.download_trim_preview, !pendingPreviewUrl.isEmpty());
  }

  void applyTrimPreset(int startSec, int endSec) {
    int max = pendingDurationSec;
    int s = Math.max(0, startSec);
    int e = (max > 0 && endSec > 0) ? Math.min(max, endSec) : endSec;
    updatingTrimInputs = true;
    TextView tsStart = findViewById(R.id.download_trim_start);
    TextView tsEnd = findViewById(R.id.download_trim_end);
    tsStart.setText(s <= 0 ? "" : TimeUtils.formatTrimToken(s));
    tsEnd.setText((e <= 0 || (max > 0 && e >= max)) ? "" : TimeUtils.formatTrimToken(e));
    if (max >= 2) {
      RangeSlider slider = findViewById(R.id.download_trim_slider);
      float hi = (e > s) ? Math.min(max, e) : max;
      slider.setValues((float) Math.min(s, max - 1), Math.max(hi, Math.min(s, max - 1) + 1f));
    }
    updatingTrimInputs = false;
    updateTrimSummary(s, e > 0 ? e : max);
  }

  void syncSliderFromTrimInputs() {
    if (pendingDurationSec < 2) return;
    String sRaw = ((TextView) findViewById(R.id.download_trim_start)).getText().toString().trim();
    String eRaw = ((TextView) findViewById(R.id.download_trim_end)).getText().toString().trim();
    int s = sRaw.isEmpty() ? 0 : TimeUtils.parseSeconds(sRaw);
    int e = eRaw.isEmpty() ? pendingDurationSec : TimeUtils.parseSeconds(eRaw);
    if (s >= 0 && e > s && s < pendingDurationSec) {
      updatingTrimInputs = true;
      RangeSlider slider = findViewById(R.id.download_trim_slider);
      slider.setValues((float) s, (float) Math.min(e, pendingDurationSec));
      updatingTrimInputs = false;
      updateTrimSummary(s, Math.min(e, pendingDurationSec));
    }
  }

  void updateTrimSummary(int startSec, int endSec) {
    TextView tv = findViewById(R.id.download_trim_summary);
    if (endSec > startSec) {
      tv.setText(getString(R.string.trim_summary_fmt, TimeUtils.formatSeconds(endSec - startSec)));
      tv.setVisibility(View.VISIBLE);
    } else {
      tv.setVisibility(View.GONE);
    }
  }

  void openLiveTrimPreview() {
    if (pendingPreviewUrl == null || pendingPreviewUrl.isEmpty()) {
      toast(R.string.trim_preview_unavailable);
      return;
    }
    String sRaw = ((TextView) findViewById(R.id.download_trim_start)).getText().toString().trim();
    String eRaw = ((TextView) findViewById(R.id.download_trim_end)).getText().toString().trim();
    String trimErr = TimeUtils.validateTrim(sRaw, eRaw, pendingDurationSec);
    if (trimErr != null) {
      int msgRes = "invalid_start".equals(trimErr) ? R.string.trim_err_start
          : "invalid_end".equals(trimErr) ? R.string.trim_err_end
          : "order".equals(trimErr) ? R.string.trim_err_order
          : R.string.trim_err_exceeds;
      toast(msgRes);
      return;
    }
    long sMs = sRaw.isEmpty() ? 0L : Math.max(0L, TimeUtils.parseSeconds(sRaw) * 1000L);
    long eMs = eRaw.isEmpty() ? -1L : Math.max(-1L, TimeUtils.parseSeconds(eRaw) * 1000L);
    String title = ((TextView) findViewById(R.id.download_name)).getText().toString();
    openInAppPlayer(Uri.parse(pendingPreviewUrl), title, true, sMs, eMs);
  }

  String extractDirectPreviewUrl(JSONObject meta) {
    if (meta == null) return "";
    String direct = meta.optString("url", "");
    if (direct.startsWith("https://")) return direct;
    JSONArray formats = meta.optJSONArray("formats");
    if (formats == null) return "";
    String fallback = "";
    for (int i = formats.length() - 1; i >= 0; i--) {
      JSONObject f = formats.optJSONObject(i);
      if (f == null) continue;
      String u = f.optString("url", "");
      if (!u.startsWith("https://")) continue;
      String vcodec = f.optString("vcodec", "none");
      String acodec = f.optString("acodec", "none");
      int h = f.optInt("height", 0);
      if (!"none".equals(vcodec) && !"none".equals(acodec) && h <= 720) {
        return u;
      }
      if (fallback.isEmpty() && !"none".equals(vcodec)) fallback = u;
    }
    return fallback;
  }

  // ---- URL Mapping & Duplicate Detection ----
  void saveUrlForDownload(long dmId, String url) {
    if (dmId < 0 || url == null || url.isEmpty()) return;
    try {
      String clean = MediaLinks.cleanUrl(url);
      JSONObject map = new JSONObject(p.getString("dl_url_map", "{}"));
      map.put(String.valueOf(dmId), clean);
      while (map.length() > 250) {
        Iterator<String> it = map.keys();
        if (!it.hasNext()) break;
        String first = it.next();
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
    String clean = MediaLinks.cleanUrl(url);
    try {
      JSONObject map = new JSONObject(p.getString("dl_url_map", "{}"));
      DownloadManager dm = getSystemService(DownloadManager.class);
      Iterator<String> keys = map.keys();
      while (keys.hasNext()) {
        String k = keys.next();
        if (clean.equals(MediaLinks.cleanUrl(map.optString(k)))) {
          long id = Long.parseLong(k);
          Uri u = dm.getUriForDownloadedFile(id);
          if (u != null && isUriReadable(u)) return id;
        }
      }
    } catch (Exception ignored) {}
    return -1;
  }

  void showDownloadScreen(String url) {
    showDownloadScreenInternal(MediaLinks.cleanUrl(url), false);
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
    updatingTrimInputs = true;
    ((TextView) findViewById(R.id.download_trim_start)).setText("");
    ((TextView) findViewById(R.id.download_trim_end)).setText("");
    updatingTrimInputs = false;
    ((CompoundButton) findViewById(R.id.download_subtitles)).setChecked(false);
    ((CompoundButton) findViewById(R.id.download_embed_meta)).setChecked(p.getBoolean("embed_meta_default", true));
    configureTrimSlider(0);

    pendingUrl = url;
    pendingMedia = null;
    pendingVideoInfo = null;
    pendingYtdlMeta = null;
    pendingPreviewUrl = "";
    lastYtdlFile = null;
    lastYtdlMime = null;
    activeDownloadId = -1;
    pendingPlatform = MediaLinks.platform(url);
    recordRecentLink(url);

    if (p.getBoolean("yt_audio_default", false) && MediaLinks.isYouTubeFamily(pendingPlatform)) {
      downloadMode = DownloadOptions.MODE_MP3;
      check(R.id.download_format, DownloadOptions.MODE_MP3);
    } else {
      String savedFmt = p.getString("download_format", DownloadOptions.MODE_MP4);
      if (!isValidMode(savedFmt)) savedFmt = DownloadOptions.MODE_MP4;
      downloadMode = savedFmt;
      check(R.id.download_format, savedFmt);
    }
    updatePlatformBadge(findViewById(R.id.download_platform), pendingPlatform);
    findViewById(R.id.download_info_card).setVisibility(View.GONE);
    findViewById(R.id.download_duration).setVisibility(View.GONE);
    resetQualityChipLabels();
    ((TextView) findViewById(R.id.download_name)).setText(R.string.preparing);
    findViewById(R.id.download_error).setVisibility(View.GONE);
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
    final long prepareGen = ++monitorGeneration;
    new Thread(() -> prepareMedia(pendingUrl, prepareGen)).start();
  }

  void closeDownloadScreen() {
    autoStartOnReady = false;
    monitorGeneration++;
    cancelActiveYtdl();
    releasePlayer();
    ViewGroup root = findViewById(R.id.root);
    TransitionManager.endTransitions(root);
    if (uiReady) {
      TransitionManager.beginDelayedTransition(root, new MaterialSharedAxis(MaterialSharedAxis.X, false));
    }
    findViewById(R.id.download_screen).setVisibility(View.GONE);
    if (downloadBackCallback != null) downloadBackCallback.setEnabled(false);
    findViewById(R.id.home).setVisibility(View.VISIBLE);
    ensureChromeVisible();
    refreshRecentDownloads();
    refreshHomeStatsPill();
    checkClipboardBanner();
    renderQueuePanel();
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

    String durText = durationSec > 0 ? TimeUtils.formatSeconds(durationSec) : "";
    if (!durText.isEmpty()) {
      durView.setText(durText);
      durView.setVisibility(View.VISIBLE);
    } else {
      durView.setVisibility(View.GONE);
    }

    List<String> parts = new ArrayList<>();
    if (views > 0) parts.add(getString(R.string.info_views, TimeUtils.formatCount(views)));
    if (likes > 0) parts.add(getString(R.string.info_likes, TimeUtils.formatCount(likes)));
    if (comments > 0) parts.add(getString(R.string.info_comments, TimeUtils.formatCount(comments)));
    if (shares > 0) parts.add(getString(R.string.info_shares, TimeUtils.formatCount(shares)));

    if (!parts.isEmpty()) {
      statsView.setText(android.text.TextUtils.join(" • ", parts));
      statsView.setVisibility(View.VISIBLE);
    } else {
      statsView.setVisibility(View.GONE);
    }
    card.setVisibility((!cleanAuthor.isEmpty() || !durText.isEmpty() || !parts.isEmpty()) ? View.VISIBLE : View.GONE);
  }

  // Fixed: accurately add bestAudio ONLY for video-only formats (acodec == "none")
  long[] computeYtdlBucketSizes(JSONObject json) {
    long bestV = 0, medV = 0, lowV = 0, bestAudio = 0;
    boolean bestHasAudio = false, medHasAudio = false, lowHasAudio = false;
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
        if (sz > bestV) { bestV = sz; bestHasAudio = hasAudio; }
        if (h > 0 && h <= 720 && sz > medV) { medV = sz; medHasAudio = hasAudio; }
        if (h > 0 && h <= 480 && sz > lowV) { lowV = sz; lowHasAudio = hasAudio; }
      }
    }
    long outBest = bestV > 0 ? bestV + (bestHasAudio ? 0 : bestAudio) : 0;
    long outMed = medV > 0 ? medV + (medHasAudio ? 0 : bestAudio) : 0;
    long outLow = lowV > 0 ? lowV + (lowHasAudio ? 0 : bestAudio) : 0;
    return new long[]{outBest, outMed, outLow};
  }

  void prepareMedia(String url, long gen) {
    boolean isTikTok = MediaLinks.isTikTok(url);
    Exception firstTikTokError = null;
    if (isTikTok) {
      try {
        JSONObject item = fetchItem(url);
        if (monitorGeneration != gen) return;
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
        pendingPreviewUrl = video != null ? video.optString("playAddr", video.optString("best", "")) : "";
        final JSONObject stObj = item.optJSONObject("stats");
        final long ttViews = stObj != null ? stObj.optLong("views", 0) : 0;
        final long ttLikes = stObj != null ? stObj.optLong("likes", 0) : 0;
        final long ttComments = stObj != null ? stObj.optLong("comments", 0) : 0;
        final long ttShares = stObj != null ? stObj.optLong("shares", 0) : 0;
        runOnUiThread(() -> {
          if (!isAlive() || monitorGeneration != gen) return;
          ((TextView) findViewById(R.id.download_name)).setText(title);
          populateDownloadInfo(ttAuthor, ttDur, ttViews, ttLikes, ttComments, ttShares);
          configureTrimSlider(ttDur);
          updateQualityChipLabels(item);
          updateQualitySectionVisibility();
          findViewById(R.id.download_start).setEnabled(true);
          if (autoStartOnReady) {
            autoStartOnReady = false;
            startDownload();
          }
        });
        loadPreviewBitmap(cover, gen);
        return;
      } catch (Exception e) {
        firstTikTokError = e;
        Log.w("Kadro", "TikTok parser failed, trying yt-dlp fallback", e);
      }
    }

    try {
      if (!ytdlInitDone) {
        runOnUiThread(() -> {
          if (isAlive() && monitorGeneration == gen) {
            ((TextView) findViewById(R.id.download_name)).setText(R.string.engine_initializing);
          }
        });
      }
      if (!waitForYtdlReady()) {
        throw new IOException("yt-dlp engine unavailable");
      }
      List<String> candidates = MediaLinks.PLATFORM_FACEBOOK.equals(MediaLinks.platform(url))
          ? FacebookResolver.candidateUrls(url) : Collections.singletonList(url);
      String rawJson = null;
      Throwable lastErr = null;
      String winningUrl = candidates.get(0);
      for (String cand : candidates) {
        if (monitorGeneration != gen) return;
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
      if (monitorGeneration != gen) return;
      if (rawJson == null) throw (lastErr != null ? lastErr : new IOException("No response from yt-dlp"));
      pendingUrl = winningUrl;
      JSONObject meta = new JSONObject(rawJson);
      pendingYtdlMeta = meta;
      pendingVideoInfo = null;
      pendingMedia = null;
      pendingPreviewUrl = extractDirectPreviewUrl(meta);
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
        if (!isAlive() || monitorGeneration != gen) return;
        ((TextView) findViewById(R.id.download_name)).setText(title);
        populateDownloadInfo(uploader, durSec, views, likes, comments, shares);
        configureTrimSlider(durSec);
        updateYtdlQualityChipLabelsWithSizes(bucketSizes[0], bucketSizes[1], bucketSizes[2]);
        updateQualitySectionVisibility();
        findViewById(R.id.download_start).setEnabled(true);
        if (autoStartOnReady) {
          autoStartOnReady = false;
          startDownload();
        }
      });
      loadPreviewBitmap(thumb, gen);
    } catch (Throwable e) {
      if (monitorGeneration != gen) return;
      Log.e("Kadro", "Media preparation failed", e);
      Throwable shown = firstTikTokError != null && !ytdlReady ? firstTikTokError : e;
      String reason = shown.getMessage();
      if (reason == null || reason.isEmpty()) reason = shown.getClass().getSimpleName();
      if (reason.length() > 450) reason = reason.substring(0, 450);
      final String detail = reason;
      final boolean isYtdlErr = !isTikTok || ytdlReady;
      runOnUiThread(() -> {
        if (!isAlive() || monitorGeneration != gen) return;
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

  void loadPreviewBitmap(String coverUrl, long gen) {
    if (coverUrl == null || coverUrl.isEmpty()) return;
    new Thread(() -> {
      HttpURLConnection c = null;
      Bitmap bitmap = null;
      try {
        c = (HttpURLConnection) new URL(coverUrl).openConnection();
        c.setInstanceFollowRedirects(true);
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8");
        int code = c.getResponseCode();
        if (code < 200 || code >= 300) return;
        int length = c.getContentLength();
        if (length > 8 * 1024 * 1024) return;

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        try (InputStream in = c.getInputStream()) {
          for (int n; (n = in.read(buffer)) != -1; ) {
            total += n;
            if (total > 8 * 1024 * 1024) throw new IOException("Preview too large");
            bytes.write(buffer, 0, n);
          }
        }
        byte[] data = bytes.toByteArray();
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return;
        int sample = 1;
        while (bounds.outWidth / sample > 720 || bounds.outHeight / sample > 720) sample *= 2;
        BitmapFactory.Options decode = new BitmapFactory.Options();
        decode.inSampleSize = sample;
        bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, decode);
        if (bitmap == null) return;
        final Bitmap ready = bitmap;
        bitmap = null;
        runOnUiThread(() -> {
          if (isAlive() && monitorGeneration == gen) {
            ((ImageView) findViewById(R.id.download_preview)).setImageBitmap(ready);
          } else if (!ready.isRecycled()) {
            ready.recycle();
          }
        });
      } catch (Exception ignored) {
      } finally {
        if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        if (c != null) c.disconnect();
      }
    }, "Kadro-preview").start();
  }

  void applyYtdlPlatformOptions(YoutubeDLRequest req, String url) {
    if (MediaLinks.PLATFORM_FACEBOOK.equals(MediaLinks.platform(url))) {
      req.addOption("--user-agent", FacebookResolver.FB_UA);
      req.addOption("--add-header", "Accept-Language:en-US,en;q=0.9");
    }
  }

  // Keep Android User-Agent headers intact for fast TikTok parser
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
      for (int n; (n = in.read(part)) > 0; ) {
        if (buf.size() + n > 8 * 1024 * 1024) throw new IOException("TikTok page too large");
        buf.write(part, 0, n);
      }
    } finally {
      c.disconnect();
    }
    return Tt.item(buf.toString("UTF-8"), responseHost, responseCode, contentType);
  }

  String safeLocalFileBaseName(String title) {
    String name = title == null ? "" : title.trim();
    int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
    if (slash >= 0) name = name.substring(slash + 1);
    int dot = name.lastIndexOf('.');
    if (dot > 0) name = name.substring(0, dot);
    name = name.replaceAll("[\\p{Cntrl}\\\\/:*?\"<>|]+", "_")
        .replaceAll("[^\\p{L}\\p{N} _().-]+", "_")
        .trim()
        .replaceAll("\\s+", "_")
        .replaceAll("^[. ]+", "")
        .replaceAll("[. ]+$", "");
    if (name.length() > 80) name = name.substring(0, 80).replaceAll("[. _-]+$", "");
    return name.isEmpty() ? "media" : name;
  }

  String uniqueLocalFileBaseName(File dir, String base, String extension) {
    String candidate = base;
    int suffix = 2;
    while (new File(dir, candidate + "." + extension).exists() && suffix < 10000) {
      candidate = base + "_" + suffix++;
    }
    return candidate;
  }

  File getOutputDir(String filename, boolean useGalleryFolders, boolean isRingtone) {
    String baseDir;
    if (isRingtone) {
      baseDir = Environment.DIRECTORY_RINGTONES;
    } else if (filename.endsWith(".gif")) {
      baseDir = useGalleryFolders ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_DOWNLOADS;
    } else if (!useGalleryFolders) {
      baseDir = Environment.DIRECTORY_DOWNLOADS;
    } else {
      baseDir = filename.endsWith(".mp4") ? Environment.DIRECTORY_MOVIES
          : filename.endsWith(".mp3") ? Environment.DIRECTORY_MUSIC
          : Environment.DIRECTORY_PICTURES;
    }
    File out = new File(Environment.getExternalStoragePublicDirectory(baseDir), "Kadro");
    if (!out.isDirectory() && !out.mkdirs()) throw new IllegalStateException("Cannot create output directory");
    if (!out.isDirectory() || !out.canWrite()) throw new IllegalStateException("Output directory is not writable");
    return out;
  }

  YoutubeDLRequest buildYtdlDownloadRequest(String url, DownloadOptions opts, File outDir, String baseName) {
    YoutubeDLRequest request = new YoutubeDLRequest(url);
    request.addOption("--no-playlist");
    applyYtdlPlatformOptions(request, url);

    if (opts.sponsorBlock && MediaLinks.isYouTubeFamily(MediaLinks.platform(url))) {
      request.addOption("--sponsorblock-remove", "sponsor,intro,outro,selfpromo");
    }

    if (opts.hasTrim()) {
      String sVal = opts.trimStartSec >= 0 ? TimeUtils.formatTrimToken(opts.trimStartSec) : "0:00";
      String eVal = opts.trimEndSec >= 0 ? TimeUtils.formatTrimToken(opts.trimEndSec) : "inf";
      request.addOption("--download-sections", "*" + sVal + "-" + eVal);
      request.addOption("--force-keyframes-at-cuts");
    }

    if (opts.subtitles && DownloadOptions.MODE_MP4.equals(opts.mode)
        && MediaLinks.isYouTubeFamily(MediaLinks.platform(url))) {
      request.addOption("--write-subs");
      request.addOption("--write-auto-subs");
      request.addOption("--sub-lang", opts.subLang);
      request.addOption("--convert-subs", "srt");
    }

    // For GIF mode we download a compact MP4 first then convert with local FFmpeg palettegen
    String targetExt = DownloadOptions.MODE_GIF.equals(opts.mode) ? "mp4" : opts.outputExt();
    request.addOption("-o", new File(outDir, baseName + ".%(ext)s").getAbsolutePath());

    if (opts.isAudioOutput()) {
      request.addOption("-x");
      request.addOption("--audio-format", "mp3");
      request.addOption("--audio-quality", opts.mp3Bitrate + "K");
      if (opts.embedMetadata) {
        request.addOption("--embed-metadata");
        request.addOption("--embed-thumbnail");
      }
    } else {
      String selector;
      if (DownloadOptions.MODE_GIF.equals(opts.mode) || "low".equals(opts.quality)) {
        selector = "bv*[height<=480][ext=mp4]+ba[ext=m4a]/b[height<=480][ext=mp4]/b";
      } else if ("best".equals(opts.quality)) {
        selector = "bv*[ext=mp4]+ba[ext=m4a]/b[ext=mp4]/b";
      } else {
        selector = "bv*[height<=720][ext=mp4]+ba[ext=m4a]/b[height<=720][ext=mp4]/b";
      }
      request.addOption("-f", selector);
      request.addOption("--merge-output-format", "mp4");
      if (opts.embedMetadata && !DownloadOptions.MODE_GIF.equals(opts.mode)) {
        request.addOption("--embed-metadata");
      }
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

  long registerYtdlFile(File file, String ext, String sourceUrl, boolean isBatch) {
    String mime = "mp3".equals(ext) ? "audio/mpeg"
        : "gif".equals(ext) ? "image/gif"
        : "video/mp4";
    if (!isBatch) {
      lastYtdlFile = file;
      lastYtdlMime = mime;
    }
    try {
      MediaScannerConnection.scanFile(this, new String[]{file.getAbsolutePath()}, new String[]{mime}, null);
    } catch (Exception ignored) {}
    try {
      DownloadManager dm = getSystemService(DownloadManager.class);
      long id = dm.addCompletedDownload(file.getName(), "Kadro", true, mime, file.getAbsolutePath(), file.length(), !isBatch);
      if (id >= 0) {
        saveUrlForDownload(id, sourceUrl);
        if (!isBatch) haptic(true);
        return id;
      }
    } catch (Exception e) {
      Log.w("Kadro", "addCompletedDownload skipped", e);
    }
    return -1;
  }

  void startDownload() {
    if (pendingMedia == null && pendingYtdlMeta == null) {
      toast(R.string.wait);
      return;
    }
    // Strict trim validation on UI thread BEFORE starting
    String sRaw = ((TextView) findViewById(R.id.download_trim_start)).getText().toString().trim();
    String eRaw = ((TextView) findViewById(R.id.download_trim_end)).getText().toString().trim();
    String trimErr = TimeUtils.validateTrim(sRaw, eRaw, pendingDurationSec);
    if (trimErr != null) {
      int msgRes = "invalid_start".equals(trimErr) ? R.string.trim_err_start
          : "invalid_end".equals(trimErr) ? R.string.trim_err_end
          : "order".equals(trimErr) ? R.string.trim_err_order
          : R.string.trim_err_exceeds;
      haptic(false);
      toast(msgRes);
      return;
    }

    DownloadOptions opts = captureCurrentOptions(false);
    boolean needsYtdl = pendingYtdlMeta != null
        || opts.hasTrim()
        || DownloadOptions.MODE_GIF.equals(opts.mode)
        || DownloadOptions.MODE_RINGTONE.equals(opts.mode)
        || opts.subtitles;

    final long gen = ++monitorGeneration;
    findViewById(R.id.download_progress_card).setVisibility(View.VISIBLE);
    findViewById(R.id.download_actions).setVisibility(View.GONE);
    Button startBtn = findViewById(R.id.download_start);
    startBtn.setEnabled(false);
    startBtn.setText(R.string.download_now);
    ((TextView) findViewById(R.id.download_remaining)).setText(R.string.size_unknown);

    if (needsYtdl) {
      startYtdlDownload(gen, opts);
      return;
    }

    // Fast TikTok DownloadManager path
    final String sourceUrl = pendingUrl;
    new Thread(() -> {
      try {
        String baseName = TimeUtils.makeFileName(
            opts.fileTemplate,
            pendingMedia.getJSONObject("author").optString("uniqueId", "tiktok"),
            pendingMedia.optString("desc", ""),
            pendingMedia.optString("id", "video"));
        captions.setLength(0);
        captions.append(pendingMedia.optString("desc")).append('\n');

        if (DownloadOptions.MODE_MP3.equals(opts.mode)) {
          String url = pendingMedia.getJSONObject("music").getString("playUrl");
          long id = save(url, baseName + ".mp3", sourceUrl, opts);
          activeDownloadId = id;
          if (id >= 0) monitorSingleWithFallback(gen, id, baseName + ".mp3", sourceUrl, opts, new ArrayList<>(), 0);
        } else if (pendingMedia.has("imagePost")) {
          JSONArray a = pendingMedia.getJSONObject("imagePost").getJSONArray("images");
          List<Long> ids = new ArrayList<>();
          for (int i = 0; i < a.length(); i++) {
            String imgUrl = a.getJSONObject(i).getJSONObject("imageURL").getJSONArray("urlList").getString(0);
            long id = save(imgUrl, baseName + "_" + (i + 1) + ".jpg", sourceUrl, opts);
            ids.add(id);
            activeDownloadId = id;
          }
          if (!ids.isEmpty()) monitorCarousel(gen, ids);
        } else {
          JSONObject video = pendingMedia.getJSONObject("video");
          String primary = "best".equals(opts.quality) ? video.optString("best", "")
              : "low".equals(opts.quality) ? video.optString("low", "")
              : video.optString("playAddr", "");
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
          long id = save(primary, baseName + ".mp4", sourceUrl, opts);
          activeDownloadId = id;
          if (id >= 0) monitorSingleWithFallback(gen, id, baseName + ".mp4", sourceUrl, opts, fallbacks, 0);
        }
      } catch (Throwable e) {
        Log.e("Kadro", "Download start failed", e);
        if (MediaLinks.isTikTok(sourceUrl) && ytdlReady && monitorGeneration == gen) {
          startYtdlDownload(gen, opts);
          return;
        }
        String msg = e.getMessage();
        if (msg == null || msg.trim().isEmpty()) msg = e.getClass().getSimpleName();
        if (msg.length() > 140) msg = msg.substring(0, 140);
        final String fMsg = msg;
        runOnUiThread(() -> {
          if (!isAlive() || monitorGeneration != gen) return;
          haptic(false);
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

  void startYtdlDownload(long gen, DownloadOptions opts) {
    final JSONObject meta = pendingYtdlMeta;
    final JSONObject ttMeta = pendingMedia;
    final String url = pendingUrl;
    final boolean isGif = DownloadOptions.MODE_GIF.equals(opts.mode);
    final boolean isRingtone = DownloadOptions.MODE_RINGTONE.equals(opts.mode);
    final String finalExt = opts.outputExt();
    final String dlExt = isGif ? "mp4" : finalExt;
    final String processId = "kadro_" + gen;
    activeYtdlProcessId = processId;
    Work.begin(this, ((TextView) findViewById(R.id.download_name)).getText().toString());
    new Thread(() -> {
      boolean ok = false;
      File workDirForCleanup = null;
      File gifOutputForCleanup = null;
      String baseNameForCleanup = null;
      try {
        if (!waitForYtdlReady()) throw new IOException("yt-dlp unavailable");
        if (monitorGeneration != gen || !processId.equals(activeYtdlProcessId)) return;
        String author = meta != null ? meta.optString("uploader", meta.optString("channel", ""))
            : (ttMeta != null ? ttMeta.getJSONObject("author").optString("uniqueId", "tiktok") : "");
        if (author.isEmpty()) author = pendingPlatform.toLowerCase(Locale.ROOT);
        String title = meta != null ? meta.optString("title", "")
            : (ttMeta != null ? ttMeta.optString("desc", "") : "");
        String idStr = meta != null ? meta.optString("id", "media")
            : (ttMeta != null ? ttMeta.optString("id", "media") : "media");
        String baseName = TimeUtils.makeFileName(opts.fileTemplate, author, title, idStr);

        File workDir = isGif
            ? new File(getCacheDir(), "gif_work")
            : getOutputDir("." + dlExt, opts.galleryFolders, isRingtone);
        if (!workDir.exists() && !workDir.mkdirs()) throw new IOException("Cannot create output directory");
        baseName = uniqueLocalFileBaseName(workDir, baseName, dlExt);
        workDirForCleanup = workDir;
        baseNameForCleanup = baseName;
        if (isGif) {
          File gifDir = getOutputDir(".gif", true, false);
          baseName = uniqueLocalFileBaseName(gifDir, baseName, "gif");
        }

        // Cap GIF duration at 20s for sane file size
        DownloadOptions execOpts = opts;
        boolean gifCapped = false;
        if (isGif) {
          int s = Math.max(0, opts.trimStartSec);
          int e = opts.trimEndSec;
          if (e < 0 || e - s > MAX_GIF_SECONDS) {
            e = s + MAX_GIF_SECONDS;
            gifCapped = true;
          }
          execOpts = new DownloadOptions(opts.mode, "low", opts.mp3Bitrate, s, e,
              false, opts.subLang, opts.sponsorBlock, false, opts.fileTemplate, opts.galleryFolders);
        }
        final boolean showGifCapNote = gifCapped;
        YoutubeDLRequest request = buildYtdlDownloadRequest(url, execOpts, workDir, baseName);

        boolean allowAutoRetry = p.getBoolean("auto_retry_engine", true) && isOnWifi();
        for (int attempt = 0; ; attempt++) {
          try {
            if (monitorGeneration != gen || !processId.equals(activeYtdlProcessId)) return;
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
                if (!isAlive() || monitorGeneration != gen) return;
                LinearProgressIndicator bar = findViewById(R.id.download_progress);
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
                remaining.setText((eta > 0 && eta < 3600) ? formatEta(eta) : getString(R.string.size_unknown));
              });
              return kotlin.Unit.INSTANCE;
            });
            break;
          } catch (Exception ex) {
            if (attempt > 0 || !allowAutoRetry || monitorGeneration != gen
                || !processId.equals(activeYtdlProcessId) || !TimeUtils.isRetryableYtdlError(ex.getMessage())) {
              throw ex;
            }
            YoutubeDL.getInstance().updateYoutubeDL(getApplicationContext(), YoutubeDL.UpdateChannel._STABLE);
            p.edit().putLong("engine_at", System.currentTimeMillis()).apply();
          }
        }
        if (monitorGeneration != gen) return;
        File saved = findDownloadedFile(workDir, baseName, dlExt);
        if (saved == null) throw new IOException("Output file not found");

        if (isGif) {
          runOnUiThread(() -> {
            if (!isAlive() || monitorGeneration != gen) return;
            ((LinearProgressIndicator) findViewById(R.id.download_progress)).setIndeterminate(true);
            ((TextView) findViewById(R.id.download_progress_text)).setText(R.string.local_convert_started);
          });
          File gifDir = getOutputDir(".gif", true, false);
          File gifOut = new File(gifDir, baseName + ".gif");
          gifOutputForCleanup = gifOut;
          List<String> ffArgs = Arrays.asList(
              "-i", saved.getAbsolutePath(),
              "-t", String.valueOf(MAX_GIF_SECONDS),
              "-filter_complex", "[0:v]fps=12,scale=480:-1:flags=lanczos,split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse[v]",
              "-map", "[v]", "-an",
              gifOut.getAbsolutePath()
          );
          runLocalFfmpeg(ffArgs);
          saved.delete();
          saved = gifOut;
        }

        long dmId = registerYtdlFile(saved, finalExt, url, false);
        activeDownloadId = dmId;
        ok = true;
        final File finalSaved = saved;
        runOnUiThread(() -> {
          if (!isAlive() || monitorGeneration != gen) return;
          Button startBtn = findViewById(R.id.download_start);
          startBtn.setText(R.string.download_now);
          startBtn.setVisibility(View.GONE);
          startBtn.setEnabled(false);
          findViewById(R.id.download_actions).setVisibility(View.VISIBLE);
          LinearProgressIndicator bar = findViewById(R.id.download_progress);
          bar.setIndeterminate(false);
          bar.setProgressCompat(100, true);
          ((TextView) findViewById(R.id.download_progress_text)).setText(R.string.ok);
          ((TextView) findViewById(R.id.download_remaining)).setText(finalSaved.getName());
          if (isRingtone) toast(R.string.ringtone_saved);
          else if (isGif) toast(showGifCapNote ? R.string.gif_too_long : R.string.gif_saved);
          refreshRecentDownloads();
          refreshHomeStatsPill();
        });
      } catch (Throwable e) {
        if (monitorGeneration != gen) return;
        Log.e("Kadro", "yt-dlp download failed", e);
        String yMsg = e.getMessage();
        if (yMsg == null || yMsg.trim().isEmpty()) yMsg = e.getClass().getSimpleName();
        if (yMsg.length() > 140) yMsg = yMsg.substring(0, 140);
        final String fYMsg = yMsg;
        runOnUiThread(() -> {
          if (!isAlive() || monitorGeneration != gen) return;
          haptic(false);
          Button btn = findViewById(R.id.download_start);
          btn.setText(R.string.download_retry);
          btn.setVisibility(View.VISIBLE);
          btn.setEnabled(true);
          ((TextView) findViewById(R.id.download_progress_text)).setText(R.string.fail);
          ((TextView) findViewById(R.id.download_remaining)).setText(fYMsg);
        });
      } finally {
        if (!ok) {
          if (gifOutputForCleanup != null) gifOutputForCleanup.delete();
          if (workDirForCleanup != null && baseNameForCleanup != null) {
            File[] leftovers = workDirForCleanup.listFiles();
            if (leftovers != null) {
              String prefix = baseNameForCleanup + ".";
              for (File leftover : leftovers) {
                if (leftover.getName().startsWith(prefix)) leftover.delete();
              }
            }
          }
        }
        if (processId.equals(activeYtdlProcessId)) activeYtdlProcessId = null;
        Work.end(this, ok);
      }
    }).start();
  }

  long save(String url, String name, String sourceUrl, DownloadOptions opts) {
    Uri uri = Uri.parse(url);
    String subDir = DownloadOptions.MODE_RINGTONE.equals(opts.mode)
        ? Environment.DIRECTORY_RINGTONES
        : opts.galleryFolders
            ? (name.endsWith(".mp4") ? Environment.DIRECTORY_MOVIES
                : name.endsWith(".mp3") ? Environment.DIRECTORY_MUSIC
                : Environment.DIRECTORY_PICTURES)
            : Environment.DIRECTORY_DOWNLOADS;
    DownloadManager.Request r = new DownloadManager.Request(uri)
        .addRequestHeader("User-Agent", UA)
        .addRequestHeader("Referer", "https://www.tiktok.com/")
        .setTitle(name)
        .setDescription("Kadro")
        .setAllowedOverMetered(!p.getBoolean("wifi", false))
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(subDir, "Kadro/" + name);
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
    long id = getSystemService(DownloadManager.class).enqueue(r);
    if (id >= 0) saveUrlForDownload(id, sourceUrl);
    return id;
  }

  void monitorCarousel(long gen, List<Long> ids) {
    DownloadManager dm = getSystemService(DownloadManager.class);
    final int totalCount = ids.size();
    while (monitorGeneration == gen) {
      int done = 0, failed = 0;
      for (long id : ids) {
        try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
          if (c != null && c.moveToFirst()) {
            int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            if (st == DownloadManager.STATUS_SUCCESSFUL) done++;
            else if (st == DownloadManager.STATUS_FAILED) failed++;
          }
        }
      }
      final int fDone = done, fFailed = failed, finished = done + failed;
      final int pct = totalCount > 0 ? (finished * 100) / totalCount : 0;
      runOnUiThread(() -> {
        if (!isAlive() || monitorGeneration != gen) return;
        LinearProgressIndicator bar = findViewById(R.id.download_progress);
        bar.setIndeterminate(false);
        bar.setProgressCompat(pct, true);
        ((TextView) findViewById(R.id.download_progress_text))
            .setText(getString(R.string.carousel_progress, Math.min(finished + 1, totalCount), totalCount));
        ((TextView) findViewById(R.id.download_remaining)).setText(finished + " / " + totalCount);
      });
      if (finished >= totalCount) {
        runOnUiThread(() -> {
          if (!isAlive() || monitorGeneration != gen) return;
          boolean anySuccess = fDone > 0;
          haptic(anySuccess);
          Button startBtn = findViewById(R.id.download_start);
          startBtn.setText(anySuccess ? R.string.download_now : R.string.download_retry);
          startBtn.setVisibility(anySuccess ? View.GONE : View.VISIBLE);
          startBtn.setEnabled(!anySuccess);
          findViewById(R.id.download_actions).setVisibility(anySuccess ? View.VISIBLE : View.GONE);
          ((TextView) findViewById(R.id.download_progress_text)).setText(
              anySuccess ? getString(R.string.carousel_done, fDone) : getString(R.string.fail));
          ((TextView) findViewById(R.id.download_remaining)).setText(fFailed > 0 ? (fDone + " / " + totalCount) : "");
          refreshRecentDownloads();
          refreshHomeStatsPill();
        });
        return;
      }
      try { Thread.sleep(350); } catch (InterruptedException ignored) { return; }
    }
  }

  void monitorSingleWithFallback(long gen, long id, String fileName, String sourceUrl,
                                 DownloadOptions opts, List<String> fallbacks, int fallbackIndex) {
    DownloadManager dm = getSystemService(DownloadManager.class);
    long lastTime = 0, lastBytes = 0;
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
            if ((downloaded >= 65536 || progress >= 5) && smoothedBps > 1024 && total > downloaded) {
              double sec = (total - downloaded) / smoothedBps;
              if (sec > 0 && sec < 3600) etaSeconds = (long) Math.ceil(sec);
            }
          }
          final long fEta = etaSeconds;
          final double fBps = smoothedBps;

          runOnUiThread(() -> {
            if (!isAlive() || monitorGeneration != gen) return;
            LinearProgressIndicator bar = findViewById(R.id.download_progress);
            if (progress >= 0) {
              bar.setIndeterminate(false);
              bar.setProgressCompat(progress, true);
            } else {
              bar.setIndeterminate(true);
            }
            String downloadedText = Formatter.formatShortFileSize(this, downloaded);
            String sizeText = total > 0 ? downloadedText + " / " + Formatter.formatShortFileSize(this, total) : downloadedText;
            if (fBps > 1024) sizeText += " • " + Formatter.formatShortFileSize(this, (long) fBps) + "/s";
            ((TextView) findViewById(R.id.download_progress_text)).setText(sizeText);
            ((TextView) findViewById(R.id.download_remaining))
                .setText(fEta >= 0 ? formatEta(fEta) : getString(R.string.size_unknown));
          });
          if (st == DownloadManager.STATUS_FAILED && fallbackIndex < fallbacks.size()) {
            dm.remove(id);
            String nextUrl = fallbacks.get(fallbackIndex);
            runOnUiThread(() -> {
              if (isAlive() && monitorGeneration == gen) {
                ((TextView) findViewById(R.id.download_progress_text)).setText(R.string.retrying_fallback);
              }
            });
            long nextId = save(nextUrl, fileName, sourceUrl, opts);
            activeDownloadId = nextId;
            if (nextId >= 0) {
              monitorSingleWithFallback(gen, nextId, fileName, sourceUrl, opts, fallbacks, fallbackIndex + 1);
              return;
            }
          }
          if (st == DownloadManager.STATUS_SUCCESSFUL || st == DownloadManager.STATUS_FAILED) {
            runOnUiThread(() -> {
              if (!isAlive() || monitorGeneration != gen) return;
              boolean ok = st == DownloadManager.STATUS_SUCCESSFUL;
              haptic(ok);
              Button startBtn = findViewById(R.id.download_start);
              startBtn.setText(ok ? R.string.download_now : R.string.download_retry);
              startBtn.setVisibility(ok ? View.GONE : View.VISIBLE);
              startBtn.setEnabled(!ok);
              findViewById(R.id.download_actions).setVisibility(ok ? View.VISIBLE : View.GONE);
              ((TextView) findViewById(R.id.download_progress_text)).setText(ok ? R.string.ok : R.string.fail);
              if (ok) {
                ((TextView) findViewById(R.id.download_remaining)).setText("");
                refreshRecentDownloads();
                refreshHomeStatsPill();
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

  // ---- Local History, Stats, Tools & FFmpeg Actions ----
  static class HistRow {
    long id, size, ts;
    int status;
    String title;
    boolean isAudio, isVideo, isPhoto, isGif;
  }

  void refreshHomeStatsPill() {
    Chip pill = findViewById(R.id.home_stats_pill);
    if (pill == null) return;
    int count = 0;
    long bytes = 0;
    try (Cursor c = getSystemService(DownloadManager.class).query(new DownloadManager.Query())) {
      while (c != null && c.moveToNext()) {
        if (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) != DownloadManager.STATUS_SUCCESSFUL) continue;
        count++;
        long sz = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
        if (sz > 0) bytes += sz;
      }
    } catch (Exception ignored) {}
    if (count > 0) {
      pill.setText(getString(R.string.home_stats_fmt, count, Formatter.formatShortFileSize(this, bytes)));
      pill.setVisibility(View.VISIBLE);
    } else {
      pill.setVisibility(View.GONE);
    }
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
          if (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) != DownloadManager.STATUS_SUCCESSFUL) continue;
          long id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
          String title = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
          if (title == null) title = "Kadro";
          String lower = title.toLowerCase(Locale.ROOT);
          long size = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
          long ts = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP));
          String sub = (size > 0 ? Formatter.formatShortFileSize(this, size) + " • " : "")
              + (ts > 0 ? df.format(new Date(ts)) : "");
          int icon = lower.endsWith(".mp3") ? R.drawable.ic_audio
              : lower.endsWith(".mp4") ? R.drawable.ic_play
              : R.drawable.ic_image;
          final String fTitle = title;
          Uri rowUri = dm.getUriForDownloadedFile(id);
          boolean isVid = lower.endsWith(".mp4");
          boolean isImg = lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
              || lower.endsWith(".webp") || lower.endsWith(".gif");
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
    } catch (Exception ignored) {}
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
          refreshHomeStatsPill();
          refreshAutoCleanInfo();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  void history() {
    LinearLayout list = findViewById(R.id.list);
    list.removeAllViews();
    DownloadManager dm = getSystemService(DownloadManager.class);
    DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
    int totalCount = 0, videoCount = 0, audioCount = 0, gifCount = 0;
    long totalBytes = 0;
    List<HistRow> rows = new ArrayList<>();
    try (Cursor c = dm.query(new DownloadManager.Query())) {
      if (c != null && c.moveToFirst()) {
        do {
          HistRow r = new HistRow();
          r.id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
          r.title = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
          if (r.title == null) r.title = "Kadro";
          String lower = r.title.toLowerCase(Locale.ROOT);
          r.status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
          r.size = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
          r.ts = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP));
          r.isAudio = lower.endsWith(".mp3");
          r.isVideo = lower.endsWith(".mp4");
          r.isGif = lower.endsWith(".gif");
          r.isPhoto = lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp");
          totalCount++;
          if (r.isVideo) videoCount++;
          if (r.isAudio) audioCount++;
          if (r.isGif) gifCount++;
          if (r.size > 0) totalBytes += r.size;

          if ("video".equals(historyFilter) && !r.isVideo) continue;
          if ("audio".equals(historyFilter) && !r.isAudio) continue;
          if ("photo".equals(historyFilter) && !r.isPhoto) continue;
          if ("gif".equals(historyFilter) && !r.isGif) continue;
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
          if (!historyQuery.isEmpty() && !lower.contains(historyQuery)) continue;
          rows.add(r);
        } while (c.moveToNext());
      }
    }
    final Collator collator = Collator.getInstance(Locale.getDefault());
    collator.setStrength(Collator.PRIMARY);
    Collections.sort(rows, (a, b) -> {
      if ("oldest".equals(historySort)) return Long.compare(a.ts, b.ts);
      if ("largest".equals(historySort)) return Long.compare(b.size, a.size);
      if ("name".equals(historySort)) return collator.compare(a.title, b.title);
      return Long.compare(b.ts, a.ts);
    });
    int shownCount = 0;
    for (HistRow r : rows) {
      String badge = r.status == DownloadManager.STATUS_SUCCESSFUL ? "✓"
          : r.status == DownloadManager.STATUS_FAILED ? "✗" : "⏳";
      StringBuilder sub = new StringBuilder(badge);
      if (r.size > 0) sub.append(" • ").append(Formatter.formatShortFileSize(this, r.size));
      if (r.ts > 0) sub.append(" • ").append(df.format(new Date(r.ts)));
      Uri rowUri = r.status == DownloadManager.STATUS_SUCCESSFUL ? dm.getUriForDownloadedFile(r.id) : null;
      View card = inflateMediaCard(list, r.title, sub.toString(),
          r.isAudio ? R.drawable.ic_audio : r.isVideo ? R.drawable.ic_video : R.drawable.ic_image,
          v -> item(dm, r.id, r.title));
      loadHistoryThumbnail(rowUri, r.isVideo, r.isPhoto || r.isGif, card.findViewById(R.id.row_thumb), card.findViewById(R.id.row_icon));
      card.setAlpha(0);
      card.setTranslationY(24);
      card.animate().alpha(1).translationY(0).setStartDelay(Math.min(shownCount, 8) * 28L);
      list.addView(card);
      shownCount++;
    }
    TextView stats = findViewById(R.id.history_stats);
    stats.setText(totalCount > 0
        ? getString(R.string.history_stats_fmt_v3, totalCount, Formatter.formatShortFileSize(this, totalBytes), videoCount, audioCount, gifCount)
        : "");
    vis(R.id.history_clear, totalCount > 0);
    if (shownCount == 0) {
      TextView t = new TextView(this);
      t.setText(R.string.empty);
      t.setPadding(8, 24, 8, 8);
      list.addView(t);
    }
  }

  File copyUriToTemp(Uri uri, String suffix) throws IOException {
    File tmp = File.createTempFile("kadro_local_", suffix, getCacheDir());
    try {
      try (InputStream in = getContentResolver().openInputStream(uri);
           OutputStream out = new FileOutputStream(tmp)) {
        if (in == null) throw new IOException("Cannot read file");
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
      }
      return tmp;
    } catch (IOException | RuntimeException e) {
      if (tmp.exists()) tmp.delete();
      throw e;
    }
  }

  void item(DownloadManager dm, long id, String title) {
    String lower = title == null ? "" : title.toLowerCase(Locale.ROOT);
    boolean isVideo = lower.endsWith(".mp4");
    boolean isAudio = lower.endsWith(".mp3");
    String srcUrl = getUrlForDownload(id);
    List<String> actions = new ArrayList<>();
    List<String> keys = new ArrayList<>();
    actions.add(getString(R.string.play_in_app)); keys.add("play");
    actions.add(getString(R.string.open)); keys.add("open");
    actions.add(getString(R.string.open_in_files)); keys.add("files");
    actions.add(getString(R.string.share)); keys.add("share");
    if (isVideo) {
      actions.add(getString(R.string.action_extract_mp3)); keys.add("mp3");
      actions.add(getString(R.string.action_make_gif)); keys.add("gif");
    }
    if (isVideo || isAudio) {
      actions.add(getString(R.string.action_make_ringtone)); keys.add("ringtone");
    }
    actions.add(getString(R.string.action_details)); keys.add("details");
    actions.add(getString(R.string.action_rename)); keys.add("rename");
    if (!srcUrl.isEmpty()) {
      actions.add(getString(R.string.copy_link)); keys.add("copy");
      actions.add(getString(R.string.action_redownload)); keys.add("redl");
    }
    actions.add(getString(R.string.move_to_trash)); keys.add("trash");

    new MaterialAlertDialogBuilder(this)
        .setTitle(title)
        .setItems(actions.toArray(new String[0]), (d, which) -> {
          String k = keys.get(which);
          if ("copy".equals(k)) {
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Kadro", MediaLinks.cleanUrl(srcUrl)));
            toast(R.string.clean_link_saved);
            return;
          }
          if ("redl".equals(k)) {
            showDownloadScreenInternal(srcUrl, true);
            return;
          }
          Uri u = dm.getUriForDownloadedFile(id);
          if ("trash".equals(k)) {
            if (u != null) {
              moveUrisToTrash(Collections.singletonList(u), Collections.singletonList(id));
            } else {
              dm.remove(id);
              history();
              refreshRecentDownloads();
              refreshHomeStatsPill();
            }
            return;
          }
          if (u == null) { toast(R.string.later); return; }
          String type = dm.getMimeTypeForDownloadedFile(id);
          if ("play".equals(k) && type != null && (type.startsWith("video/") || type.startsWith("audio/"))) {
            openInAppPlayer(u, title);
          } else if ("play".equals(k) || "open".equals(k) || "files".equals(k)) {
            openFile(u, type, "files".equals(k));
          } else if ("share".equals(k)) {
            shareFile(u, type, title);
          } else if ("details".equals(k)) {
            showFileDetailsDialog(u, title, srcUrl);
          } else if ("rename".equals(k)) {
            showRenameDialog(u, id, title);
          } else if ("mp3".equals(k)) {
            localConvertExtractMp3(u, title, false);
          } else if ("ringtone".equals(k)) {
            if (isAudio) localCopyToRingtone(u, title);
            else localConvertExtractMp3(u, title, true);
          } else if ("gif".equals(k)) {
            showLocalGifDialog(u, title);
          }
        }).show();
  }

  void showFileDetailsDialog(Uri uri, String title, String srcUrl) {
    new Thread(() -> {
      String unknown = getString(R.string.details_unknown);
      String sizeStr = unknown, durStr = unknown, resStr = unknown, brStr = unknown;
      try (AssetFileDescriptor afd = getContentResolver().openAssetFileDescriptor(uri, "r")) {
        if (afd != null && afd.getLength() > 0) sizeStr = Formatter.formatShortFileSize(this, afd.getLength());
      } catch (Throwable ignored) {}
      MediaMetadataRetriever mmr = new MediaMetadataRetriever();
      try {
        mmr.setDataSource(this, uri);
        String dMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
        if (dMs != null) durStr = TimeUtils.formatSeconds((int) (Long.parseLong(dMs) / 1000L));
        String w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
        String h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
        if (w != null && h != null) resStr = w + "×" + h;
        String br = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE);
        if (br != null) brStr = (Long.parseLong(br) / 1000L) + " kbps";
      } catch (Throwable ignored) {
      } finally {
        try { mmr.release(); } catch (Exception ignored) {}
      }
      String msg = getString(R.string.details_fmt, title, sizeStr, durStr, resStr, brStr,
          srcUrl.isEmpty() ? unknown : MediaLinks.cleanUrl(srcUrl));
      runOnUiThread(() -> {
        if (!isAlive()) return;
        new MaterialAlertDialogBuilder(this)
            .setTitle(R.string.action_details)
            .setMessage(msg)
            .setPositiveButton(android.R.string.ok, null)
            .show();
      });
    }).start();
  }

  void showRenameDialog(Uri uri, long dmId, String oldTitle) {
    EditText input = new EditText(this);
    input.setText(oldTitle);
    input.setSingleLine(true);
    int pad = (int) (20 * getResources().getDisplayMetrics().density);
    FrameLayout box = new FrameLayout(this);
    box.setPadding(pad, pad / 2, pad, 0);
    box.addView(input);
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.rename_title)
        .setView(box)
        .setPositiveButton(android.R.string.ok, (d, w) -> {
          String next = input.getText() == null ? "" : input.getText().toString().trim();
          next = next.replaceAll("[/\\\\:*?\"<>|]", "_");
          if (next.isEmpty()) return;
          try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, next);
            int rows = getContentResolver().update(uri, cv, null, null);
            if (rows > 0) {
              toast(R.string.rename_done);
              history();
              refreshRecentDownloads();
            } else {
              toast(R.string.rename_fail);
            }
          } catch (Exception e) {
            Log.e("Kadro", "Rename failed", e);
            toast(R.string.rename_fail);
          }
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  void localCopyToRingtone(Uri audioUri, String title) {
    new Thread(() -> {
      try {
        File outDir = getOutputDir(".mp3", false, true);
        String cleanName = uniqueLocalFileBaseName(outDir, safeLocalFileBaseName(title), "mp3") + ".mp3";
        File outFile = new File(outDir, cleanName);
        try (InputStream in = getContentResolver().openInputStream(audioUri);
             OutputStream out = new FileOutputStream(outFile)) {
          if (in == null) throw new IOException("Cannot read audio");
          byte[] buf = new byte[16384];
          int n;
          while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        registerYtdlFile(outFile, "mp3", "", true);
        runOnUiThread(() -> {
          if (isAlive()) { haptic(true); toast(R.string.ringtone_saved); refreshRecentDownloads(); }
        });
      } catch (Throwable e) {
        final String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        runOnUiThread(() -> {
          if (isAlive()) Toast.makeText(this, getString(R.string.local_convert_fail, msg), Toast.LENGTH_LONG).show();
        });
      }
    }).start();
  }

  void localConvertExtractMp3(Uri videoUri, String title, boolean asRingtone) {
    toast(R.string.local_convert_started);
    new Thread(() -> {
      File tmp = null;
      try {
        tmp = copyUriToTemp(videoUri, ".mp4");
        String base = safeLocalFileBaseName(title) + (asRingtone ? "_ringtone" : "");
        File outDir = getOutputDir(".mp3", p.getBoolean("gallery", false), asRingtone);
        base = uniqueLocalFileBaseName(outDir, base, "mp3");
        File outFile = new File(outDir, base + ".mp3");
        List<String> args = Arrays.asList(
            "-i", tmp.getAbsolutePath(),
            "-vn", "-acodec", "libmp3lame",
            "-b:a", mp3Bitrate + "k",
            outFile.getAbsolutePath());
        runLocalFfmpeg(args);
        registerYtdlFile(outFile, "mp3", "", true);
        runOnUiThread(() -> {
          if (!isAlive()) return;
          haptic(true);
          if (asRingtone) toast(R.string.ringtone_saved);
          else Toast.makeText(this, getString(R.string.local_convert_done, outFile.getName()), Toast.LENGTH_LONG).show();
          history();
          refreshRecentDownloads();
          refreshHomeStatsPill();
        });
      } catch (Throwable e) {
        final String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        runOnUiThread(() -> {
          if (isAlive()) Toast.makeText(this, getString(R.string.local_convert_fail, msg), Toast.LENGTH_LONG).show();
        });
      } finally {
        if (tmp != null) tmp.delete();
      }
    }).start();
  }

  void showLocalGifDialog(Uri videoUri, String title) {
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    int pad = (int) (20 * getResources().getDisplayMetrics().density);
    box.setPadding(pad, pad / 2, pad, 0);
    EditText startEt = new EditText(this);
    startEt.setHint(R.string.gif_dialog_start);
    startEt.setText("0:00");
    EditText durEt = new EditText(this);
    durEt.setHint(R.string.gif_dialog_dur);
    durEt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    durEt.setText("6");
    box.addView(startEt);
    box.addView(durEt);

    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.gif_dialog_title)
        .setView(box)
        .setPositiveButton(R.string.gif_dialog_create, (d, w) -> {
          int startSec = Math.max(0, TimeUtils.parseSeconds(startEt.getText().toString()));
          int durSec = 6;
          try { durSec = Integer.parseInt(durEt.getText().toString().trim()); } catch (Exception ignored) {}
          durSec = Math.max(1, Math.min(MAX_GIF_SECONDS, durSec));
          final int fStart = startSec, fDur = durSec;
          toast(R.string.local_convert_started);
          new Thread(() -> {
            File tmp = null;
            try {
              tmp = copyUriToTemp(videoUri, ".mp4");
              String base = safeLocalFileBaseName(title) + "_" + fStart + "s";
              File outDir = getOutputDir(".gif", true, false);
              base = uniqueLocalFileBaseName(outDir, base, "gif");
              File outFile = new File(outDir, base + ".gif");
              List<String> args = Arrays.asList(
                  "-ss", String.valueOf(fStart),
                  "-t", String.valueOf(fDur),
                  "-i", tmp.getAbsolutePath(),
                  "-filter_complex", "[0:v]fps=12,scale=480:-1:flags=lanczos,split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse[v]",
              "-map", "[v]", "-an",
                  outFile.getAbsolutePath());
              runLocalFfmpeg(args);
              registerYtdlFile(outFile, "gif", "", true);
              runOnUiThread(() -> {
                if (!isAlive()) return;
                haptic(true);
                toast(R.string.gif_saved);
                history();
                refreshRecentDownloads();
                refreshHomeStatsPill();
              });
            } catch (Throwable e) {
              final String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
              runOnUiThread(() -> {
                if (isAlive()) Toast.makeText(this, getString(R.string.local_convert_fail, msg), Toast.LENGTH_LONG).show();
              });
            } finally {
              if (tmp != null) tmp.delete();
            }
          }).start();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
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
            runOnUiThread(() -> {
              if (!isAlive() || !key.equals(thumbView.getTag())) return;
              ViewParent vp = thumbView.getParent();
              int depth = 0;
              while (vp instanceof View && depth++ < 6) {
                View v = (View) vp;
                TextView subTv = v.findViewById(R.id.row_subtitle);
                if (subTv != null) {
                  String cur = subTv.getText().toString();
                  String miss = getString(R.string.file_missing_badge);
                  if (!cur.contains(miss)) subTv.setText(cur + " • " + miss);
                  break;
                }
                vp = vp.getParent();
              }
            });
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
            } else {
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
              int w = bm.getWidth(), h = bm.getHeight();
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
              if (isAlive() && key.equals(thumbView.getTag())) {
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

  // ---- Navigation, Updates, Links, Helpers ----
  void check(int group, String tag) {
    View v = findViewById(group).findViewWithTag(tag);
    if (v != null) ((Checkable) v).setChecked(true);
  }

  void each(int group, View.OnClickListener l) {
    ViewGroup g = findViewById(group);
    for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setOnClickListener(l);
  }

  void vis(int id, boolean on) {
    View v = findViewById(id);
    if (v != null) v.setVisibility(on ? View.VISIBLE : View.GONE);
  }

  void toast(int text) {
    runOnUiThread(() -> { if (isAlive()) Toast.makeText(this, text, Toast.LENGTH_LONG).show(); });
  }

  String formatEta(long seconds) {
    if (seconds < 1) seconds = 1;
    if (seconds < 60) return getString(R.string.remaining, seconds);
    return getString(R.string.remaining_min, seconds / 60, seconds % 60);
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

  boolean waitForYtdlReady() {
    long deadline = SystemClock.elapsedRealtime() + 15000L;
    while (!ytdlInitDone && SystemClock.elapsedRealtime() < deadline) {
      try { Thread.sleep(200); } catch (InterruptedException ignored) { return false; }
    }
    return ytdlReady;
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
    String clean = MediaLinks.cleanUrl(url);
    List<String> list = loadRecentLinks();
    list.remove(clean);
    list.add(0, clean);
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
    if (list.isEmpty()) { toast(R.string.recent_links_empty); return; }
    String[] labels = new String[list.size()];
    for (int i = 0; i < list.size(); i++) {
      String u = list.get(i);
      labels[i] = MediaLinks.platform(u) + " • " + (u.length() > 48 ? u.substring(0, 48) + "…" : u);
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.recent_links)
        .setItems(labels, (d, which) -> {
          String chosen = list.get(which);
          link.setText(chosen);
          vis(R.id.clipboard_card, false);
          if (MediaLinks.isPlaylistUrl(chosen)) playlist(chosen);
          else { autoStartOnReady = false; showDownloadScreen(chosen); }
        })
        .setNeutralButton(R.string.recent_links_clear, (d, w) -> {
          p.edit().remove("link_history").apply();
          refreshLinkHistoryButton();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  void showHistorySortDialog() {
    String[] labels = {
        getString(R.string.sort_newest), getString(R.string.sort_oldest),
        getString(R.string.sort_largest), getString(R.string.sort_name)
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

  Uri getActiveCompletedUri() {
    if (activeDownloadId >= 0) {
      try {
        Uri u = getSystemService(DownloadManager.class).getUriForDownloadedFile(activeDownloadId);
        if (u != null) return u;
      } catch (Exception ignored) {}
    }
    if (lastYtdlFile != null && lastYtdlFile.exists()) {
      try { return FileProvider.getUriForFile(this, getPackageName() + ".files", lastYtdlFile); }
      catch (Exception ignored) {}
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
    return lastYtdlMime != null ? lastYtdlMime : "video/mp4";
  }

  void playCompletedFile() {
    Uri uri = getActiveCompletedUri();
    if (uri == null) { toast(R.string.later); return; }
    String mime = getActiveCompletedMime();
    if (mime != null && mime.startsWith("image/")) { openFile(uri, mime, false); return; }
    openInAppPlayer(uri, ((TextView) findViewById(R.id.download_name)).getText().toString());
  }

  void openCompletedFile(boolean inFiles) {
    Uri uri = getActiveCompletedUri();
    if (uri == null) { toast(R.string.later); return; }
    openFile(uri, getActiveCompletedMime(), inFiles);
  }

  void openFile(Uri uri, String mimeType, boolean inFiles) {
    String type = mimeType == null || mimeType.isEmpty() ? "application/octet-stream" : mimeType;
    Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    if (inFiles) {
      intent.setPackage(FILES_PACKAGE);
      try { startActivity(intent); return; } catch (ActivityNotFoundException ignored) { intent.setPackage(null); }
      try { startActivity(Intent.createChooser(intent, getString(R.string.open_in_files))); return; }
      catch (ActivityNotFoundException ignored) {}
    } else {
      try {
        if (intent.resolveActivity(getPackageManager()) == null) { toast(R.string.open_fail); return; }
        startActivity(intent);
        return;
      } catch (ActivityNotFoundException ignored) {}
    }
    if (isAlive()) toast(R.string.open_fail);
  }

  void shareCompletedFile() {
    Uri uri = getActiveCompletedUri();
    if (uri == null) { toast(R.string.later); return; }
    shareFile(uri, getActiveCompletedMime(), getString(R.string.download_title));
  }

  void shareFile(Uri uri, String mimeType, String title) {
    String type = mimeType == null || mimeType.isEmpty() ? "*/*" : mimeType;
    Intent intent = new Intent(Intent.ACTION_SEND).setType(type)
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    try { startActivity(Intent.createChooser(intent, title)); }
    catch (ActivityNotFoundException e) { toast(R.string.open_fail); }
  }

  void copyCaption() {
    String caption = "";
    if (pendingMedia != null) caption = pendingMedia.optString("desc", "");
    else if (pendingYtdlMeta != null) {
      caption = pendingYtdlMeta.optString("description", "");
      if (caption.isEmpty()) caption = pendingYtdlMeta.optString("title", "");
    }
    if (caption.isEmpty()) { toast(R.string.copy_caption_empty); return; }
    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Kadro caption", caption));
    toast(R.string.caption_copied);
  }

  void startNewLink() {
    pendingMedia = null;
    pendingVideoInfo = null;
    pendingYtdlMeta = null;
    pendingPreviewUrl = "";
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

  void capturePlayerSnapshot() {
    if (exoPlayer == null || currentPlayerUri == null) { toast(R.string.snapshot_failed); return; }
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
      if (frame == null) { toast(R.string.snapshot_failed); return; }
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
            if (os == null || !frame.compress(Bitmap.CompressFormat.JPEG, 92, os)) throw new IOException("Compress failed");
          }
        } else {
          File outDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Kadro");
          if (!outDir.exists()) outDir.mkdirs();
          File outFile = new File(outDir, name);
          try (FileOutputStream fos = new FileOutputStream(outFile)) {
            if (!frame.compress(Bitmap.CompressFormat.JPEG, 92, fos)) throw new IOException("Compress failed");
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

  // ---- Updates, Language, Chrome, Wizard, Crash Logger ----
  void checkAllUpdates() {
    View btn = findViewById(R.id.check);
    btn.setEnabled(false);
    toast(R.string.check_both_running);
    new Thread(() -> {
      boolean ytdlUpdated = false, ytdlOk = true;
      try {
        if (!ytdlReady) {
          YoutubeDL.getInstance().init(getApplicationContext());
          FFmpeg.getInstance().init(getApplicationContext());
          ytdlReady = true;
          ffmpegReady = true;
          ytdlInitDone = true;
        }
        YoutubeDL.UpdateStatus st = YoutubeDL.getInstance()
            .updateYoutubeDL(getApplicationContext(), YoutubeDL.UpdateChannel._STABLE);
        ytdlUpdated = (st == YoutubeDL.UpdateStatus.DONE);
        p.edit().putLong("engine_at", System.currentTimeMillis()).apply();
      } catch (Throwable e) {
        ytdlOk = false;
        Log.e("Kadro", "yt-dlp update failed", e);
      }
      boolean appUpdateFound = false, appCheckOk = true;
      String appLabel = "", appUrl = null;
      try (InputStream in = new URL("https://api.github.com/repos/" + REPO + "/releases/latest").openStream()) {
        JSONObject rj = new JSONObject(new Scanner(in, "UTF-8").useDelimiter("\\A").next());
        String tag = rj.optString("tag_name", "");
        String body = rj.optString("body", "");
        Matcher m = VERSION_CODE_PATTERN.matcher(body);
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
          PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
          long installedVersion = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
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
      final boolean fYtdlUpdated = ytdlUpdated, fYtdlOk = ytdlOk;
      final boolean fAppFound = appUpdateFound, fAppOk = appCheckOk;
      final String fAppLabel = appLabel, fAppUrl = appUrl;
      runOnUiThread(() -> {
        if (!isAlive()) return;
        btn.setEnabled(true);
        refreshDiagnostics();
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

  void showVersionHistoryDialog() {
    View btn = findViewById(R.id.version_history);
    if (btn != null) btn.setEnabled(false);
    toast(R.string.version_history_loading);
    new Thread(() -> {
      List<String> labels = new ArrayList<>(), apkUrls = new ArrayList<>(), pageUrls = new ArrayList<>();
      List<Long> codes = new ArrayList<>();
      long installedVersion = 0;
      try {
        PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
        installedVersion = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
      } catch (Exception ignored) {}
      String error = null;
      try (InputStream in = new URL("https://api.github.com/repos/" + REPO + "/releases?per_page=15").openStream()) {
        JSONArray arr = new JSONArray(new Scanner(in, "UTF-8").useDelimiter("\\A").next());
        for (int i = 0; i < arr.length(); i++) {
          JSONObject rel = arr.getJSONObject(i);
          String tag = rel.optString("tag_name", "");
          String htmlUrl = rel.optString("html_url", "https://github.com/" + REPO + "/releases");
          Matcher m = VERSION_CODE_PATTERN.matcher(rel.optString("body", ""));
          long code = -1;
          if (m.find()) { try { code = Long.parseLong(m.group(1)); } catch (Exception ignored) {} }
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
          String curMark = (code > 0 && code == installedVersion) ? (" (" + getString(R.string.version_current_tag) + ")") : "";
          labels.add(tag + curMark + datePart);
          apkUrls.add(apk);
          pageUrls.add(htmlUrl);
          codes.add(code);
        }
      } catch (Exception e) { error = e.getMessage(); }
      final String fError = error;
      final long fInstalled = installedVersion;
      runOnUiThread(() -> {
        if (!isAlive()) return;
        if (btn != null) btn.setEnabled(true);
        if (fError != null) { haptic(false); toast(R.string.version_history_fail); return; }
        if (labels.isEmpty()) { toast(R.string.version_history_empty); return; }
        new MaterialAlertDialogBuilder(this)
            .setTitle(R.string.version_history)
            .setItems(labels.toArray(new String[0]), (d, idx) -> {
              String apk = apkUrls.get(idx), page = pageUrls.get(idx);
              String msg = labels.get(idx) + (codes.get(idx) > 0 && codes.get(idx) < fInstalled
                  ? ("\n\n" + getString(R.string.version_downgrade_note)) : "");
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

  void updates(boolean manual) {
    new Thread(() -> {
      try (InputStream in = new URL("https://api.github.com/repos/" + REPO + "/releases/latest").openStream()) {
        JSONObject j = new JSONObject(new Scanner(in, "UTF-8").useDelimiter("\\A").next());
        String tag = j.optString("tag_name", "");
        Matcher m = VERSION_CODE_PATTERN.matcher(j.optString("body", ""));
        if (!m.find()) throw new IOException("release code not found");
        long remoteCode = Long.parseLong(m.group(1));
        String downloadUrl = null;
        JSONArray assets = j.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
          JSONObject asset = assets.getJSONObject(i);
          if ("Kadro.apk".equals(asset.getString("name"))) {
            downloadUrl = asset.getString("browser_download_url");
            break;
          }
        }
        if (downloadUrl == null || !downloadUrl.startsWith("https://github.com/" + REPO + "/")) {
          throw new IOException("APK asset not found");
        }
        PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
        long installedVersion = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
        if (remoteCode <= installedVersion) { if (manual) toast(R.string.latest); return; }
        final String url = downloadUrl;
        final String label = tag.isEmpty() ? ("code " + remoteCode) : tag;
        runOnUiThread(() -> {
          if (!isAlive()) return;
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
        if (Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING) == 0) throw new IOException("empty APK");
        runOnUiThread(() -> { if (isAlive()) openInstaller(f); });
      } catch (Exception e) {
        Log.e("Kadro", "Update download failed", e);
        toast(R.string.upfail);
      }
    }).start();
  }

  void openInstaller(File f) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
      pendingUpdate = f;
      startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
      return;
    }
    Uri u = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
    startActivity(new Intent(Intent.ACTION_VIEW)
        .setDataAndType(u, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
  }

  void startExtras(Bundle b) {
    if (b == null) pasteWanted = "pl.pobieracz.PASTE".equals(getIntent().getAction());
    List<String> need = new ArrayList<>();
    if (Build.VERSION.SDK_INT <= 29) need.add(android.Manifest.permission.WRITE_EXTERNAL_STORAGE);
    if (Build.VERSION.SDK_INT >= 33) need.add(android.Manifest.permission.POST_NOTIFICATIONS);
    need.removeIf(x -> checkSelfPermission(x) == PackageManager.PERMISSION_GRANTED);
    if (b == null && !need.isEmpty()) requestPermissions(need.toArray(new String[0]), 7);
    long now = System.currentTimeMillis();
    // Respect user's auto_updates preference!
    if (b == null && p.getBoolean("auto_updates", true)
        && now - p.getLong("engine_at", 0) > 7L * 24 * 3600 * 1000 && isOnWifi()) {
      new Thread(() -> {
        try {
          if (!waitForYtdlReady()) return;
          YoutubeDL.getInstance().updateYoutubeDL(getApplicationContext(), YoutubeDL.UpdateChannel._STABLE);
          p.edit().putLong("engine_at", now).apply();
        } catch (Throwable e) { Log.w("Kadro", "engine update", e); }
      }).start();
    }
  }

  void refreshLanguagePicker() {
    LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
    String tag = locales.isEmpty() ? getString(R.string.code) : locales.get(0).getLanguage();
    int selected = 0;
    for (int i = 0; i < LANGUAGE_TAGS.length; i++) if (LANGUAGE_TAGS[i].equals(tag)) { selected = i; break; }
    ((MaterialButton) findViewById(R.id.language_picker))
        .setText(getString(R.string.language_selected, LANGUAGE_LABELS[selected]));
  }

  void chooseLanguage() {
    LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
    String tag = locales.isEmpty() ? getString(R.string.code) : locales.get(0).getLanguage();
    int selected = 0;
    for (int i = 0; i < LANGUAGE_TAGS.length; i++) if (LANGUAGE_TAGS[i].equals(tag)) { selected = i; break; }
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
    int left = root.getPaddingLeft(), top = root.getPaddingTop(), right = root.getPaddingRight(), bottom = root.getPaddingBottom();
    ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
      androidx.core.graphics.Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
      view.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom);
      return windowInsets;
    });
    ViewCompat.requestApplyInsets(root);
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

  void showSettingsPage(int page, boolean animate) {
    ViewGroup content = findViewById(R.id.settings_content);
    View prefs = findViewById(R.id.prefs);
    TransitionManager.endTransitions(content);
    if (animate && prefs.getVisibility() == View.VISIBLE && step < 0) {
      TransitionManager.beginDelayedTransition(content, new MaterialFadeThrough());
    }
    boolean general = page == 0, appearance = page == 1, info = page == 2;
    vis(R.id.general_card, general);
    vis(R.id.c_autoclean, general);
    if (general) refreshAutoCleanInfo();
    for (int id : new int[]{R.id.c_theme, R.id.c_color, R.id.c_icon, R.id.c_lang}) vis(id, appearance);
    vis(R.id.c_about, info);
    if (info) refreshDiagnostics();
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

  void wizard() {
    ViewGroup root = findViewById(R.id.root);
    TransitionManager.endTransitions(root);
    if (uiReady && step >= 0) {
      TransitionManager.beginDelayedTransition(root, new MaterialSharedAxis(MaterialSharedAxis.X, true));
    }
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
      for (int id : new int[]{R.id.c_theme, R.id.c_color, R.id.c_icon}) vis(id, step == 2);
      vis(R.id.general_card, false);
      vis(R.id.c_autoclean, false);
      vis(R.id.c_about, false);
      ((Button) findViewById(R.id.done)).setText(step < 2 ? R.string.next : R.string.done);
    }
  }

  void show(int id) { show(id, uiReady); }

  void show(int id, boolean animate) {
    ViewGroup root = findViewById(R.id.root);
    TransitionManager.endTransitions(root);
    if (animate && uiReady && step < 0) {
      TransitionManager.beginDelayedTransition(root, new MaterialFadeThrough());
    }
    tab = id;
    hideKeyboard();
    if (step < 0) ensureChromeVisible();
    releasePlayer();
    findViewById(R.id.download_screen).setVisibility(View.GONE);
    findViewById(R.id.player_overlay).setVisibility(View.GONE);
    findViewById(R.id.hist).setVisibility(id == R.id.n_hist ? View.VISIBLE : View.GONE);
    if (id == R.id.n_hist) history();
    findViewById(R.id.home).setVisibility(id == R.id.n_home ? View.VISIBLE : View.GONE);
    if (id == R.id.n_home) {
      refreshRecentDownloads();
      refreshHomeStatsPill();
      checkClipboardBanner();
      renderQueuePanel();
    }
    findViewById(R.id.prefs).setVisibility(id == R.id.n_cfg ? View.VISIBLE : View.GONE);
    if (id == R.id.n_cfg && step < 0) {
      vis(R.id.welcome, false);
      vis(R.id.done, false);
      vis(R.id.settings_tabs, true);
      showSettingsPage(p.getInt("settings_tab", 0), false);
    }
  }

  void installCrashLogger() {
    final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
      try {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        String report = sw.toString();
        if (report.length() > 4000) report = report.substring(0, 4000);
        try (FileOutputStream fos = new FileOutputStream(new File(getFilesDir(), "last_crash.txt"))) {
          fos.write(report.getBytes("UTF-8"));
        }
      } catch (Throwable ignored) {}
      if (prev != null) prev.uncaughtException(t, e);
    });
  }

  void openGithubIssues() {
    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + REPO + "/issues"))); }
    catch (ActivityNotFoundException e) { toast(R.string.about_open_fail); }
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
}
