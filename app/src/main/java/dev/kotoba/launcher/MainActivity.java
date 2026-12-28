package dev.kotoba.launcher;

import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.content.pm.*;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.*;
import android.media.session.*;
import android.media.session.MediaController;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class MainActivity extends Activity {
  private SharedPreferences prefs;
  private static final String PIXEL_TYPEFACE = "pixelTypeface";
  private static final boolean DEFAULT_PIXEL_TYPEFACE = true;
  private Typeface uiTypeface, pixelTypeface;
  private boolean lookedForPixelTypeface;
  private OfflineDictionary dictionary;
  private SavedWords savedWords;
  private final java.util.concurrent.ThreadPoolExecutor io = IdleWorker.serial("Hikoboshi-storage");
  private final java.util.concurrent.ThreadPoolExecutor renshuuIo =
      IdleWorker.serial("Hikoboshi-renshuu", 3_000L);
  private boolean renshuuBusy;

  private final java.util.concurrent.ThreadPoolExecutor appIo = IdleWorker.serial("Hikoboshi-apps");
  private static final long SEARCH_DEBOUNCE_MS = 220L;
  private Runnable pendingSearch;
  private long pendingSearchDueAt;
  private volatile int searchGeneration;
  private CancellationSignal dictionarySearch;
  private boolean dictionaryWarm;
  private void closeIdleDictionary() {
    if (!dictionaryWarm || io.isShutdown()) return;
    dictionaryWarm = false;
    io.execute(dictionary::close);
  }
  private void keepDictionaryWarmFor(long millis) {
    handler.removeCallbacks(closeIdleDictionary);
    handler.postDelayed(closeIdleDictionary, millis);
  }
  private boolean appsLoaded, appReceiverRegistered, degraded;
  private boolean appCatalogVerified, appCatalogFailed;
  private boolean appCatalogUiDirty, invalidateAppLabelsOnResume;
  private final CatalogScanGate appScans = new CatalogScanGate();
  private static final long CATALOG_RECHECK_MS = 30_000L;
  private long catalogVerifiedAt = -CATALOG_RECHECK_MS;
  private static final String LOG_TAG = "KotobaStartup";
  private static final android.view.animation.Interpolator PAGE_SLIDE =
      new android.view.animation.PathInterpolator(.20f, .84f, .24f, 1f);
  private static final android.view.animation.Interpolator SEARCH_DROP =
      new android.view.animation.PathInterpolator(.18f, .75f, .30f, 1f);
  private static final String PLAYER_BETA = "now_playing_beta";
  private static final int REQUEST_BETA_MP3 = 21, REQUEST_BETA_FOLDER = 212, REQUEST_BETA_SCAN = 213;
  private static final int MAX_BETA_TRACKS = BetaAudioStore.MAX_TRACKS;
  private BetaAudioStore betaAudioStore;
  private Mp3Playlists betaPlaylists;
  private List<Integer> betaPlaybackOrder;
  private String betaPlaybackPlaylist, betaSelectedPlaylist;
  private List<BetaPlayerView.LibraryTrack> betaLibraryProjection = Collections.emptyList();
  private int betaLibraryProjectionRevision = -1;
  private final java.util.concurrent.ThreadPoolExecutor betaArtworkIo =
      IdleWorker.serial("Hikoboshi-mp3-thumbnails");
  private boolean betaCatalogReady, betaPlaylistWrite;
  private int betaLibraryViewRevision = -1;
  private final java.util.HashMap<Integer, CancellationSignal> betaArtPending = new java.util.HashMap<>();
  private static final class BetaTrack {
    final Uri uri;
    final String name, artist, album;
    final BetaPlayerView.LibraryTrack view;
    BetaTrack(Uri uri, String name) { this(uri, name, "", ""); }
    BetaTrack(Uri uri, String name, String artist, String album) {
      this.uri = uri; this.name = name; this.artist = artist; this.album = album;
      view = new BetaPlayerView.LibraryTrack(name, artist, album, null);
    }
  }
  private final ArrayList<BetaTrack> betaTracks = new ArrayList<>();
  private final java.util.concurrent.ThreadPoolExecutor betaPickerIo = IdleWorker.serial("Hikoboshi-mp3-picker");
  private CancellationSignal betaPickerSignal;
  private boolean betaDeviceScanRunning;
  private final BetaScanConsent betaScanConsent = new BetaScanConsent();
  private java.util.concurrent.Future<?> betaPickerJob;
  private int betaSelected = -1, betaPlayingIndex = -1, betaPickerGeneration;
  private boolean betaQueueArmed, betaOpenWanted, betaClosing;
  private boolean betaSwipeArmed, betaSwipeHiding, betaSwipeConsumed;
  private float betaSwipeX, betaSwipeY;
  private View betaSwipeOwner;
  private final int[] betaTouchLocation = new int[2];
  private MediaController betaExternal;
  private BetaPlayerView betaPlayerView;
  private FrameLayout betaLayer;
  private View betaUnderlay;
  private int betaUnderlayAccessibility;
  private android.animation.ValueAnimator betaTransition;
  private boolean betaEntering;
  private final PlayerVolumeKeys playerVolumeKeys = new PlayerVolumeKeys();
  private Object playerVolumeOwner;
  private PlayerVolumeMeter playerVolumeMeter;
  private final BetaMp3PlaybackService.Listener betaSessionListener = new BetaMp3PlaybackService.Listener() {
    @Override public void onSessionChanged(MediaSession.Token token) {
      localWaveSamples = null;
      localWaveState = LiveWaveformCapture.IDLE;
      if (active && betaEnabled()) betaMediaChanged();
    }
    @Override public void onWaveform(int state, float[] samples) {
      onLocalWaveFrame(state, samples);
    }
    @Override public void onError(String message) {
      if (active && betaEnabled()) {
        betaQueueArmed = betaSelected >= 0;
        updateBetaTrack(seek == null ? 0 : seek.getProgress(), duration());
        toast(message);
      }
    }
    @Override public void onCompleted() {
      int next = adjacentBetaTrack(1);
      if (active && betaEnabled() && next >= 0) playBetaTrack(next);
    }
  };
  private static final String LAST_MEDIA_PACKAGE = "last_observed_media_package";
  private String query = "", renderedPage = "";
  private boolean renderedPlayer, focusSearch;
  private String lastHomePermissionState;
  private TextView dailyLabel;
  private TextView dailySavedMark;
  private static final String TRAIN_STATIC = "trainStatic";
  private boolean trainExpress;
  private ShinkansenView dailyTrain;
  private View dailyTrainCard;
  private LauncherDialog trainStationDialog;
  private ScrollView trainStationDepartures;
  private boolean stationRestorePending;
  private Lexicon.Word dailyWord;
  private DailyWordRotation dailyRotation;
  private long dailyWordDay = Long.MIN_VALUE;
  private View dailyCard;
  private View dailyWordContent;
  private DailyLookup dailyLookup;
  private boolean dailyDictionaryResolved, dailyDictionaryFailed;
  private static final int DAILY_RECENT_LIMIT = 16;
  private final ArrayDeque<String> dailyRecent = new ArrayDeque<>();
  private long renderedMinute = Long.MIN_VALUE;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final Runnable closeIdleDictionary = this::closeIdleDictionary;
  private final Runnable releaseIdleSounds = this::releaseUiSounds;
  private final Runnable practiceRollover = this::syncPracticeFlame;
  private volatile boolean screenInteractive = true;
  private boolean screenReceiverRegistered;
  private final BroadcastReceiver screenPower = new BroadcastReceiver() {
    @Override public void onReceive(Context context, Intent intent) {
      if (!active) return;
      String action = intent.getAction();
      if (Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
        syncPracticeFlame();
        recheckVisibleClock();
        return;
      }
      if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0);
        int percent = level >= 0 && scale > 0 ? (int) (100L * level / scale) : -1;
        boolean charging = BatteryChargeBadge.charging(intent.getIntExtra(
            BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN),
            BatteryManager.BATTERY_STATUS_CHARGING);
        boolean changed = charging != cachedCharging;
        cachedCharging = charging;
        if (percent != cachedBattery || changed) {
          batteryIndicatorDirty = true;
          connectionIndicators.schedule();
        }
        return;
      }
      boolean next = Intent.ACTION_SCREEN_ON.equals(intent.getAction());
      if (next == screenInteractive) return;
      screenInteractive = next;
      updateForegroundLease++;
      if (next) {
        if (updateRowsDirty) refreshUpdateSettings();
        restoreVerifiedUpdate();
        scheduleAppUpdateCheck();
      } else handler.removeCallbacks(updateOnOpen);
      if (!next) {
        invalidateBetaDeviceScan();
        fastUntil = 0;
        hidePlayerVolume();
        if (searchKanaEditor != null) hideSearchKana();
      }
      syncDisplayRefresh();
      updateAmbientMotion();
      handler.removeCallbacks(tick);
      syncPracticeFlame();
      if (next) {
        if (minuteTickNeeded()) handler.post(tick);
        if (weatherRetryOnWake) {
          weatherRetryOnWake = false;
          if (active) updateHomeWeather();
        }
        refreshVisibleDaily();
        resumePendingSearch();
        resumeSavedWordsFilter();
        updateMedia();
        if (active && mediaProbeDeferred) queueMediaConnectionProbe(mediaProbeDelayMs);
        refreshDeviceIndicatorsNow();
        watchHeadphoneStatus();
        maybeShowBackupPreview();
        scheduleReleaseNotes();
      } else {
        handler.removeCallbacks(releaseNotesCheck);
        handler.removeCallbacks(searchGestureTipCheck);
        suspendPendingSearch();
        suspendSavedWordsFilter();
        discardWaveConsent();
        stopLiveWave();
        clearLocalWaveform();
        cancelDailyLookup();
        connectionIndicators.cancel();
        stopHeadphoneStatus();
        cancelMediaProgressWork();
        handler.removeCallbacks(refreshMediaDock);
        if (handler.hasCallbacks(refreshMediaSession)) {
          handler.removeCallbacks(refreshMediaSession);
          mediaProbeDeferred = true;
        }
      }
    }
  };
  private long fastUntil;
  private boolean fastExpiryPending, fastRequested;
  private final Runnable fastExpiry = () -> {
    fastExpiryPending = false;
    syncDisplayRefresh();
  };
  private final ExamineTouch examineTouch = new ExamineTouch(handler);
  private boolean releaseNotesChecked;
  private SharedPreferences firstOpenPrefs;
  private boolean firstOpenPending;
  private LauncherDialog firstOpenDialog;
  private Runnable refreshFirstOpenActions;
  private final Runnable releaseNotesCheck = this::showReleaseNotesIfNeeded;
  private final Runnable searchGestureTipCheck = this::showSearchGestureTip;
  // Only used to avoid rebuilding the page for a scheduled theme change mid-gesture.
  private boolean touchInProgress;
  private LinearLayout root, workspace, body, dock, navigation, mediaText;
  private FrameLayout editorOverlayHost;
  private View shortcutUndoNotice;
  private FavoriteUndo pendingShortcutUndo;
  private String shortcutUndoLabel;
  private long shortcutUndoUntil;
  private boolean announceShortcutUndo;
  private final Runnable expireShortcutUndo = this::clearShortcutUndo;
  private ScrollView scroll;
  private KanaRail kanaRail;
  private final Map<String, View> kanaAnchors = new LinkedHashMap<>();
  private TextView date, weekday, season, dayPart, mediaTitle, mediaSub, practiceFlame;
  private GreetingTickerView greet;
  private SegmentClockView clock;
  private TextView notchWifi, notchBattery, notchHeadphones;
  private AudioManager statusAudioManager;
  private AudioDeviceCallback statusAudioCallback;
  private final android.util.SparseIntArray headphoneOutputs = new android.util.SparseIntArray();
  private int headphoneConnection; // 0 none, 1 headset, 2 Bluetooth audio without device subtype.
  private long displayedWeekday = Long.MIN_VALUE;
  private boolean compactStatusWeekday;
  private static final String[] WEEKDAY_READINGS = {
      "げつようび", "かようび", "すいようび", "もくようび", "きんようび", "どようび", "にちようび"
  };
  private TextView weatherMarker, localWeather, tokyoWeather;
  private final java.util.concurrent.ThreadPoolExecutor weatherIo = IdleWorker.serial("Hikoboshi-weather");
  private boolean weatherInFlight, weatherRetryOnWake;
  // Only this eligibility bit and screenInteractive are read by the worker.
  private volatile boolean weatherForeground;
  private final EnumMap<HomeWeather.City, Long> weatherAttempts = new EnumMap<>(HomeWeather.City.class);
  private ConnectivityManager statusNetworkManager;
  private ConnectivityManager.NetworkCallback statusNetworkCallback;
  private final DefaultNetworkState<Network> weatherNetwork = new DefaultNetworkState<>();
  private final ConnectionIndicatorRefresh connectionIndicators = new ConnectionIndicatorRefresh(
      this::deviceIndicatorsCanRefresh, this::updateDeviceIndicators,
      new ConnectionIndicatorRefresh.Queue() {
        @Override public boolean postDelayed(Runnable action, long millis) {
          return handler.postDelayed(action, millis);
        }

        @Override public void remove(Runnable action) {
          handler.removeCallbacks(action);
        }
      });
  private ConnectivityManager.NetworkCallback newStatusNetworkCallback() {
    return new ConnectivityManager.NetworkCallback() {
      @Override public void onAvailable(Network network) {
        // Keep the existing weather cadence. A new network may still be unvalidated.
        if (statusNetworkCallback == this) weatherNetwork.available(network);
      }

      @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
        if (statusNetworkCallback == this) dirtyWifiIndicator();
      }

      @Override public void onLost(Network network) {
        if (statusNetworkCallback != this) return;
        weatherNetwork.lost(network);
        dirtyWifiIndicator();
      }
    };
  }
  private HandheldBatteryDrawable notchBatteryIcon;
  private boolean batteryIndicatorDirty = true, wifiIndicatorDirty = true;
  private int cachedBattery = -1, cachedWifiBars = WifiBadgeSignal.UNKNOWN;
  private TextView wifiRenderedFor, batteryRenderedFor;
  private int displayedBattery = -1, displayedWifiBars = WifiBadgeSignal.UNKNOWN;
  private boolean displayedBattery80Mode, cachedCharging, displayedCharging;
  private static final String MEDIA_WAVE = "mediaWave";
  private static final String MEDIA_LIVE_WAVE = "mediaLiveWave";
  // Projection consent and sample data live in memory for one foreground session only.
  private String waveConsentPackage = "", waveSessionPackage = "";
  private Intent waveApprovedConsent;
  private final Runnable expireWaveApproval = this::discardWaveConsent;
  private int liveWaveState = LiveWaveformCapture.IDLE;
  private int localWaveState = LiveWaveformCapture.IDLE;
  private boolean waveSamplingEnabled;
  private float[] liveWaveSamples;
  private float[] localWaveSamples;
  private TextView waveStatusLine;
  private static final String MEDIA_VISUALIZER = "mediaVisualizer";
  private static final String MEDIA_PIXEL_ART = "mediaPixelArt";
  private final java.util.concurrent.ThreadPoolExecutor coverIo = IdleWorker.serial("Hikoboshi-cover");
  private java.util.concurrent.Future<?> coverJob;
  private Bitmap pixelSource, pixelCover;
  private int coverGeneration, playerCoverGeneration;
  private java.util.concurrent.Future<?> playerCoverJob;
  private Bitmap playerCoverSource, playerPixelCover;
  private WaveSeekBar seek;
  private String page = "home", previous = "home";
  private boolean active, expanding, editing, searchOpen, seeking;
  private float downX, downY;
  private View searchPullWorkspace;
  private ScrollView searchSwipeTarget;
  private boolean searchSwipeFromHeader;
  private String swipeStartPage;
  private View swipeWorkspace, swipePreview;
  private boolean animateSwipePreview;
  private float swipeGrabAt, swipeGrabOffset;
  private boolean swipeGrabbedTransition;
  private final android.util.SparseArray<AppIconPalette.Face> appKeyPalette = new android.util.SparseArray<>();
  private final android.util.SparseIntArray appKeyHalos = new android.util.SparseIntArray();
  private MainPageSwipe.Axis swipeAxis = MainPageSwipe.Axis.UNDECIDED;
  private boolean swallowSectionGesture;
  private int bg, fg, muted, hi, lo, edge, well, accent;
  private int salt, favoritePage;
  private final FavoritesShine favoritesShine = new FavoritesShine();
  private LinearLayout favoriteSlot;
  private LinearLayout favoriteTiles;
  private ViewTreeObserver.OnPreDrawListener favoritePreDraw;
  private int favoriteHeight, favoriteWidth;
  private boolean compactFavorites, landscapeFavorites;
  private String lastGreeting = "";
  private ZonedDateTime lastTime;
  private final java.util.concurrent.ThreadPoolExecutor soundIo = IdleWorker.serial("Hikoboshi-audio", 2_000L);
  private final UiSoundLane uiAudio = new UiSoundLane(this::dispatchUiAudio,
      () -> new UiSounds(this, this::dispatchUiAudio),
      failure -> android.util.Log.w(LOG_TAG, "Sound effects unavailable", failure));
  private final ActionFeedback pressFeedback = new ActionFeedback();
  private static final String LAUNCHER_HAPTICS = "launcherHaptics";
  private static final String HAPTIC_STRENGTH = "hapticStrength";
  private LauncherHaptics launcherHaptics;
  private String pendingHaptic;
  private final Runnable flushHaptic = () -> {
    String cue = pendingHaptic;
    pendingHaptic = null;
    if (cue == null || !this.active || !flag(LAUNCHER_HAPTICS, false)) return;
    if (launcherHaptics == null) launcherHaptics = new LauncherHaptics(this);
    if (!launcherHaptics.play(cue, integer(HAPTIC_STRENGTH, 1)) && cue.equals("preview"))
      toast("この端末では振動を使えません。Vibration is unavailable on this device.");
  };
  // Published entries are no longer mutated; workers can compare against the captured list.
  private List<AppEntry> apps = Collections.emptyList();
  private DrawerCatalogProjection drawerApps = DrawerCatalogProjection.empty();
  private ExactAppSearchIndex<AppEntry> exactApps = buildExactAppSearchIndex(Collections.emptyList());

  private static ExactAppSearchIndex<AppEntry> buildExactAppSearchIndex(List<AppEntry> catalog) {
    return new ExactAppSearchIndex<>(catalog, app -> app.exactLabel, app -> app.exactEnglish);
  }
  private final Map<String, String> appJa = new HashMap<>(),
      appEn = new HashMap<>();
  private android.icu.text.Transliterator latinize;
  private MediaSessionManager mediaManager;
  private Boolean mediaAccessGranted;
  private boolean mediaSessionSnapshot, mediaSessionUnavailable;
  private MediaController controller;
  private MediaController.Callback mediaCallback;
  private MediaMetadata mediaMetadata;
  private PlaybackState playbackState;
  private FrameLayout mediaAlbum;
  private LinearLayout mediaBar;
  private ImageView mediaArt, expandedArt;
  private MiniEqualizer mediaEqualizer;
  private TextView mediaGlyph, expandedGlyph, expandedTitle, expandedArtist;
  private ImageButton prevButton, playButton, nextButton;
  private boolean listeningToMedia;
  private static final long[] MEDIA_RETRY_DELAYS_MS = {350L, 900L, 1800L};
  private int mediaRetryAttempt;
  private boolean mediaProbeDeferred;
  private long mediaProbeDelayMs;
  private final Runnable refreshMediaSession = this::refreshMediaConnection;
  private long updatedMinute = -1;
  private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener =
      this::useSessions;
  private final Runnable refreshMediaDock = this::updateMedia;

  private void queueMediaDockUpdate() {
    if (!screenInteractive || handler.hasCallbacks(refreshMediaDock)) return;
    cancelMediaProgressWork();
    handler.post(refreshMediaDock);
  }

  private boolean mediaPositionRefreshPending;
  private final Runnable mediaPositionRefresh = () -> {
    mediaPositionRefreshPending = false;
    updateProgress();
  };

  private void queueMediaPositionUpdate() {
    // A pending position or metadata/control refresh reads the latest supplied snapshot.
    if (!screenInteractive || mediaPositionRefreshPending
        || handler.hasCallbacks(refreshMediaDock)) return;
    handler.removeCallbacks(mediaProgress);
    mediaPositionRefreshPending = handler.post(mediaPositionRefresh);
  }

  private void cancelMediaProgressWork() {
    handler.removeCallbacks(mediaProgress);
    if (!mediaPositionRefreshPending) return;
    handler.removeCallbacks(mediaPositionRefresh);
    mediaPositionRefreshPending = false;
  }

  private final Runnable mediaProgress = this::updateProgress;
  private final String[] themes = {"青灰", "墨", "深緑", "砂色"},
      themeRead = {"せいかい", "すみ", "しんりょく", "すないろ"};
  private static final int[] COLOR_ID = {
    0xffa6cce5, 0xffb8d2b2, 0xffe1c58f, 0xffc9b5df, 0xffd9aeb7
  };

  private static final class AppEntry {
    String label, kana, glyph, pkg, customReading, iconOverride, katakanaGlyph;
    String gameGlyph = "";
    String drawerGlyph = "", drawerEnglishGuide = "";
    String displayReading = "";
    String searchableReading = "";
    String originalName;
    final String searchableLabel, searchableEnglish;
    final String exactLabel, exactEnglish;
    ComponentName component;

    AppEntry(String a, String b, String c, ComponentName d) {
      label = a;
      originalName = a;
      kana = b;
      searchableLabel = OfflineDictionary.normalize(a);
      searchableEnglish = OfflineDictionary.normalize(b);
      exactLabel = AppSearchOrder.labelKey(a);
      exactEnglish = AppSearchOrder.labelKey(b);
      glyph = c;
      component = d;
      pkg = d.getPackageName();
    }
  }

  private final Runnable tick =
      new Runnable() {
        public void run() {
          if (!minuteTickNeeded()) return;
          if (timeAppearanceNeedsRefresh()) render();
          else updateClock();
          syncMinuteTick();
        }
      };

  private boolean minuteTickNeeded() {
    return MinuteTickPolicy.needed(active, screenInteractive, degraded, date != null || weekday != null,
        active && screenInteractive && !degraded && date == null && weekday == null
            ? get("mode", AppearanceMode.DEFAULT) : null);
  }

  private void syncMinuteTick() {
    if (!minuteTickNeeded()) handler.removeCallbacks(tick);
    else if (!handler.hasCallbacks(tick)) {
      long delay = date != null ? MinuteTickPolicy.nextDelayMs(System.currentTimeMillis())
          : statusClockDelay();
      handler.postDelayed(tick, delay);
    }
  }

  private long statusClockDelay() {
    ZonedDateTime selected = now();
    long delay = weekday != null ? MinuteTickPolicy.nextDayDelayMs(selected) : Long.MAX_VALUE;
    if (AppearanceMode.DAY_NIGHT.equals(get("mode", AppearanceMode.DEFAULT)))
      delay = Math.min(delay, MinuteTickPolicy.nextAppearanceDelayMs(selected, lightNavigation));
    return delay;
  }

  private void recheckVisibleClock() {
    handler.removeCallbacks(tick);
    if (minuteTickNeeded()) handler.post(tick);
  }

  private final BroadcastReceiver appChange =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
          if (!degraded && active) reloadApps(true);
          else invalidateAppLabelsOnResume = true;
        }
      };

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = getSharedPreferences("kotoba", MODE_PRIVATE);
    updateTrack = UpdatePolicy.Track.fromPreference(updatePrefs().getString("track", null));
    optionalStartup("First-open permissions", this::initializeFirstOpenSetup);
    if (AppearanceMode.isLegacyOled(get("mode", AppearanceMode.DEFAULT))) {
      prefs.edit().putString("mode", AppearanceMode.DARK)
          .putBoolean(AppearanceMode.OLED_PREF, true).apply();
    }
    dictionary = new OfflineDictionary(this);
    savedWords = new SavedWords(prefs);
    if (b != null) {
      page = b.getString("page", "home");
      if (page.equals("story") || page.equals("book")) page = "library";
      query = b.getString("query", "");
      dailyWordDay = b.getLong("dailyWordDay", Long.MIN_VALUE);
      dailyOffset = b.getInt("dailyOffset", 0);
      editing = b.getBoolean("editing");
      awaitingRestorePicker = b.getBoolean("awaitingRestorePicker");
      String interruptedBackupSource = b.getString("backupBeforeRestoreSource");
      if (interruptedBackupSource != null) {
        backupBeforeRestoreSource = Uri.parse(interruptedBackupSource);
        backupBeforeRestoreGeneration = b.getBoolean("resumePreviewAfterBackup", true)
            ? backupPreviewGate.generation() : -1L;
      }
      int topic = b.getInt("settingsTopic", -1);
      if (page.equals("settings") && topic >= 0 && topic < SETTING_TOPICS.length) {
        settingsTopic = topic;
        settingsOverviewScroll = Math.max(0, b.getInt("settingsOverviewScroll", 0));
      }
    }
    Intent entry = getIntent();
    if (entry != null && Intent.ACTION_SEND.equals(entry.getAction())) {
      setIntent(new Intent(Intent.ACTION_MAIN));
      if (b == null) {
        acceptSharedReaderInput(incomingReaderText(entry));
        if (!sharedReaderText.isEmpty()) page = "reader";
      }
    }
    optionalStartup("Window options", () -> {
      Window w = getWindow();
      w.setStatusBarColor(Color.TRANSPARENT);
      w.setNavigationBarColor(Color.TRANSPARENT);
      WindowManager.LayoutParams attributes = w.getAttributes();
      attributes.layoutInDisplayCutoutMode =
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
      w.setAttributes(attributes);
      if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
      setVolumeControlStream(AudioManager.STREAM_MUSIC);
      w.setStatusBarContrastEnforced(false);
      w.setNavigationBarContrastEnforced(false);
      getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    });
    optionalStartup("Package listener", () -> {
      IntentFilter f = new IntentFilter();
      f.addAction(Intent.ACTION_PACKAGE_ADDED);
      f.addAction(Intent.ACTION_PACKAGE_REMOVED);
      f.addAction(Intent.ACTION_PACKAGE_CHANGED);
      f.addDataScheme("package");
      if (Build.VERSION.SDK_INT >= 33) registerReceiver(appChange, f, Context.RECEIVER_NOT_EXPORTED);
      else registerReceiver(appChange, f);
      appReceiverRegistered = true;
    });
    // Paint Home before reading other APKs, making audio tracks, or talking to optional services.
    render();
    rememberRenderedConfiguration();
    if (b != null) restoreStationAfterRecreation(b.getInt("stationScroll", -1));
  }

  private void restoreStationAfterRecreation(int offset) {
    if (offset < 0 || degraded || !page.equals("home") || editing || root == null) return;
    stationRestorePending = true;
    View decor = getWindow().getDecorView();
    ViewTreeObserver observer = decor.getViewTreeObserver();
    observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override public boolean onPreDraw() {
        (observer.isAlive() ? observer : decor.getViewTreeObserver())
            .removeOnPreDrawListener(this);
        if (!stationRestorePending) return true;
        stationRestorePending = false;
        if (!isFinishing() && !isDestroyed() && page.equals("home") && !editing && !expanding
            && dailyTrainCard != null && dailyTrain != null && dailyTrainCard.isAttachedToWindow()
            && !LauncherDialog.isShowing(MainActivity.this)) {
          showTrainStation(dailyTrainCard, dailyTrain, offset);
        }
        return true;
      }
    });
  }

  private void optionalStartup(String area, Runnable action) {
    try {
      action.run();
    } catch (RuntimeException | LinkageError failure) {
      android.util.Log.w(LOG_TAG, area + " unavailable", failure);
    }
  }

  private void showStartupRecovery(Throwable failure) {
    degraded = true;
    android.util.Log.e(LOG_TAG, "Home render failed", failure);
    LinearLayout panel = col();
    panel.setPadding(dp(24), dp(30), dp(24), dp(24));
    panel.setBackgroundColor(0xff24303a);
    panel.addView(text("彦星", 30, Color.WHITE), lp(-1, -2));
    gap(panel, 16);
    panel.addView(text("Hikoboshi couldn’t finish opening. Your data has not been deleted.", 17,
        Color.WHITE), lp(-1, -2));
    gap(panel, 12);
    panel.addView(text("Startup: " + failure.getClass().getSimpleName(), 13, 0xffbfd1df), lp(-1, -2));
    Button backup = new Button(this);
    backup.setText("バックアップを保存 · Save a backup");
    backup.setOnClickListener(v -> backupFile(false));
    panel.addView(backup, lp(-1, -2));
    Button homeSettings = new Button(this);
    homeSettings.setText("ホームアプリ · Android Home settings");
    homeSettings.setOnClickListener(v -> optionalStartup("Android Home settings",
        () -> startActivity(new Intent(Settings.ACTION_HOME_SETTINGS))));
    panel.addView(homeSettings, lp(-1, -2));
    ScrollView recovery = new ScrollView(this);
    recovery.addView(panel);
    attachInsets(recovery, null);
    setContentView(recovery);
    recovery.requestApplyInsets();
  }

  @Override
  protected void onResume() {
    super.onResume();
    handler.removeCallbacks(releaseIdleSounds);
    // Passive surfaces retain the shorter lease scheduled on pause; lookups still
    // renew their own lease when the user actually searches.
    if (dictionaryWarm && DictionaryWarmLease.renewOnResume(page, expanding))
      keepDictionaryWarmFor(30_000L);
    active = true;
    if (degraded) return;
    if (betaEnabled()) {
      BetaMp3PlaybackService.setListener(betaSessionListener);
      betaMediaChanged();
    }
    optionalStartup("Screen power status", () -> {
      PowerManager power = getSystemService(PowerManager.class);
      screenInteractive = power == null || power.isInteractive();
      if (screenReceiverRegistered) return;
      IntentFilter screen = new IntentFilter(Intent.ACTION_SCREEN_ON);
      screen.addAction(Intent.ACTION_SCREEN_OFF);
      screen.addAction(Intent.ACTION_BATTERY_CHANGED);
      screen.addAction(Intent.ACTION_TIME_CHANGED);
      screen.addAction(Intent.ACTION_TIMEZONE_CHANGED);
      if (Build.VERSION.SDK_INT >= 33)
        registerReceiver(screenPower, screen, Context.RECEIVER_NOT_EXPORTED);
      else registerReceiver(screenPower, screen);
      screenReceiverRegistered = true;
    });
    updateAmbientMotion();
    applySystemBars();
    syncDisplayRefresh();
    optionalStartup("Watch connection status", () -> {
      if (statusNetworkManager == null) {
        ConnectivityManager manager = getSystemService(ConnectivityManager.class);
        if (manager != null) {
          ConnectivityManager.NetworkCallback callback = newStatusNetworkCallback();
          manager.registerDefaultNetworkCallback(callback, handler);
          statusNetworkCallback = callback;
          statusNetworkManager = manager;
        }
      }
    });
    refreshDeviceIndicatorsNow();
    watchHeadphoneStatus();
    weatherForeground = true;
    if (screenInteractive) weatherRetryOnWake = false;
    updateHomeWeather();
    renderAppCatalogIfNeeded();
    // The receiver covers package changes. A periodic reconciliation still catches
    // launcher-visibility changes that don't arrive as package broadcasts.
    if (invalidateAppLabelsOnResume || !appReceiverRegistered || !appCatalogVerified
        || SystemClock.elapsedRealtime() - catalogVerifiedAt >= CATALOG_RECHECK_MS)
      reloadApps(invalidateAppLabelsOnResume);
    invalidateAppLabelsOnResume = false;
    if (page.equals("settings") && (settingsTopic == 4 || settingsTopic == 5))
      optionalStartup("Permission status", () -> {
        if (!permissionState().equals(lastHomePermissionState)) render();
      });
    // Sound initializes on demand. A paused Home never starts a media listener.
    mediaAccessGranted = null;
    mediaSessionSnapshot = false;
    mediaSessionUnavailable = false;
    updateMedia();
    cancelMediaConnectionRetry();
    if (root != null) queueMediaConnectionProbe(180L);
    handler.removeCallbacks(tick);
    if (minuteTickNeeded()) handler.post(tick);
    syncPracticeFlame();
    refreshVisibleDaily();
    resumePendingSearch();
    resumeSavedWordsFilter();
    scheduleReleaseNotes();
    updateForeground = true;
    updateForegroundLease++;
    if (updateRowsDirty) refreshUpdateSettings();
    scheduleUpdateCacheCleanup();
    restoreVerifiedUpdate();
    scheduleAppUpdateCheck();
    maybeShowBackupPreview();
    if (screenInteractive) maybeStartBetaDeviceScan();
    else invalidateBetaDeviceScan();
  }

  @Override
  protected void onPause() {
    hidePlayerVolume();
    weatherForeground = false;
    active = false;
    // The permission sheet can temporarily pause the Activity; never start work during it.
    if (betaDeviceScanRunning) cancelBetaPicker();
    hideSearchKana();
    suspendPendingSearch();
    suspendSavedWordsFilter();
    stopHeadphoneStatus();
    if (betaEnabled()) BetaMp3PlaybackService.setListener(null);
    betaExternal = null;
    // A pending OS consent flow may return on resume; an already-granted token
    // may not sit unused through a separate trip out of the launcher.
    if (waveApprovedConsent != null) discardWaveConsent();
    stopLiveWave();
    clearLocalWaveform();
    if (favoriteGripOwner != null) favoriteGripOwner.clear();
    favoriteGripOwner = null;
    cancelDailyLookup();
    updateForeground = false;
    updateForegroundLease++;
    handler.removeCallbacks(updateOnOpen);
    // Results cannot be presented while paused. Clear only a pending search,
    // so returning to the Reader keeps any completed highlight in place.
    if (readerLookup != null) clearReaderExamine();
    if (screenReceiverRegistered) {
      screenReceiverRegistered = false;
      optionalStartup("Stop watching screen power", () -> unregisterReceiver(screenPower));
    }
    fastUntil = 0;
    syncDisplayRefresh();
    handler.removeCallbacks(releaseNotesCheck);
    handler.removeCallbacks(searchGestureTipCheck);
    examineTouch.cancel();
    cancelLauncherHaptics();
    touchInProgress = false;
    seeking = false;
    updateAmbientMotion();
    connectionIndicators.cancel();
    ConnectivityManager manager = statusNetworkManager;
    ConnectivityManager.NetworkCallback callback = statusNetworkCallback;
    statusNetworkManager = null;
    statusNetworkCallback = null;
    weatherNetwork.reset();
    if (manager != null && callback != null) optionalStartup("Stop watching connection status",
        () -> manager.unregisterNetworkCallback(callback));
    handler.removeCallbacks(tick);
    handler.removeCallbacks(practiceRollover);
    cancelMediaProgressWork();
    handler.removeCallbacks(refreshMediaDock);
    cancelMediaConnectionRetry();
    stopMediaListening();
    optionalStartup("Disconnect media", () -> changeController(null));
    super.onPause();
  }

  @Override
  protected void onStart() {
    super.onStart();
    if (savedWords != null) savedWords.retainIdentities(true);
  }

  @Override
  public void onTrimMemory(int level) {
    super.onTrimMemory(level);
    if (savedWords != null) savedWords.clearIdentityCache();
  }

  @Override
  protected void onStop() {
    // A full departure can miss SCREEN_OFF while the receiver is unregistered.
    // Don't let its pending permission result start a scan on a later visit.
    invalidateBetaDeviceScan();
    if (savedWords != null) savedWords.retainIdentities(false);
    // Detached/hidden views should not keep originals (which can be many MiB) alive.
    releaseMediaArtwork();
    ShinkansenView.releaseCachedArtwork();
    if (dailyTrain != null) dailyTrain.releaseWeatherArtwork();
    // The drawer projection holds only primitive catalog indices, not views or resource tables.
    // Grace periods preserve rapid app switches and let the launch cue finish.
    if (dictionaryWarm) keepDictionaryWarmFor(5_000L);
    if (uiAudio.requested()) {
      handler.removeCallbacks(releaseIdleSounds);
      handler.postDelayed(releaseIdleSounds, 15_000L);
    }
    super.onStop();
  }

  @Override
  protected void onDestroy() {
    ++yomuEpoch;
    ++yomuShelfGeneration;
    ++memoFeedGeneration;
    betaOpenWanted = false;
    cancelBetaPicker();
    if (!betaPickerIo.isShutdown()) betaPickerIo.execute(() -> {
      if (betaAudioStore != null) betaAudioStore.close();
    });
    betaPickerIo.shutdown();
    removeBetaLayer();
    betaArtworkIo.shutdownNow();
    discardWaveConsent();
    stopLiveWave();
    cancelPendingSearch();
    clearSavedWordsFilter(pendingSavedWordsFilter);
    cancelDailyLookup();
    cancelMediaConnectionRetry();
    releaseMediaArtwork();
    retireFavoriteSlot();
    handler.removeCallbacksAndMessages(null);
    if (appReceiverRegistered) optionalStartup("Unregister app listener", () -> unregisterReceiver(appChange));
    releaseUiSounds();
    soundIo.shutdown(); // Let the queued worker-owned release finish.
    appIo.shutdownNow();
    coverIo.shutdownNow();
    weatherIo.shutdownNow();
    updateIo.shutdownNow();
    renshuuIo.shutdownNow();
    io.execute(dictionary::close);
    io.shutdown();
    super.onDestroy();
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    out.putString("page", page.equals("reader") ? "vocab" : page.equals("story") || page.equals("book")
        ? "library" : page);
    out.putString("query", query);
    out.putLong("dailyWordDay", dailyWordDay);
    out.putInt("dailyOffset", dailyOffset);
    out.putBoolean("editing", editing);
    out.putInt("settingsTopic", settingsTopic);
    out.putInt("settingsOverviewScroll", settingsOverviewScroll);
    if (page.equals("home") && !editing && !expanding && trainStationDialog != null
        && trainStationDialog.isTopPresented() && trainStationDepartures != null) {
      out.putInt("stationScroll", trainStationDepartures.getScrollY());
    }
    out.putBoolean("awaitingRestorePicker", awaitingRestorePicker);
    // The system redelivers an outstanding picker result, not an IO write already dispatched.
    if (backupBeforeRestoreSource != null) {
      out.putString("backupBeforeRestoreSource", backupBeforeRestoreSource.toString());
      out.putBoolean("resumePreviewAfterBackup", backupPreviewGate.current(backupBeforeRestoreGeneration));
    }
    super.onSaveInstanceState(out);
  }

  @Override
  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    if (i == null) return;
    String action = i.getAction();
    // Explicit navigation takes precedence over the deferred recreation restore.
    if (Intent.ACTION_MAIN.equals(action) || Intent.ACTION_SEND.equals(action)) {
      stationRestorePending = false;
    }
    if (Intent.ACTION_SEND.equals(action)) {
      if (!degraded) {
        if (acceptSharedReaderInput(incomingReaderText(i))) {
          readerFromHome = false;
          wordToolReturn = null; // External shares are not a return to a specific Words viewport.
          go("reader", "");
        }
      }
      return;
    }
    if (!degraded && Intent.ACTION_MAIN.equals(action)) {
      clearSharedReaderInput();
      readerFromHome = false;
      wordToolReturn = null;
      settingsSearchReturn = null;
      settingsTopic = -1;
      settingsOverviewScroll = 0;
      page = "home";
      closeYomuVolume();
      editing = false;
      expanding = false;
      render();
    }
  }

  private String sharedReaderText = "";

  private boolean sharedReaderClipped;

  private boolean acceptSharedReaderInput(SharedReaderInput.Result input) {
    if (input.text.isEmpty()) return false;
    sharedReaderText = input.text;
    sharedReaderClipped = input.clipped;
    return true;
  }

  private void clearSharedReaderInput() {
    sharedReaderText = "";
    sharedReaderClipped = false;
  }

  private static SharedReaderInput.Result incomingReaderText(Intent intent) {
    // The exported Home activity handles only the text the user shares. Do not open streams,
    // load URIs, run nested intents, or log/persist the input.
    try {
      if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())
          || !"text/plain".equals(intent.getType()) || intent.getData() != null
          || intent.hasExtra(Intent.EXTRA_STREAM)) return SharedReaderInput.EMPTY;
      ClipData clip = intent.getClipData();
      if (clip != null) {
        if (clip.getItemCount() != 1) return SharedReaderInput.EMPTY;
        ClipData.Item item = clip.getItemAt(0);
        if (item.getUri() != null || item.getIntent() != null) return SharedReaderInput.EMPTY;
      }
      return SharedReaderInput.copyWithStatus(intent.getCharSequenceExtra(Intent.EXTRA_TEXT));
    } catch (RuntimeException malformed) {
      return SharedReaderInput.EMPTY;
    }
  }

  private Configuration renderedConfiguration;
  private boolean renderedInMultiWindow;

  private void rememberRenderedConfiguration() {
    if (degraded || root == null) return;
    Configuration current = getResources().getConfiguration();
    if (renderedConfiguration == null) renderedConfiguration = new Configuration(current);
    else renderedConfiguration.setTo(current);
    renderedInMultiWindow = isInMultiWindowMode();
  }

  @Override
  public void onConfigurationChanged(Configuration c) {
    Configuration current = getResources().getConfiguration();
    int changed = renderedConfiguration == null ? 0 : renderedConfiguration.diff(current);
    int keyboardOnly = ActivityInfo.CONFIG_KEYBOARD | ActivityInfo.CONFIG_KEYBOARD_HIDDEN;
    if (!ConfigurationRenderPolicy.rebuild(renderedConfiguration != null,
        renderedInMultiWindow != isInMultiWindowMode(), changed, keyboardOnly)) {
      // A duplicate dispatch or hardware-keyboard change does not invalidate our layout.
      // The existing root still receives real keyboard/cutout insets from Android.
      super.onConfigurationChanged(c);
      syncDisplayRefresh();
      return;
    }
    int stationOffset = trainStationDialog != null && trainStationDialog.isPresented()
        && trainStationDepartures != null ? trainStationDepartures.getScrollY() : -1;
    String previousPage = page;
    ClockRotation clockRotation = snapshotWorldClock == null ? null : snapshotWorldClock.get();
    RotationEditText previous = configurationEditor();
    // This state belongs to the live view rebuild only. Do not put the Reader draft or
    // shared text in the Bundle, preferences, logs, or any other persistent store.
    String draft = previous == null ? null : previous.getText().toString();
    int start = previous == null ? -1 : previous.beforeRotation(true);
    int end = previous == null ? -1 : previous.beforeRotation(false);
    boolean focused = previous != null && previous.hasFocus();
    boolean imeVisible = focused && configurationImeVisible(previous);
    boolean localKanaVisible = previous == searchKanaEditor && searchKanaVisible();
    // Landscape can change the number of columns, so a raw pixel offset could
    // land in a different kana group. Keep the currently visible apps as anchors.
    DrawerViewport<ComponentName> drawerAnchor = previousPage.equals("apps") && !expanding
        ? captureDrawerViewport() : null;
    super.onConfigurationChanged(c);
    editorRotation = draft == null ? null : new EditorRotation(previousPage, draft, start, end,
        previous != null && previous.readerPasteClipped);
    try {
      // updateAmbientMotion() synchronizes the display preference for the new views.
      render(false, drawerAnchor);
      rememberRenderedConfiguration();
    } finally {
      editorRotation = null;
    }
    if (stationOffset >= 0 && dailyTrain != null && dailyTrainCard != null
        && !LauncherDialog.isShowing(this)) {
      showTrainStation(dailyTrainCard, dailyTrain, stationOffset);
    }
    if (clockRotation != null && previousPage.equals(page) && root != null
        && !LauncherDialog.isShowing(this)) {
      View replacementRoot = root;
      ViewTreeObserver clockObserver = replacementRoot.getViewTreeObserver();
      clockObserver.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
        @Override public boolean onPreDraw() {
          (clockObserver.isAlive() ? clockObserver : replacementRoot.getViewTreeObserver())
              .removeOnPreDrawListener(this);
          if (root != replacementRoot || !previousPage.equals(page) || LauncherDialog.isShowing(MainActivity.this))
            return true;
          // Compact landscape may replace the bottom control with one on its thumb rail.
          View opener = replacementRoot.findViewWithTag("worldClockOpener");
          if (opener != null && opener.isAttachedToWindow()) showWorldClockPicker(opener, clockRotation);
          return true;
        }
      });
    }
    if (draft == null || !previousPage.equals(page)) return;
    RotationEditText replacement = configurationEditor();
    if (replacement == null) return;
    if (focused || localKanaVisible) replacement.requestFocus();
    replacement.restoreRotationCaret();
    ViewTreeObserver observer = replacement.getViewTreeObserver();
    observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override public boolean onPreDraw() {
        (observer.isAlive() ? observer : replacement.getViewTreeObserver()).removeOnPreDrawListener(this);
        replacement.restoreRotationCaret();
        if (!imeVisible) replacement.finishRotation();
        return true;
      }
    });
    if (localKanaVisible && !imeVisible) {
      int openGeneration = searchKanaOpenGeneration;
      replacement.post(() -> {
        if (openGeneration == searchKanaOpenGeneration) openSearchInput(replacement);
      });
    }
    if (imeVisible) replacement.postDelayed(() -> {
      if (replacement.restoringRotation && active && replacement.isAttachedToWindow() && replacement.hasFocus()
          && replacement.hasWindowFocus() && configurationEditor() == replacement
          && !configurationImeVisible(replacement)) {
        replacement.restoreRotationCaret();
        if (previousPage.equals("search") && searchKanaEditor == replacement) {
          showSearchSystemInput(replacement, true);
        } else {
          InputMethodManager keyboard = getSystemService(InputMethodManager.class);
          if (keyboard != null) keyboard.showSoftInput(replacement, InputMethodManager.SHOW_IMPLICIT);
        }
      }
    }, 100L);
    if (imeVisible) replacement.postDelayed(() -> {
      replacement.restoreRotationCaret();
      replacement.finishRotation();
    }, 220L);
  }

  private EditorRotation editorRotation;

  private static final class EditorRotation {
    final String page, draft;
    final int start, end;

    final boolean readerPasteClipped;

    EditorRotation(String page, String draft, int start, int end, boolean readerPasteClipped) {
      this.readerPasteClipped = readerPasteClipped;
      this.page = page;
      this.draft = draft;
      this.start = start;
      this.end = end;
    }
  }

  private void seedConfigurationEditor(RotationEditText editor) {
    EditorRotation seed = editorRotation;
    if (seed == null || !seed.page.equals(page)) return;
    if (!seed.draft.contentEquals(editor.getText())) editor.setText(seed.draft);
    editor.readerPasteClipped = seed.readerPasteClipped;
    editor.beginRotation(seed.start, seed.end);
  }

  private RotationEditText configurationEditor() {
    if (body == null || expanding) return null;
    if (page.equals("search")) return searchEditor();
    if (page.equals("dictionary")) return body.findViewWithTag("searchInput");
    if (page.equals("notes")) return workspace == null ? null : workspace.findViewWithTag("memoComposer");
    if (page.equals("vocab")) return body.findViewWithTag(SAVED_WORD_SEARCH_FIELD);
    return page.equals("reader") ? body.findViewWithTag("readerDraftInput") : null;
  }

  private final class RotationEditText extends EditText {
    private final int bornOrientation, bornWidth, bornHeight;
    private int lastStart = -1, lastEnd = -1, lastLength = -1;
    private int restoreStart = -1, restoreEnd = -1;
    private boolean trackingSelection, restoringRotation;
    private boolean readerPasteClipped;

    RotationEditText() {
      super(MainActivity.this);
      Configuration c = getResources().getConfiguration();
      bornOrientation = c.orientation;
      bornWidth = c.screenWidthDp;
      bornHeight = c.screenHeightDp;
      trackingSelection = true;
    }

    int beforeRotation(boolean start) {
      if (restoringRotation && restoreStart >= 0 && restoreEnd >= 0)
        return start ? restoreStart : restoreEnd;
      if (lastLength == length()) return start ? lastStart : lastEnd;
      return start ? getSelectionStart() : getSelectionEnd();
    }

    void beginRotation(int start, int end) {
      restoringRotation = true;
      restoreStart = start;
      restoreEnd = end;
      restoreRotationCaret();
    }

    void restoreRotationCaret() {
      if (!restoringRotation || restoreStart < 0 || restoreEnd < 0) return;
      int start = Math.min(restoreStart, length()), end = Math.min(restoreEnd, length());
      if (getSelectionStart() != start || getSelectionEnd() != end) setSelection(start, end);
    }

    void finishRotation() {
      if (!restoringRotation) return;
      restoringRotation = false;
      rememberSelection(getSelectionStart(), getSelectionEnd());
    }

    @Override protected void onSelectionChanged(int start, int end) {
      super.onSelectionChanged(start, end);
      rememberSelection(start, end);
      if (this == searchKanaEditor && searchKanaPanel != null && searchKanaEdit == null)
        invalidateSearchKeyboardInput();
    }

    private void rememberSelection(int start, int end) {
      if (!trackingSelection || restoringRotation || start < 0 || end < 0
          || !hasFocus() || !hasWindowFocus()) return;
      Configuration c = getResources().getConfiguration();
      if (c.orientation != bornOrientation || c.screenWidthDp != bornWidth || c.screenHeightDp != bornHeight)
        return; // Android may change the resources/focus before the Activity callback runs.
      lastStart = start;
      lastEnd = end;
      lastLength = length();
    }

    @Override protected void onFocusChanged(boolean focused, int direction, android.graphics.Rect previous) {
      super.onFocusChanged(focused, direction, previous);
      if (focused) restoreRotationCaret();
    }

    @Override public InputConnection onCreateInputConnection(EditorInfo info) {
      // TextView puts the current caret into EditorInfo when a new IME connection is created.
      restoreRotationCaret();
      return super.onCreateInputConnection(info);
    }

    @Override protected void onTextChanged(CharSequence text, int start, int before, int count) {
      super.onTextChanged(text, start, before, count);
      finishRotation(); // A real edit takes precedence over the transient seed.
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
      if (event.getActionMasked() == MotionEvent.ACTION_DOWN) finishRotation();
      return super.onTouchEvent(event);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
      if (event.getAction() == KeyEvent.ACTION_DOWN) finishRotation();
      return super.dispatchKeyEvent(event);
    }

    @Override public boolean onKeyPreIme(int keyCode, KeyEvent event) {
      if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_DOWN) finishRotation();
      return super.onKeyPreIme(keyCode, event);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle args) {
      switch (action) {
        case android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_SELECTION:
        case android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT:
        case android.view.accessibility.AccessibilityNodeInfo.ACTION_PASTE:
        case android.view.accessibility.AccessibilityNodeInfo.ACTION_CUT:
        case android.view.accessibility.AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY:
        case android.view.accessibility.AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY:
          finishRotation();
          break;
        default: break;
      }
      return super.performAccessibilityAction(action, args);
    }
  }

  private boolean configurationImeVisible(EditText editor) {
    WindowInsets insets = editor.getRootWindowInsets();
    if (insets == null) return false;
    if (Build.VERSION.SDK_INT >= 30) return insets.isVisible(WindowInsets.Type.ime());
    return insets.getSystemWindowInsetBottom() > insets.getStableInsetBottom() + dp(60);
  }

  @Override
  public void onBackPressed() {
    if (LauncherDialog.dismissTop(this)) {
      queueHaptic("back");
      return;
    }
    if (page.equals("search") && searchKanaVisible()) {
      hideSearchKana();
      return;
    }
    if (betaLayer != null) {
      closeBetaPlayer(true);
      return;
    }
    if (page.equals("settings") && closeSettingsTopic()) return;
    if (expanding) {
      expanding = false;
      render();
      sound("back");
    } else if (page.equals("homeEditor")) {
      closeHomeEditor();
    } else if (page.equals("reader")) {
      backFromReader();
    } else if (page.equals("book") || page.equals("story")) {
      go("library", "back");
    } else if (page.equals("dictionary") && wordToolReturn != null
        && wordToolReturn.matches(page)) {
      returnToWordsFromTool();
    } else if (editing) {
      editing = false;
      render();
      sound("back");
    } else if (!page.equals("home")) {
      go(page.equals("search") ? previous : "home", "back");
    } else if (!isTaskRoot() || !holdsHome()) super.onBackPressed();
  }

  private boolean holdsHome() {
    RoleManager manager = getSystemService(RoleManager.class);
    try {
      return manager != null && manager.isRoleHeld(RoleManager.ROLE_HOME);
    } catch (RuntimeException unavailable) {
      return false;
    }
  }

  private boolean shortWideWindow() {
    Configuration config = getResources().getConfiguration();
    return HomeWindowLayout.shortWide(config.screenWidthDp, config.screenHeightDp);
  }

  private boolean phoneLandscape(Configuration config) {
    return HomeWindowLayout.phoneLandscape(config.orientation == Configuration.ORIENTATION_LANDSCAPE,
        isInMultiWindowMode(), config.smallestScreenWidthDp, config.screenWidthDp, config.screenHeightDp);
  }

  private boolean compactLandscapeHome(Configuration config) {
    return HomeWindowLayout.compactLandscapeHome(
        config.orientation == Configuration.ORIENTATION_LANDSCAPE, isInMultiWindowMode(),
        config.smallestScreenWidthDp, config.screenWidthDp, config.screenHeightDp);
  }

  private LinearLayout viewportColumn(int maxDp) {
    return new LinearLayout(this) {
      {
        setOrientation(VERTICAL);
      }

      @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int max = dp(maxDp);
        int available = View.MeasureSpec.getSize(widthSpec);
        if (View.MeasureSpec.getMode(widthSpec) != View.MeasureSpec.UNSPECIFIED && available > max)
          widthSpec = View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.EXACTLY);
        super.onMeasure(widthSpec, heightSpec);
      }
    };
  }

  private int contentWidth() {
    int configured = getResources().getConfiguration().screenWidthDp;
    if (configured <= 0) configured = (int) (getResources().getDisplayMetrics().widthPixels
        / getResources().getDisplayMetrics().density);
    return Math.max(1, Math.min(540, configured));
  }

  private int gutter() {
    int width = contentWidth();
    return width < 355 ? 12 : width >= 450 ? 22 : 16;
  }

  private int columns() {
    int width = contentWidth();
    float scale = getResources().getConfiguration().fontScale;
    return Math.max(2, Math.min(6, (int) ((width - gutter() * 2) / (74 * Math.max(1f, scale * .85f)))));
  }

  private int dp(float n) {
    return Math.round(getResources().getDisplayMetrics().density * n);
  }

  private boolean flag(String k, boolean d) {
    try { return prefs.getBoolean(k, d); } catch (ClassCastException oldType) { return d; }
  }

  private String get(String k, String d) {
    try { return prefs.getString(k, d); } catch (ClassCastException oldType) { return d; }
  }

  private int integer(String k, int fallback) {
    try { return prefs.getInt(k, fallback); } catch (ClassCastException oldType) { return fallback; }
  }

  private Set<String> stringSet(String k, Set<String> fallback) {
    try { return prefs.getStringSet(k, fallback); } catch (ClassCastException oldType) { return fallback; }
  }

  private void put(String k, String v) {
    prefs.edit().putString(k, v).apply();
  }

  private void put(String k, boolean v) {
    prefs.edit().putBoolean(k, v).apply();
  }

  private boolean timeAppearanceNeedsRefresh() {
    return AppearanceMode.DAY_NIGHT.equals(get("mode", AppearanceMode.DEFAULT))
        && !touchInProgress && !seeking && !(getCurrentFocus() instanceof EditText)
        && !LauncherDialog.isShowing(this)
        && AppearanceMode.isLight(AppearanceMode.DAY_NIGHT, false, now().getHour())
            != lightNavigation;
  }

  private void palette() {
    int oldHi = hi, oldLo = lo, oldEdge = edge;
    boolean oldLight = lightNavigation, oldOled = oledBlack;
    int i = Math.max(0, Math.min(3, integer("theme", 0)));
    String mode = get("mode", AppearanceMode.DEFAULT);
    boolean androidIsLight =
        (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_NO;
    int selectedHour = AppearanceMode.DAY_NIGHT.equals(mode) ? now().getHour() : 0;
    boolean light = AppearanceMode.isLight(mode, androidIsLight, selectedHour);
    oledBlack = AppearanceMode.usesOled(light, flag(AppearanceMode.OLED_PREF, false));
    int[] p = ThemePalette.colors(i, light);
    bg = AppearanceMode.surface(oledBlack, p[0]);
    hi = AppearanceMode.surface(oledBlack, p[1]);
    lo = AppearanceMode.surface(oledBlack, p[2]);
    edge = p[3];
    well = AppearanceMode.surface(oledBlack, p[4]);
    fg = p[5];
    muted = p[6];
    accent = ThemePalette.accent(i, light);
    if (!windowPaletteSet || windowPaletteColor != bg) {
      getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bg));
      windowPaletteColor = bg;
      windowPaletteSet = true;
    }
    lightNavigation = light;
    if (oldHi != hi || oldLo != lo || oldEdge != edge || oldLight != light || oldOled != oledBlack) {
      appKeyPalette.clear();
      appKeyHalos.clear();
    }
  }

  private boolean lightNavigation, oledBlack, windowPaletteSet;
  private int windowPaletteColor;
  private CrtOverlayDrawable crtOverlay;

  private void applyCrtFilter() {
    FrameLayout content = findViewById(android.R.id.content);
    if (content == null) return;
    if (!flag("crtFilter", CrtFilterStyle.DEFAULT_ENABLED)) {
      if (content.getForeground() == crtOverlay && crtOverlay != null) content.setForeground(null);
      return;
    }
    int period = CrtFilterStyle.periodPixels(getResources().getDisplayMetrics().density);
    if (crtOverlay == null || crtOverlay.period != period) crtOverlay = new CrtOverlayDrawable(period);
    if (content.getForeground() != crtOverlay) {
      content.setForegroundGravity(Gravity.FILL);
      // The activity content also hosts in-app dialogs, so the filter stays above them.
      content.setForeground(crtOverlay);
    }
  }

  private void applySystemBars() {
    optionalStartup("Status bar", this::hideStatusBar);
  }

  private void hideStatusBar() {
    if (Build.VERSION.SDK_INT >= 30) {
      WindowInsetsController controller = getWindow().getInsetsController();
      if (controller == null) return;
      controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
      controller.setSystemBarsAppearance(
          lightNavigation ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0,
          WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
      controller.hide(WindowInsets.Type.statusBars());
    } else {
      getWindow().getDecorView().setSystemUiVisibility(
          View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
              | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
              | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
              | (lightNavigation ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
    }
  }

  private LandscapeHomeInsets landscapeHomeInsets;
  private LinearLayout shortcutControls, landscapeSearchControls;

  private void attachInsets(View content, View playbackDock) {
    Configuration config = getResources().getConfiguration();
    final boolean hasStatusOverlay = content == root && notchWifi != null;
    final boolean useDisplayCutout = content == root && (phoneLandscape(config)
        || landscapeSearchControls != null
        || hasStatusOverlay && config.orientation == Configuration.ORIENTATION_LANDSCAPE);
    LandscapeHomeInsets local = useDisplayCutout ? landscapeHomeInsets : null;
    if (local != null && playbackDock != null)
      local.add(playbackDock, LandscapeHomeInsets.LEFT | LandscapeHomeInsets.RIGHT);
    final WindowInsets[] lastInsets = useDisplayCutout || hasStatusOverlay ? new WindowInsets[1] : null;
    final int[] screen = useDisplayCutout ? new int[2] : null;
    final android.graphics.Point displaySize = useDisplayCutout ? new android.graphics.Point() : null;
    if (lastInsets != null) {
      // Initial window insets can arrive before this viewport has screen bounds.
      content.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
        if (lastInsets[0] != null && (l != oldL || r != oldR || local != null && (t != oldT || b != oldB)))
          applyInsets(view, playbackDock, lastInsets[0], screen, displaySize);
      });
    }
    content.setOnApplyWindowInsetsListener((view, insets) -> {
      if (lastInsets != null) lastInsets[0] = insets;
      applyInsets(view, playbackDock, insets, screen, displaySize);
      return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED
          : insets.consumeDisplayCutout().consumeSystemWindowInsets();
    });
  }

  private void applyInsets(View view, View playbackDock, WindowInsets insets,
      int[] screen, android.graphics.Point displaySize) {
    DisplayCutout cutout = insets.getDisplayCutout();
    int left = cutout == null ? 0 : cutout.getSafeInsetLeft();
    int right = cutout == null ? 0 : cutout.getSafeInsetRight();
    // The window paints the cutout band; only the controls need this safety margin.
    int top = cutout == null ? 0 : cutout.getSafeInsetTop();
    int bottom = cutout == null ? 0 : cutout.getSafeInsetBottom();
    boolean keyboard;
    if (Build.VERSION.SDK_INT >= 30) {
      android.graphics.Insets nav = insets.getInsets(WindowInsets.Type.navigationBars());
      left = Math.max(left, nav.left);
      right = Math.max(right, nav.right);
      bottom = Math.max(bottom, nav.bottom);
      keyboard = insets.isVisible(WindowInsets.Type.ime());
      if (keyboard) bottom = Math.max(bottom, insets.getInsets(WindowInsets.Type.ime()).bottom);
    } else {
      left = Math.max(left, insets.getStableInsetLeft());
      right = Math.max(right, insets.getStableInsetRight());
      if (screen != null) {
        // Android 10 can report a side notch only as a content inset after rotation.
        left = Math.max(left, insets.getSystemWindowInsetLeft());
        right = Math.max(right, insets.getSystemWindowInsetRight());
      }
      keyboard = insets.getSystemWindowInsetBottom() > insets.getStableInsetBottom() + dp(60);
      bottom = Math.max(bottom,
          Math.max(insets.getStableInsetBottom(), insets.getSystemWindowInsetBottom()));
    }
    LandscapeHomeInsets local = view == root ? landscapeHomeInsets : null;
    DisplayCutout physical = null;
    int realWidth = 0;
    if (screen != null && view == root && view.getWidth() > 0
        && getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
      android.view.Display display = view.getDisplay();
      physical = display == null ? null : display.getCutout();
      if (display != null && (local != null || physical != null
          && (physical.getSafeInsetLeft() != 0 || physical.getSafeInsetRight() != 0))) {
        display.getRealSize(displaySize);
        realWidth = displaySize.x;
        view.getLocationOnScreen(screen);
        if (physical != null && realWidth > 0) {
          int width = view.getWidth();
          left = Math.max(left, HomeWindowLayout.cutoutOverlap(
              physical.getSafeInsetLeft(), screen[0], width));
          right = Math.max(right, HomeWindowLayout.cutoutOverlap(
              physical.getSafeInsetRight(), realWidth - (screen[0] + width), width));
        }
        if (local != null && displaySize.y > 0 && view.getHeight() > 0) {
          boolean hasTransientInset = keyboard || (Build.VERSION.SDK_INT < 30
              && insets.getSystemWindowInsetBottom() > insets.getStableInsetBottom());
          bottom = HomeWindowLayout.bottomReserve(bottom, displaySize.y - screen[1] - view.getHeight(),
              hasTransientInset);
        }
      }
    }
    int indicatorReserve = view == root && notchWifi != null && notchBattery != null
        ? placeNotchIndicators(view, cutout, physical, left, top, right) : top;
    int safeTop = indicatorReserve + dp(3);
    if (view.getPaddingLeft() != left || view.getPaddingTop() != safeTop
        || view.getPaddingRight() != right || view.getPaddingBottom() != bottom)
      view.setPadding(left, safeTop, right, bottom);
    if (view == root && betaLayer != null && (betaLayer.getPaddingLeft() != left
        || betaLayer.getPaddingTop() != safeTop || betaLayer.getPaddingRight() != right
        || betaLayer.getPaddingBottom() != bottom))
      betaLayer.setPadding(left, safeTop, right, bottom);
    if (playbackDock != null) {
      int visibility = keyboard || landscapeSearchControls != null ? View.GONE : View.VISIBLE;
      if (playbackDock.getVisibility() != visibility) playbackDock.setVisibility(visibility);
    }
    if (local != null) local.setGeometry(physical, realWidth, insets);
  }

  private int placeNotchIndicators(View content, DisplayCutout cutout, DisplayCutout physical,
      int left, int top, int right) {
    int width = content.getWidth();
    if (width <= 0) width = getWindow().getDecorView().getWidth();
    if (width <= 0) width = getResources().getDisplayMetrics().widthPixels;
    boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    List<StatusIndicatorPlacement.Opening> openings = new ArrayList<>();
    if (cutout != null && top > 0) {
      for (android.graphics.Rect rect : cutout.getBoundingRects())
        if (rect.top <= 1 && rect.bottom > 0 && rect.bottom <= top)
          openings.add(new StatusIndicatorPlacement.Opening(rect.left, rect.right));
    }
    DisplayCutout camera = physical != null ? physical : cutout;
    boolean reserveFlame = StatusIndicatorPlacement.reserveCompanion(landscape,
        flag(PracticeFlame.SHOW_PREF, false), practiceFlame != null);
    int weekdayGap = dp(6), preferredWeekdayWidth = dp(40);
    int flameGap = reserveFlame ? dp(5) : 0;
    int preferredFlameWidth = reserveFlame ? dp(37) : 0;
    StatusIndicatorPlacement.Placement placement = StatusIndicatorPlacement.place(width, left, top, right,
        landscape, camera == null ? 0 : camera.getSafeInsetLeft(),
        camera == null ? 0 : camera.getSafeInsetRight(), openings,
        dp(56) + weekdayGap + preferredWeekdayWidth, dp(66) + flameGap + preferredFlameWidth,
        dp(18), dp(10), dp(12), dp(78), dp(17));
    int headphoneWidth = 0;
    if (headphoneConnection != 0 && notchHeadphones != null) {
      int desired = dp(18); // Keep a little separation around the 14dp icon.
      StatusIndicatorPlacement.Placement withHeadphones = StatusIndicatorPlacement.place(
          width, left, top, right, landscape, camera == null ? 0 : camera.getSafeInsetLeft(),
          camera == null ? 0 : camera.getSafeInsetRight(), openings,
          dp(56) + weekdayGap + preferredWeekdayWidth + desired, dp(66) + flameGap + preferredFlameWidth,
          dp(18), dp(10), dp(12), dp(78), dp(17));
      if (withHeadphones.reserveTop == placement.reserveTop && withHeadphones.wifiX >= left + dp(6)
          && withHeadphones.wifiWidth >= placement.wifiWidth + desired
          && withHeadphones.batteryWidth >= placement.batteryWidth) {
        headphoneWidth = desired;
        placement = withHeadphones;
      } else if (placement.wifiWidth >= desired + dp(56) + weekdayGap + dp(13)) {
        // A wide top camera can leave no room to expand its flank. Use a
        // single weekday kanji before ever shrinking the Wi-Fi badge or moving the row.
        headphoneWidth = desired;
      }
    }
    if (notchHeadphones != null)
      placeNotchIndicator(notchHeadphones, headphoneWidth, placement.height, placement.wifiX, placement.y);
    int wifiGroupWidth = placement.wifiWidth - headphoneWidth;
    int weekdayWidth = headphoneWidth > 0
        ? Math.min(preferredWeekdayWidth, Math.max(0, wifiGroupWidth - dp(56) - weekdayGap))
        : StatusIndicatorPlacement.companionWidth(wifiGroupWidth, preferredWeekdayWidth, weekdayGap);
    boolean compactWeekday = weekdayWidth < dp(35);
    if (compactStatusWeekday != compactWeekday) {
      compactStatusWeekday = compactWeekday;
      displayedWeekday = Long.MIN_VALUE;
      updateStatusWeekday(now());
    }
    int weekdaySlot = weekdayWidth > 0 ? weekdayWidth + weekdayGap : 0;
    int weekdayX = placement.wifiX + headphoneWidth;
    placeNotchIndicator(weekday, weekdayWidth, placement.height, weekdayX, placement.y);
    placeNotchIndicator(notchWifi, wifiGroupWidth - weekdaySlot, placement.height,
        weekdayX + weekdaySlot, placement.y);
    int flameWidth = StatusIndicatorPlacement.companionWidth(
        placement.batteryWidth, preferredFlameWidth, flameGap);
    int separator = flameWidth > 0 ? flameGap : 0;
    int batteryWidth = placement.batteryWidth - flameWidth - separator;
    placeNotchIndicator(notchBattery, batteryWidth, placement.height, placement.batteryX, placement.y);
    if (practiceFlame != null) {
      int flameX = placement.batteryX + batteryWidth + separator;
      placeNotchIndicator(practiceFlame, flameWidth, placement.height, flameX, placement.y);
      if (practiceFlame.getParent() instanceof FrameLayout) {
        FrameLayout surface = (FrameLayout) practiceFlame.getParent();
        // Enlarge only the tap area, not the reserved status strip or clock layout.
        int bottom = Math.min(surface.getHeight(), placement.y + dp(48));
        if (flameWidth > 0 && bottom > placement.y) {
          int extraHit = Math.max(0, dp(44) - flameWidth);
          int hitLeft = flameX - Math.min(separator, extraHit / 2);
          int hitRight = Math.min(width - right, flameX + flameWidth + (extraHit + 1) / 2);
          surface.setTouchDelegate(new android.view.TouchDelegate(
              new Rect(hitLeft, placement.y, hitRight, bottom), practiceFlame));
        } else surface.setTouchDelegate(null);
      }
    }
    return placement.reserveTop;
  }

  private void placeNotchIndicator(View indicator, int width, int height, int left, int top) {
    FrameLayout.LayoutParams existing = (FrameLayout.LayoutParams) indicator.getLayoutParams();
    if (existing.width != width || existing.height != height || existing.leftMargin != left
        || existing.topMargin != top) {
      existing.width = width;
      existing.height = height;
      existing.leftMargin = left;
      existing.topMargin = top;
      indicator.setLayoutParams(existing);
    }
    int visibility = width > 0 ? View.VISIBLE : View.GONE;
    if (indicator.getVisibility() != visibility) indicator.setVisibility(visibility);
  }

  private TextView newNotchIndicator(int gravity) {
    TextView view = text("", 11, muted);
    // Like the gauge glyphs, these status readouts stay compact at large font scales.
    // Both still expose their unabridged spoken descriptions and Examine actions.
    view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 11);
    view.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    view.setIncludeFontPadding(false);
    view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    view.setSingleLine();
    view.setEllipsize(TextUtils.TruncateAt.END);
    view.setGravity(gravity | Gravity.CENTER_VERTICAL);
    view.setVisibility(View.GONE);
    return view;
  }

  @Override
  public void onWindowFocusChanged(boolean hasFocus) {
    super.onWindowFocusChanged(hasFocus);
    if (!hasFocus) hidePlayerVolume();
    if (hasFocus) {
      maybeStartBetaDeviceScan();
      applySystemBars();
      scheduleReleaseNotes();
      maybeShowBackupPreview();
    } else if (searchKanaPanel != null) {
      invalidateSearchKeyboardInput();
    }
    syncDisplayRefresh();
  }

  private void noteInteractiveInput() {
    if (!active || !screenInteractive || !hasWindowFocus() || degraded) return;
    fastUntil = LauncherRefreshRate.extendInput(SystemClock.uptimeMillis());
    if (!fastRequested) syncDisplayRefresh();
  }

  private void syncDisplayRefresh() {
    long now = SystemClock.uptimeMillis();
    // Ambient effects keep their own cadence; only input and UI transitions
    // need the brief high-refresh request. Idle leaves the OS panel policy alone.
    boolean visible = active && screenInteractive && !degraded;
    boolean requested = LauncherRefreshRate.requestFast(visible,
        hasWindowFocus(), now, fastUntil);
    boolean needsExpiry = requested;
    if (needsExpiry && !fastExpiryPending) {
      fastExpiryPending = handler.postAtTime(fastExpiry, fastUntil);
    } else if (!needsExpiry && fastExpiryPending) {
      handler.removeCallbacks(fastExpiry);
      fastExpiryPending = false;
    }
    if (requested == fastRequested) return;
    fastRequested = requested;
    applyDisplayRefresh(requested);
  }

  private void applyDisplayRefresh(boolean fast) {
    optionalStartup("Display refresh rate", () -> {
      Window window = getWindow();
      Display display = window.getDecorView().getDisplay();
      float rate = 0;
      if (fast && display != null) {
        Display.Mode current = display.getMode();
        for (Display.Mode mode : display.getSupportedModes()) {
          rate = LauncherRefreshRate.includeMode(rate, current.getPhysicalWidth(),
              current.getPhysicalHeight(), mode.getPhysicalWidth(), mode.getPhysicalHeight(),
              mode.getRefreshRate());
        }
      }
      // A seamless preference only. Android can honor battery, thermal, and user settings.
      WindowManager.LayoutParams attributes = window.getAttributes();
      if (Float.compare(attributes.preferredRefreshRate, rate) != 0) {
        attributes.preferredRefreshRate = rate;
        window.setAttributes(attributes);
      }
    });
  }

  private boolean motion() {
    return flag("motion", true) && android.animation.ValueAnimator.areAnimatorsEnabled();
  }

  private void enter(View view, int distance, long duration) {
    resetViewMotion(view);
    if (!motion()) return;
    noteInteractiveInput(); // Also prewarm short transitions started by accessibility/actions.
    view.setAlpha(.87f);
    view.setTranslationY(dp(distance));
    view.animate().alpha(1f).translationY(0f).setDuration(duration)
        .setInterpolator(new android.view.animation.PathInterpolator(.17f, .78f, .28f, 1f)).start();
  }

  private void enterPage(View view, String oldPage, String newPage, boolean fromSwipe) {
    resetViewMotion(view);
    if (!motion()) return;
    int before = MainPageSwipe.orderOf(oldPage), after = MainPageSwipe.orderOf(newPage);
    if (before < 0 || after < 0 || before == after) {
      int duration = oldPage.equals("search")
          ? (int) MainPageSwipe.searchTransitionMs(phoneLandscape(getResources().getConfiguration()), false)
          : 120;
      enter(view, 6, duration);
      return;
    }
    noteInteractiveInput();
    int direction = Integer.compare(after, before);
    // Translate the existing render nodes without blending the whole page each frame.
    view.setTranslationX(dp(18) * direction);
    view.animate().translationX(0f)
        .setDuration(MainPageSwipe.entryDurationMs(fromSwipe))
        .setInterpolator(PAGE_SLIDE).start();
  }

  private void resetViewMotion(View view) {
    if (view == null) return;
    view.animate().cancel();
    view.setAlpha(1f);
    view.setTranslationX(0f);
    view.setTranslationY(0f);
  }

  private ConsoleShellDrawable bowedShell(float radius, float bevel, int upper, int lower, int rim) {
    return ConsoleShellDrawable.bowed(radius, bevel, upper, lower, rim)
        .pixelControl(pixelStyle(), getResources().getDisplayMetrics().density);
  }

  private ConsoleShellDrawable recessShell(float radius, float bevel, int upper, int lower, int rim) {
    return ConsoleShellDrawable.bowedRecess(radius, bevel, upper, lower, rim).pixelEdges(pixelStyle());
  }

  private ConsoleShellDrawable iconShell(float radius, float bevel, AppIconPalette.Face colors,
      int halo, boolean light) {
    return ConsoleShellDrawable.bowedIcon(radius, bevel, colors, halo, light)
        .pixelControl(pixelStyle(), getResources().getDisplayMetrics().density);
  }

  private ConsoleShellDrawable menuShell(float radius, float bevel, int upper, int lower, int rim) {
    return ConsoleShellDrawable.roundedMenu(radius, bevel, upper, lower, rim).pixelEdges(pixelStyle());
  }

  private Drawable quickActionPlate(boolean compact, int color) {
    // Match the Favorites curve and keep color in the edge, not behind the caption.
    int rim = blend(edge, color, lightNavigation ? .42f : .50f);
    return controlSurface(bowedShell(dp(compact ? 8 : 9), dp(1.35f), hi, lo, rim));
  }

  private int insetRim() {
    return oledBlack ? NightPalette.oledInsetRim(edge)
        : blend(edge, bg, lightNavigation ? .55f : .39f);
  }

  private ConsoleShellDrawable utilityPlate(boolean raised) {
    return actionPlate(raised, raised ? edge : insetRim());
  }

  private Drawable controlSurface(Drawable face) {
    return new ControlSurfaceDrawable(face, lightNavigation ? fg : accent, lightNavigation);
  }

  // Use the Favorites silhouette for visible button faces, independent of their layout.
  private ConsoleShellDrawable actionPlate(boolean raised, int rim) {
    return bowedShell(dp(10), dp(1), raised ? hi : well, raised ? lo : bg, rim);
  }

  private ConsoleShellDrawable menuOutline(ConsoleShellDrawable frame, boolean selected) {
    return lightNavigation ? frame : frame.neonOutline(accent, selected ? .68f : .43f);
  }

  private Drawable menuSurface(int radius) {
    return lightNavigation ? surface(false, radius)
        : menuOutline(menuShell(dp(radius), dp(1.25f), well, bg, insetRim()),
            false);
  }

  private Drawable selectedPlate() {
    if (oledBlack) return bowedShell(dp(10), dp(1.65f), bg, bg, accent);
    if (!lightNavigation)
      return bowedShell(dp(10), dp(1.25f), blend(hi, accent, .12f), lo,
          blend(edge, accent, .65f));
    return actionPlate(false, blend(edge, accent, .2f));
  }

  private HandheldBatteryDrawable batteryIcon(TextView owner) {
    return new HandheldBatteryDrawable(dp(23), dp(12), accent,
        blend(fg, accent, .35f), blend(muted, bg, .72f), dp(11),
        lightNavigation ? 0xff14633b : 0xff7cf4ad, uiTypeface, () -> chargingBadgeMayPulse(owner));
  }

  private boolean chargingBadgeMayPulse(TextView owner) {
    return BatteryChargeBadge.pulse(cachedCharging, active && !degraded, screenInteractive,
        owner == notchBattery && owner.isAttachedToWindow() && owner.isShown()
            && owner.getWindowVisibility() == View.VISIBLE && !betaSheetCoversDock()
            && !betaSheetInFlight(), motion());
  }

  private Drawable surface(boolean raised, int radius) {
    return surface(raised, radius, 1, raised ? edge : insetRim());
  }

  private Drawable surface(boolean raised, int radius, int stroke, int rim) {
    int upper = raised ? hi : well, lower = raised ? lo : bg;
    if (pixelStyle() && radius > 0)
      return ConsoleShellDrawable.roundedGradient(dp(radius), dp(stroke), upper, lower, rim)
          .pixelEdges(true);
    GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {upper, lower});
    d.setCornerRadius(dp(radius));
    d.setStroke(dp(stroke), rim);
    return d;
  }

  private Drawable controlOutline(int radius, int stroke, int rim) {
    if (pixelStyle())
      return ConsoleShellDrawable.roundedGradient(dp(radius), dp(stroke),
          Color.TRANSPARENT, Color.TRANSPARENT, rim).pixelEdges(true);
    GradientDrawable d = new GradientDrawable();
    d.setColor(Color.TRANSPARENT);
    d.setCornerRadius(dp(radius));
    d.setStroke(dp(stroke), rim);
    return d;
  }

  private static int blend(int a, int b, float f) {
    return Color.rgb(
        (int) (Color.red(a) * (1 - f) + Color.red(b) * f),
        (int) (Color.green(a) * (1 - f) + Color.green(b) * f),
        (int) (Color.blue(a) * (1 - f) + Color.blue(b) * f));
  }

  private LinearLayout col() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  private LinearLayout row() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.HORIZONTAL);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  private LinearLayout.LayoutParams lp(int w, int h) {
    return new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h));
  }

  private void gap(LinearLayout l, int n) {
    View v = new View(this);
    l.addView(v, l.getOrientation() == LinearLayout.VERTICAL ? lp(1, n) : lp(n, 1));
  }

  private TextView text(CharSequence s, float size, int color) {
    return styleText(new TextView(this), s, size, color);
  }

  private <T extends TextView> T styleText(T v, CharSequence s, float size, int color) {
    v.setText(s);
    v.setTextSize(size);
    v.setTextColor(color);
    v.setIncludeFontPadding(false);
    v.setTextLocale(Locale.JAPANESE);
    applyUiTypeface(v);
    v.setGravity(Gravity.CENTER_VERTICAL);
    v.setLineSpacing(dp(2), 1f);
    return v;
  }

  private void applyUiTypeface(TextView view) {
    if (uiTypeface != null) {
      view.setTypeface(uiTypeface);
      view.setTextLocale(Locale.JAPANESE);
    }
  }

  // Keep tiny Japanese-only reading guides legible without excluding compact Latin text.
  private TextView readingGuide(String reading, float size, int color) {
    TextView view = text(reading, size, color);
    if (uiTypeface != null) {
      boolean hasLatin = false;
      for (int offset = 0; offset < reading.length(); ) {
        int codePoint = reading.codePointAt(offset);
        if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.LATIN) {
          hasLatin = true;
          break;
        }
        offset += Character.charCount(codePoint);
      }
      if (!hasLatin) view.setTypeface(Typeface.DEFAULT);
    }
    return view;
  }

  private boolean pixelStyle() {
    return uiTypeface != null;
  }

  private Typeface pixelTypeface() {
    if (!lookedForPixelTypeface) {
      lookedForPixelTypeface = true;
      try {
        // Android supplies missing glyphs, for example rare kanji or transport symbols.
        pixelTypeface = new Typeface.Builder(getAssets(), "fonts/kotoba-pixel.ttf").build();
      } catch (RuntimeException unavailable) {
        android.util.Log.w(LOG_TAG, "Pixel typeface unavailable; retaining default", unavailable);
      }
    }
    return pixelTypeface;
  }

  private void setExamine(View view, View.OnLongClickListener action) {
    view.setHapticFeedbackEnabled(false);
    view.setOnLongClickListener(action);
    if (view.getTag(R.id.examine_touch_custom) == null) view.setOnTouchListener(examineTouch);
  }

  private static View.AccessibilityDelegate examineAction(String label) {
    return new View.AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(View host,
          android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        if (!host.isEnabled() || !host.isLongClickable()) return;
        info.removeAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK);
        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
            android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK, label));
      }
    };
  }

  private static final View.AccessibilityDelegate WEEKDAY_EXAMINE_ACTION =
      examineAction("曜日の読み方と意味 · Weekday reading and meaning");
  private static final View.AccessibilityDelegate ENGLISH_MEANING_ACTION =
      examineAction("英語の意味 · English meaning");
  private static final View.AccessibilityDelegate ENGLISH_APP_NAME_ACTION =
      examineAction("英語名 · English app name");
  private static final View.AccessibilityDelegate HOME_SHORTCUT_HELP_ACTION =
      examineAction("名前と編集 · App name and editing options");

  // Interface labels explain deliberate Japanese copy, not dynamic titles or user content.
  private <V extends View> V explainLabel(V view, String japanese, String reading, String english) {
    setExamine(view, v -> {
      sound("open");
      definition(v, japanese, reading, english, null);
      return true;
    });
    return view;
  }

  private TextView glossText(String japanese, String reading, String english, float size, int color) {
    return explainLabel(text(japanese, size, color), japanese, reading, english);
  }

  private boolean englishGuides() {
    return get("language", "ruby").equals("english");
  }

  private CharSequence englishGuideText(String japanese, String meaning, int ink) {
    String guide = EnglishGuide.caption(japanese, meaning);
    if (guide.isEmpty() || japanese.isEmpty()) return japanese;
    SpannableString text = new SpannableString(japanese);
    text.setSpan(new RubySpan(guide, ink, true), 0, japanese.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    return text;
  }

  private boolean ruby() {
    return get("language", "ruby").equals("ruby");
  }

  private String show(String k, String r) {
    return get("language", "ruby").equals("kana") && !r.isEmpty() ? r : k;
  }

  private LinearLayout label(String k, String r, int size) {
    return label(k, r, size, fg, muted, null);
  }

  private LinearLayout label(String k, String r, int size, String meaning) {
    return label(k, r, size, fg, muted, meaning);
  }

  private LinearLayout label(String k, String r, int size, int ink, int readingInk, String meaning) {
    LinearLayout c = col();
    boolean english = englishGuides();
    String guide = english ? EnglishGuide.caption(k, meaning) : r;
    if (!guide.isEmpty() && !guide.equals(k)) {
      TextView small = english ? fitText(guide, Math.max(10, Math.round(size * .55f)), 9, 1, readingInk)
          : readingGuide(guide, Math.max(10, size * .55f), readingInk);
      small.setVisibility(english || ruby() && !known(k + "|" + r) ? View.VISIBLE : View.GONE);
      c.addView(small, lp(-1, -2));
    }
    c.addView(text(show(k, r), size, ink), lp(-1, -2));
    c.setContentDescription(english && !guide.isEmpty() ? k + " · " + guide : k);
    return c;
  }

  private void press(
      View v, Runnable run, String snd, String word, String reading, String meaning) {
    v.setClickable(true);
    v.setFocusable(true);
    v.setSoundEffectsEnabled(false);
    v.setHapticFeedbackEnabled(false);
    v.setOnClickListener(x -> performWithFeedback(snd, run));
    if (word != null)
      setExamine(v,
          x -> {
            sound("open");
            definition(v, word, reading, meaning);
            return true;
          });
    if (motion()) {
      android.animation.StateListAnimator states = new android.animation.StateListAnimator();
      android.animation.ObjectAnimator down = android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
          android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, .975f),
          android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, .94f),
          android.animation.PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, dp(2)),
          android.animation.PropertyValuesHolder.ofFloat(View.TRANSLATION_Z, -dp(1)));
      down.setInterpolator(new android.view.animation.PathInterpolator(.2f, .7f, .3f, 1f));
      down.setDuration(64);
      android.animation.ObjectAnimator up = android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
          android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f),
          android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f),
          android.animation.PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0f),
          android.animation.PropertyValuesHolder.ofFloat(View.TRANSLATION_Z, 0f));
      up.setInterpolator(new android.view.animation.OvershootInterpolator(.95f));
      up.setDuration(188);
      states.addState(new int[] {android.R.attr.state_pressed}, down);
      states.addState(new int[] {}, up);
      v.setStateListAnimator(states);
    }
  }

  private TextView button(String k, String r, String meaning, Runnable action) {
    TextView v = text(englishGuides() ? englishGuideText(k, meaning, muted) : show(k, r), 16, fg);
    v.setGravity(Gravity.CENTER);
    v.setPadding(dp(9), dp(8), dp(9), dp(8));
    v.setMinHeight(dp(48));
    v.setBackground(controlSurface(utilityPlate(true)));
    press(v, action, "select", k, r, meaning);
    return v;
  }

  private void separator(LinearLayout l) {
    View v = new View(this);
    v.setBackgroundColor(oledBlack ? NightPalette.oledDivider(edge) : blend(edge, bg, .55f));
    l.addView(v, new LinearLayout.LayoutParams(-1, dp(1)));
  }

  private void heading(String k, String r) {
    body.addView(label(k, r, 24), lp(-1, -2));
    gap(body, 16);
  }

  private void heading(String japanese, String reading, String english) {
    LinearLayout title = explainLabel(label(japanese, reading, 24, english), japanese, reading, english);
    title.setAccessibilityHeading(true);
    body.addView(title, lp(-1, -2));
    gap(body, 16);
  }

  private void go(String p, String snd) {
    go(p, snd, false);
  }

  private void go(String p, String snd, boolean fromSwipe) {
    go(p, snd, fromSwipe, null);
  }

  private void openWordTool(String tool) {
    go(tool, "open", false, MainSectionScrollMemory.WordToolReturn.capture(page, tool,
        mainSectionViewport()));
  }

  private void returnToWordsFromTool() {
    MainSectionScrollMemory.WordToolReturn route = wordToolReturn;
    wordToolBackPosition = route != null && route.matches(page) ? route.position : null;
    try {
      go("vocab", "back");
    } finally {
      wordToolBackPosition = null;
    }
  }

  private void go(String p, String snd, boolean fromSwipe,
      MainSectionScrollMemory.WordToolReturn enteredFromWords) {
    sound(snd);
    if (page.equals("reader") && !p.equals("reader")) {
      clearSharedReaderInput();
      readerFromHome = false;
    }
    if ((page.equals("book") || page.equals("story")) && !p.equals("book") && !p.equals("story"))
      closeYomuVolume();
    if (!p.equals("settings") || pendingSettingsSearchTarget == null) settingsSearchReturn = null;
    if (page.equals(p) && !expanding && !editing && MainPageSwipe.orderOf(p) >= 0) return;
    View focus = getCurrentFocus();
    if (focus instanceof EditText && !p.equals("search"))
      ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
          .hideSoftInputFromWindow(focus.getWindowToken(), 0);
    if (!page.equals(p)) {
      if (page.equals("notes")) clearMemoUndo();
      wordToolReturn = enteredFromWords;
      if (p.equals("search")) previous = page;
      if (p.equals("search") || p.equals("dictionary")) query = "";
    }
    focusSearch = p.equals("search");
    if (!p.equals("settings") || !page.equals("settings")) settingsTopic = -1;
    if (p.equals("settings") && pendingSettingsSearchTarget != null)
      settingsTopic = pendingSettingsSearchTarget.topic;
    page = p;
    editing = false;
    expanding = false;
    render(fromSwipe);
  }

  private void render() {
    render(false);
  }

  private void render(boolean fromSwipe) {
    render(fromSwipe, null);
  }

  private void render(boolean fromSwipe, DrawerViewport<ComponentName> drawerViewport) {
    if (degraded) return;
    try {
      hideSearchKana();
      searchKanaLane = null;
      searchKanaEditor = null;
      searchKanaSystemOverride = false;
      renderContent(fromSwipe, drawerViewport);
    } catch (RuntimeException | LinkageError failure) {
      showStartupRecovery(failure);
    }
  }

  private boolean isDrawerRailOnRight() {
    return flag("drawerRailOnRight", false);
  }

  private void setDrawerRailOnRight(boolean right) {
    put("drawerRailOnRight", right);
  }

  private final MainSectionScrollMemory sectionScroll = new MainSectionScrollMemory();
  private MainSectionScrollMemory.Position rememberedDrawerPosition;
  private DrawerViewport<ComponentName> rememberedDrawerViewport;
  private ScrollView pendingSectionViewport;
  private MainSectionScrollMemory.Position pendingSectionPosition;
  private int pendingSectionInteraction;
  private boolean renderedReviewStarredOnly;
  private MainSectionScrollMemory.WordToolReturn wordToolReturn;
  private MainSectionScrollMemory.Position wordToolBackPosition;

  private MainSectionScrollMemory.Position mainSectionViewport() {
    if (scroll == null) return null;
    if (scroll == pendingSectionViewport && pendingSectionInteraction == drawerInteraction
        && scroll.getScrollY() == 0) return pendingSectionPosition;
    if (!scroll.isLaidOut()) return null;
    int y = scroll.getScrollY();
    View header = kanaRail == null ? null : kanaAnchors.get(kanaRail.selected);
    return new MainSectionScrollMemory.Position(y, header == null ? null : kanaRail.selected,
        header == null ? -1 : header.getTop(), kanaRail != null && kanaRail.requestedScrollY == y);
  }

  private void rememberMainSectionViewport(String oldPage) {
    if (scroll == pendingSectionViewport) return;
    MainSectionScrollMemory.Position position = mainSectionViewport();
    if (position == null) return;
    sectionScroll.remember(oldPage, renderedReviewStarredOnly, position);
    if ("apps".equals(oldPage)) {
      rememberedDrawerPosition = position;
      rememberedDrawerViewport = festivalDrawerWindow(getResources().getConfiguration()) ? captureDrawerViewport() : null;
    }
  }

  private void restoreMainSectionViewport(ScrollView current, MainSectionScrollMemory.Position saved) {
    pendingSectionViewport = current;
    pendingSectionPosition = saved;
    int interaction = pendingSectionInteraction = drawerInteraction;
    ViewTreeObserver observer = current.getViewTreeObserver();
    observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override public boolean onPreDraw() {
        (observer.isAlive() ? observer : current.getViewTreeObserver()).removeOnPreDrawListener(this);
        if (pendingSectionViewport != current) return true;
        pendingSectionViewport = null;
        pendingSectionPosition = null;
        if (scroll != current || expanding || drawerInteraction != interaction || current.getScrollY() != 0)
          return true;
        View header = kanaAnchors.get(saved.section);
        int target = saved.restoredY(header == null ? -1 : header.getTop());
        if (page.equals("apps") && rememberedDrawerPosition == saved && rememberedDrawerViewport != null)
          target = rememberedDrawerViewport.restoredScrollY(
              component -> drawerRowTop(body, component), target);
        current.scrollTo(0, target);
        int y = current.getScrollY();
        if (saved.railPinned && kanaRail != null && header != null
            && header.getBottom() > y && header.getTop() < y + current.getHeight()) {
          kanaRail.requestedScrollY = y;
          kanaRail.highlight(saved.section);
        }
        return true;
      }
    });
  }

  private void renderContent(boolean fromSwipe, DrawerViewport<ComponentName> drawerViewport) {
    updateRows = null;
    if (!onBackupSurface()) invalidateBackupPreview();
    LauncherDialog.dismissAll(this);
    resetViewMotion(body);
    retireFavoriteSlot();
    String oldPage = renderedPage;
    boolean oldPlayerExpanded = renderedPlayer;
    boolean changed = !oldPage.equals(page) || oldPlayerExpanded != expanding;
    boolean mainSectionSwap = !oldPage.equals(page) && !oldPlayerExpanded && !expanding
        && MainPageSwipe.isMainPage(oldPage) && MainPageSwipe.isMainPage(page);
    if (mainSectionSwap) rememberMainSectionViewport(oldPage);
    // A catalog refresh can replace the return view before it draws.
    boolean sameSection = !changed && (!page.equals("vocab")
        || renderedReviewStarredOnly == reviewStarredOnly);
    MainSectionScrollMemory.Position carriedSection = scroll != null
        && MainSectionScrollMemory.canCarryPending(sameSection, scroll == pendingSectionViewport,
            pendingSectionInteraction == drawerInteraction, scroll.getScrollY())
        ? pendingSectionPosition : null;
    pendingSectionViewport = null;
    pendingSectionPosition = null;
    int priorBackground = bg, priorAccent = accent;
    Typeface priorTypeface = uiTypeface;
    int y =
        scroll != null && renderedPage.equals(page) && renderedPlayer == expanding
                && pendingSavedWordJump == null
            ? scroll.getScrollY()
            : 0;
    renderedPage = page;
    renderedPlayer = expanding;
    cancelPendingSearch();
    clearSavedWordsFilter(pendingSavedWordsFilter);
    renderedMinute = Long.MIN_VALUE;
    palette();
    uiTypeface = flag(PIXEL_TYPEFACE, DEFAULT_PIXEL_TYPEFACE) ? pixelTypeface() : null;
    // Sections share the same playback dock. Keep its views, art, controls and progress
    // callbacks alive on a plain tab swap instead of rebuilding them on the swipe path.
    boolean reuseDock = changed && !oldPlayerExpanded && !expanding
        && MainPageSwipe.isMainPage(oldPage) && MainPageSwipe.isMainPage(page)
        && dock != null && navigation != null && dock.getParent() instanceof ViewGroup
        && priorBackground == bg && priorAccent == accent && priorTypeface == uiTypeface;
    date = weekday = season = dayPart = dailyLabel = practiceFlame = null;
    displayedWeekday = Long.MIN_VALUE;
    if (greet != null) greet.setAmbientActive(false);
    greet = null;
    dailySavedMark = null;
    dailyCard = null;
    dailyWordContent = null;
    if (!page.equals("home") || expanding) cancelDailyLookup();
    if (dailyTrain != null) dailyTrain.setMotionEnabled(false);
    dailyTrain = null;
    dailyTrainCard = null;
    libraryShelf = null;
    libraryList = null;
    ++yomuShelfGeneration;
    addEpubControl = null;
    clock = null;
    wifiRenderedFor = batteryRenderedFor = null;
    weatherMarker = localWeather = tokyoWeather = null;
    notchWifi = notchBattery = notchHeadphones = null;
    notchBatteryIcon = null;
    expandedTitle = expandedArtist = expandedGlyph = null;
    expandedArt = null;
    if (!reuseDock) {
      mediaTitle = mediaSub = null;
      prevButton = playButton = nextButton = null;
      mediaArt = null;
      mediaEqualizer = null;
      mediaGlyph = null;
      seek = null;
      seeking = false;
    }
    root = mainRoot();
    waveStatusLine = null;
    if (oledBlack) root.setBackgroundColor(bg);
    else root.setBackground(new ConsoleTextureDrawable(bg, accent,
        getResources().getDisplayMetrics().density));
    root.setPadding(0, dp(3), 0, 0);
    root.setFocusableInTouchMode(true);
    workspace = col();
    editorOverlayHost = null;
    shortcutUndoNotice = null;
    reviewStarUndoHost = null;
    reviewStarUndoNotice = null;
    memoScreen = null;
    ++memoFeedGeneration;
    memoUndoHost = null;
    landscapeHomeInsets = null;
    shortcutControls = landscapeSearchControls = null;
    if (page.equals("homeEditor") && !expanding) {
      editorOverlayHost = new FrameLayout(this);
      editorOverlayHost.addView(workspace, new FrameLayout.LayoutParams(-1, -1));
      root.addView(editorOverlayHost, new LinearLayout.LayoutParams(-1, 0, 1));
    } else if (page.equals("vocab") && !expanding && reviewStarredOnly) {
      reviewStarUndoHost = new FrameLayout(this);
      reviewStarUndoHost.addView(workspace, new FrameLayout.LayoutParams(-1, -1));
      root.addView(reviewStarUndoHost, new LinearLayout.LayoutParams(-1, 0, 1));
    } else root.addView(workspace, new LinearLayout.LayoutParams(-1, 0, 1));
    if (reviewStarUndoHost == null && pendingReviewStarUndo != null) clearReviewStarUndo();
    boolean fixedHome = page.equals("home") && !expanding;
    boolean showSavedWords = !expanding && page.equals("vocab");
    List<Lexicon.Word> wordSnapshot = showSavedWords
        ? savedWords.wordsForDisplay() : Collections.emptyList();
    Set<String> starredWords = showSavedWords ? savedWords.stars() : Collections.emptySet();
    if (showSavedWords && wordSnapshot.isEmpty()) reviewStarredOnly = false;
    renderedReviewStarredOnly = showSavedWords && reviewStarredOnly;
    if (!showSavedWords || wordSnapshot.isEmpty()) revealedReviewWords.clear();
    List<Lexicon.Word> visibleSavedWords = reviewStarredOnly
        ? SavedWordIndex.starredWords(wordSnapshot, starredWords) : wordSnapshot;
    boolean indexedWords = !visibleSavedWords.isEmpty();
    boolean indexedCatalog = indexedWords || (!expanding
        && (page.equals("apps") || page.equals("homeEditor")));
    boolean railOnRight = indexedCatalog && isDrawerRailOnRight();
    kanaRail = null;
    horizontalAppSelector = null;
    kanaAnchors.clear();
    Configuration windowConfig = getResources().getConfiguration();
    boolean landscapeConsole = fixedHome
        && (phoneLandscape(windowConfig) || compactLandscapeHome(windowConfig));
    boolean landscapeSearch = !expanding && page.equals("search")
        && windowConfig.orientation == Configuration.ORIENTATION_LANDSCAPE;
    boolean landscapeKotoba = showSavedWords
        && windowConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        && windowConfig.screenWidthDp >= 560;
    boolean landscapeShortcut = !expanding && ShortcutLandscapeLayout.useSplit(page,
        windowConfig.orientation == Configuration.ORIENTATION_LANDSCAPE, windowConfig.screenWidthDp, 0)
        && ShortcutLandscapeLayout.useSplit(page, true, windowConfig.screenWidthDp, drawerHorizontalInsetsDp());
    boolean festivalDrawer = festivalLandscapeDrawer(windowConfig);
    LinearLayout wordToolsLane = null;
    body = indexedCatalog || landscapeConsole || landscapeKotoba || landscapeShortcut ? col() : viewportColumn(fixedHome
        ? HomeWindowLayout.maxHomeWidth(windowConfig.screenWidthDp, windowConfig.screenHeightDp)
        : landscapeSearch ? 860 : 540);
    int margin = landscapeConsole || landscapeSearch ? 10 : gutter();
    body.setPadding(dp(indexedCatalog && !railOnRight ? 7 : margin),
        dp(fixedHome ? 3 : landscapeSearch || festivalDrawer ? 5 : 11),
        dp(railOnRight ? 7 : margin), dp(fixedHome || landscapeSearch ? 7 : 16));
    if (landscapeSearch) {
      landscapeSearchControls = viewportColumn(860);
      landscapeSearchControls.setOrientation(LinearLayout.HORIZONTAL);
      landscapeSearchControls.setGravity(Gravity.CENTER_VERTICAL);
      landscapeSearchControls.setBaselineAligned(false);
      landscapeSearchControls.setPadding(dp(10), dp(2), dp(10), dp(2));
      LinearLayout.LayoutParams headerBounds = lp(-1, -2);
      headerBounds.gravity = Gravity.CENTER_HORIZONTAL;
      workspace.addView(landscapeSearchControls, headerBounds);
      scroll = new ScrollView(this);
      scroll.setFillViewport(true);
      scroll.setVerticalScrollBarEnabled(false);
      workspace.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
      scroll.addView(body, new ScrollView.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));
    } else if (landscapeKotoba) {
      // Separate real viewports: the list keeps the global scroll/kana anchors, while the
      // category controls remain available in their own lane at large fonts or with the IME.
      LinearLayout lanes = row();
      lanes.setGravity(Gravity.TOP);
      lanes.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
      lanes.setBaselineAligned(false);
      lanes.setPadding(dp(8), dp(4), dp(8), dp(4));
      workspace.addView(lanes, lp(-1, -1));
      ScrollView toolsViewport = new ScrollView(this);
      toolsViewport.setFillViewport(true);
      toolsViewport.setVerticalScrollBarEnabled(false);
      wordToolsLane = col();
      wordToolsLane.setPadding(dp(8), dp(6), dp(8), dp(6));
      wordToolsLane.setBackground(menuSurface(12));
      toolsViewport.addView(wordToolsLane, new ScrollView.LayoutParams(-1, -2));
      lanes.addView(toolsViewport, new LinearLayout.LayoutParams(0, -1, .68f));
      gap(lanes, 8);

      LinearLayout results = row();
      results.setBaselineAligned(false);
      results.setBackground(menuSurface(12));
      lanes.addView(results, new LinearLayout.LayoutParams(0, -1, 1.32f));
      scroll = new ScrollView(this);
      scroll.setFillViewport(true);
      scroll.setClipToPadding(false);
      scroll.setVerticalScrollBarEnabled(false);
      body.setPadding(dp(indexedWords && !railOnRight ? 5 : 10), dp(6),
          dp(indexedWords && railOnRight ? 5 : 10), dp(9));
      if (indexedWords) {
        kanaRail = new KanaRail(true);
        LinearLayout.LayoutParams rail = lp(46, -1);
        rail.topMargin = dp(7);
        rail.bottomMargin = dp(5);
        if (!railOnRight) results.addView(kanaRail, rail);
        results.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1f));
        if (railOnRight) results.addView(kanaRail, rail);
      } else results.addView(scroll, lp(-1, -1));
      scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
    } else if (landscapeShortcut) {
      attachShortcutLanes(indexedCatalog, railOnRight);
    } else if (landscapeConsole) {
      // Fixed at ordinary phone dimensions. A short split/tall inset can make this
      // viewport smaller; keep all controls reachable rather than clipping the bottom row.
      body.setMinimumHeight(dp(HomeWindowLayout.PHONE_LANDSCAPE_HOME_MIN));
      scroll = new ScrollView(this);
      scroll.setFillViewport(true);
      scroll.setVerticalScrollBarEnabled(false);
      scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
      workspace.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
      scroll.addView(body, new ScrollView.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));
      landscapeHomeInsets = new LandscapeHomeInsets(root, scroll, dp(12), dp(6));
    } else if (fixedHome) {
      scroll = null;
      LinearLayout.LayoutParams viewport = new LinearLayout.LayoutParams(-1, -1);
      viewport.gravity = Gravity.CENTER_HORIZONTAL;
      workspace.addView(body, viewport);
    } else {
      scroll = new ScrollView(this);
      scroll.setFillViewport(true);
      scroll.setClipToPadding(false);
      scroll.setVerticalScrollBarEnabled(false);
      if (indexedCatalog) {
        LinearLayout sheet = viewportColumn(festivalDrawer ? 860 : 540);
        sheet.setOrientation(LinearLayout.HORIZONTAL);
        sheet.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        sheet.setBaselineAligned(false);
        sheet.setPadding(railOnRight ? 0 : dp(6), 0, railOnRight ? dp(6) : 0, 0);
        LinearLayout.LayoutParams panel = new LinearLayout.LayoutParams(-1, -1);
        panel.gravity = Gravity.CENTER_HORIZONTAL;
        workspace.addView(sheet, panel);
        kanaRail = new KanaRail(indexedWords);
        LinearLayout.LayoutParams rail = lp(46, -1);
        rail.topMargin = dp(7);
        rail.bottomMargin = dp(5);
        if (!railOnRight) sheet.addView(kanaRail, rail);
        sheet.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1f));
        if (railOnRight) sheet.addView(kanaRail, rail);
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
      } else {
        boolean memo = page.equals("notes") && !expanding;
        workspace.addView(scroll, memo ? new LinearLayout.LayoutParams(-1, 0, 1)
            : new LinearLayout.LayoutParams(-1, -1));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));
      }
    }
    if (expanding) expanded();
    else
      switch (page) {
        case "homeEditor":
          homeEditor();
          break;
        case "apps":
          appsPage();
          break;
        case "vocab":
          vocabPage(wordToolsLane, wordSnapshot, visibleSavedWords, starredWords);
          showReviewStarUndo();
          break;
        case "library":
          libraryPage();
          break;
        case "book":
        case "story":
          libraryReaderPage();
          break;
        case "settings":
          settingsPage();
          break;
        case "search":
          searchPage();
          break;
        case "notes":
          notesPage();
          break;
        case "dictionary":
          dictionaryPage();
          break;
        case "reader":
          readerPage();
          break;
        default:
          home();
      }
    // Only this private, default-off pilot changes the Search layout.
    if (page.equals("search") && searchKanaEditor != null) prepareSearchKanaLane(landscapeSearch);
    if (reuseDock) {
      ((ViewGroup) dock.getParent()).removeView(dock);
      root.addView(dock, lp(-1, -2));
      updateDockSelection();
    } else buildDock();
    if (landscapeSearch) dock.setVisibility(View.GONE);
    View windowContent = root;
    if (!expanding && MainPageSwipe.isMainPage(page)) {
      FrameLayout surface = new FrameLayout(this);
      if (fixedHome) surface.setBackgroundColor(bg);
      surface.addView(root, new FrameLayout.LayoutParams(-1, -1));
      notchHeadphones = newNotchIndicator(Gravity.CENTER_HORIZONTAL);
      Drawable headphones = getDrawable(R.drawable.ic_ui_headphones);
      if (headphones != null) {
        headphones = headphones.mutate();
        headphones.setTint(readableSecondary(accent, well, bg));
        headphones.setBounds(0, 0, dp(14), dp(14));
        SpannableString glyph = new SpannableString("\ufffc");
        glyph.setSpan(new ImageSpan(headphones, DynamicDrawableSpan.ALIGN_CENTER), 0, 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        notchHeadphones.setText(glyph);
      }
      updateHeadphoneLabel();
      surface.addView(notchHeadphones, new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
      weekday = newNotchIndicator(Gravity.CENTER_HORIZONTAL);
      weekday.setAccessibilityDelegate(WEEKDAY_EXAMINE_ACTION);
      weekday.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12);
      notchWifi = newNotchIndicator(Gravity.END);
      notchBattery = newNotchIndicator(Gravity.START);
      notchBatteryIcon = batteryIcon(notchBattery);
      notchBattery.setCompoundDrawablePadding(dp(4));
      notchBattery.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, notchBatteryIcon, null);
      surface.addView(weekday, new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
      surface.addView(notchWifi, new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
      surface.addView(notchBattery, new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
      if (PracticeFlame.showOnPage(flag(PracticeFlame.SHOW_PREF, false), page, expanding)) {
        TextView flame = practiceFlame = text("火", 14, muted);
        // Align the compact glyph with the two gauges; the plate has its own larger hit area.
        flame.setSingleLine();
        flame.setEllipsize(TextUtils.TruncateAt.END);
        flame.setAutoSizeTextTypeUniformWithConfiguration(11, 14, 1,
            android.util.TypedValue.COMPLEX_UNIT_DIP);
        flame.setIncludeFontPadding(false);
        flame.setGravity(Gravity.CENTER);
        press(flame, () -> togglePracticeToday(flame), "", null, null, null);
        inspectSetting(flame, "火", "ひ",
            "Practice flame. Tap to mark today’s practice; tap again to undo. The flame resets "
                + "at midnight in your Home city, or at device midnight if you haven’t chosen one.");
        surface.addView(flame, new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
        flame.setVisibility(View.GONE);
      }
      windowContent = surface;
    }
    attachInsets(root, dock);
    boolean reopenBeta = betaOpenWanted && betaEnabled();
    if (betaLayer != null) removeBetaLayer();
    setContentView(windowContent);
    if (reopenBeta) handler.post(() -> {
      if (!isDestroyed() && betaOpenWanted && betaEnabled() && betaLayer == null)
        showBetaPlayer(false);
    });
    applyCrtFilter();
    applySystemBars();
    root.requestApplyInsets();
    root.requestFocus();
    scheduleReleaseNotes();
    boolean searchArriving = changed && !oldPage.isEmpty() && page.equals("search") && motion();
    View searchEntry = landscapeSearch ? workspace : body;
    if (searchArriving) searchEntry.setTranslationY(-dp(landscapeSearch ? 22 : 44));
    else if (changed && !oldPage.isEmpty() && !page.equals("search"))
      enterPage(mainPageMotionTarget(page), oldPage, page, fromSwipe);
    updateAmbientMotion();
    ScrollView current = scroll;
    MainSectionScrollMemory.Position savedSection = pendingSavedWordJump != null ? null
        : wordToolBackPosition != null && page.equals("vocab") ? wordToolBackPosition
        : mainSectionSwap ? sectionScroll.recall(page, renderedReviewStarredOnly) : carriedSection;
    if (drawerViewport != null && current != null) restoreDrawerViewport(current, body, drawerViewport);
    else if (savedSection != null && savedSection.y > 0 && current != null)
      restoreMainSectionViewport(current, savedSection);
    else if (y > 0 && current != null && !renderingSetupReplayReturn) current.post(() -> {
      if (current == scroll) current.scrollTo(0, y);
    });
    updateDeviceIndicators();
    watchHeadphoneStatus();
    updateClock();
    syncPracticeFlame();
    // Render may enter/leave Home, switch city or change the appearance mode.
    handler.removeCallbacks(tick);
    syncMinuteTick();
    if (!reuseDock) updateMedia();
    Runnable openSearchKeyboard = null;
    if (page.equals("search") && focusSearch) {
      focusSearch = false;
      EditText e = searchEditor();
      if (e != null) {
        e.requestFocus();
        final boolean localEditor = e == searchKanaEditor;
        final int openGeneration = searchKanaOpenGeneration;
        openSearchKeyboard = () -> {
          if (!localEditor || openGeneration == searchKanaOpenGeneration) openSearchInput(e);
        };
        if (!searchArriving) e.postDelayed(openSearchKeyboard, 100L);
      }
    }
    if (searchArriving) {
      ViewPropertyAnimator animation = searchEntry.animate().translationY(0f).setDuration(MainPageSwipe.searchTransitionMs(phoneLandscape(getResources().getConfiguration()), true))
          .setInterpolator(SEARCH_DROP);
      if (openSearchKeyboard != null) animation.withEndAction(openSearchKeyboard);
      animation.start();
    }
  }

  private void home() {
    Configuration config = getResources().getConfiguration();
    boolean compactConsole = compactLandscapeHome(config);
    if (phoneLandscape(config) || compactConsole) {
      landscapeHome(compactConsole);
      return;
    }
    int height = config.screenHeightDp;
    boolean dual = HomeWindowLayout.spread(config.screenWidthDp, height);
    boolean tight = HomeWindowLayout.compact(height);
    boolean shortWide = shortWideWindow();
    int rhythm = tight ? 4 : 7;
    LinearLayout top = homeToolbar(tight);
    if (dual) {
      body.addView(top, lp(-1, 28));
      gap(body, rhythm);
    }
    LinearLayout left = body, right = body;
    if (dual) {
      LinearLayout spread = row();
      spread.setBaselineAligned(false);
      body.addView(spread, new LinearLayout.LayoutParams(-1, 0, 1));
      left = col();
      right = col();
      spread.addView(left, new LinearLayout.LayoutParams(0, -1, 1));
      gap(spread, rhythm);
      spread.addView(right, new LinearLayout.LayoutParams(0, -1, 1));
    }

    // Use spare portrait height for the date without squeezing pin space on short windows.
    int dateRoom = dual || height < 630 ? 0 : tight ? 5 : 10;
    FrameLayout scene = buildClockPanel(tight, dateRoom, dual ? null : top);
    left.addView(scene, lp(-1, shortWide ? 86 : (tight ? 100 : 112) + dateRoom));
    gap(left, rhythm);
    LinearLayout greetingPanel = buildGreetingPanel(tight);
    left.addView(greetingPanel, lp(-1, shortWide ? 47 : tight ? 54 : 63));
    gap(left, rhythm);
    addDailyCard(left, tight);
    if (left == right) gap(right, rhythm);

    attachHomeFavorites(right, tight, false);
    gap(right, tight ? 3 : 5);
    addQuickActions(right, tight);
    gap(right, tight ? 5 : 9);
    addHomeUtilities(right);
  }

  private void landscapeHome(boolean compactConsole) {
    // Two console windows share the same vertical footprint: information and scenery on
    // the left, favorites and direct controls on the right. Keep playback across the bottom.
    LinearLayout spread = row();
    spread.setBaselineAligned(false);
    spread.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    body.addView(spread, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout scene = col(), actionPane = row(), controls = col();
    actionPane.setGravity(Gravity.BOTTOM);
    actionPane.setBaselineAligned(false);
    spread.addView(scene, new LinearLayout.LayoutParams(0, -1, 1f));
    gap(spread, 12);
    spread.addView(actionPane, new LinearLayout.LayoutParams(0, -1, 1.30f));
    actionPane.addView(controls, new LinearLayout.LayoutParams(0, -1, 1f));

    // Fold brand and connectivity into the upper-left card. Its height can grow without
    // taking space from the independently measured favorite grid.
    View clockCard = buildClockPanel(true, 0, homeToolbar(true));
    scene.addView(clockCard, new LinearLayout.LayoutParams(-1, dp(98), 1f));
    LandscapeHomeInsets local = landscapeHomeInsets;
    if (local != null) local.add(clockCard, LandscapeHomeInsets.LEFT);
    gap(scene, 6);
    View greeting = buildGreetingPanel(true);
    scene.addView(greeting, lp(-1, 48));
    if (local != null) local.add(greeting, LandscapeHomeInsets.LEFT);
    gap(scene, 6);
    addDailyCard(scene, true, 1f);

    // In the shortest phone windows the dock takes a substantial share of height.
    // Place the entire original utility row at the start, before weighted favorites.
    if (compactConsole) {
      addHomeUtilities(controls);
      gap(controls, 4);
    }
    attachHomeFavorites(controls, true, true);
    gap(controls, 4);
    addQuickActions(controls, true, 48);
    if (compactConsole) return; // Keep the single visible utility row above the app tray.
    gap(controls, 8);
    View utilityGap = controls.getChildAt(controls.getChildCount() - 1);
    LinearLayout bottomUtilities = col();
    controls.addView(bottomUtilities, lp(-1, -2));
    addHomeUtilities(bottomUtilities);

    // Choose the rail using actual safe width, not display width or assumptions about
    // whether WindowInsets reports a cutout on the left or on the right.
    actionPane.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override public boolean onPreDraw() {
        if (actionPane.getWidth() == 0) return true;
        ViewTreeObserver observer = actionPane.getViewTreeObserver();
        if (observer.isAlive()) observer.removeOnPreDrawListener(this);
        float density = getResources().getDisplayMetrics().density;
        if (!HomeWindowLayout.landscapeThumbRail((int) (actionPane.getWidth() / density))) return true;
        controls.removeView(utilityGap);
        controls.removeView(bottomUtilities);
        gap(actionPane, 8);
        LinearLayout rail = col();
        actionPane.addView(rail, lp(76, -2));
        addHomeUtilities(rail, true);
        return false; // Draw only after the favorites and right-edge buttons are remeasured.
      }
    });
  }

  private void attachHomeFavorites(LinearLayout parent, boolean tight, boolean landscape) {
    favoriteSlot = col();
    favoriteSlot.setGravity(Gravity.TOP);
    favoriteSlot.setPadding(0, dp(3), 0, 0);
    favoriteHeight = favoriteWidth = 0;
    compactFavorites = tight;
    landscapeFavorites = landscape;
    parent.addView(favoriteSlot, new LinearLayout.LayoutParams(-1, 0, 1f));
    LinearLayout slot = favoriteSlot;
    favoritePreDraw = () -> {
      if (slot != favoriteSlot || expanding || !page.equals("home")) return true;
      int actualHeight = slot.getHeight(), actualWidth = slot.getWidth();
      if (actualHeight <= 0 || actualWidth <= 0
          || (favoriteHeight == actualHeight && favoriteWidth == actualWidth)) return true;
      favoriteHeight = actualHeight;
      favoriteWidth = actualWidth;
      // Install the measured tray before drawing. Never show a temporary one-row guess
      // or post a refill into a later frame of an animation.
      fillFavorites(0);
      slot.requestLayout();
      return false; // Lay out the new children before displaying this frame.
    };
    slot.getViewTreeObserver().addOnPreDrawListener(favoritePreDraw);
  }

  private void addHomeUtilities(LinearLayout parent) {
    addHomeUtilities(parent, false);
  }

  private void addHomeUtilities(LinearLayout parent, boolean rail) {
    LinearLayout actions = rail ? col() : row();
    boolean tokyo = flag("tokyo", false);
    String editHelp = phoneLandscape(getResources().getConfiguration())
        ? "ホーム編集 · Edit Home to add or remove favorites"
        : "ホーム編集 · Edit Home screen";
    TextView edit = miniButton("編集", "へんしゅう", editHelp, () -> go("homeEditor", "open"));
    HomeWeather.City home = homeCity();
    boolean cityClock = savedHomeCity() != null || AppearanceMode.DAY_NIGHT.equals(get("mode", AppearanceMode.DEFAULT));
    String localName = cityClock ? home.japanese : "現地";
    String localReading = cityClock ? home.reading : "げんち";
    String localEnglish = cityClock ? home.english : "local";
    String zoneName = tokyo ? "東京" : localName;
    String zoneReading = tokyo ? "とうきょう" : localReading;
    String zoneHelp = tokyo ? "Tokyo time. Tap for " + localEnglish + " time."
        : localEnglish + " time. Tap for Tokyo time.";
    TextView zone = miniButton(zoneName, zoneReading,
        zoneName + " · " + zoneHelp + " Hold for the world clock.", () -> {
          put("tokyo", !flag("tokyo", false));
          render();
        });
    zone.setTag("worldClockOpener");
    setExamine(zone, v -> {
      sound("open");
      showWorldClockPicker(v, null);
      return true;
    });
    zone.setAccessibilityDelegate(examineAction("世界時計 · World clock options"));
    TextView settings = miniButton("設定", "せってい", "設定 · Settings",
        () -> go("settings", "open"));
    addHomeUtilityIcon(edit, R.drawable.ic_ui_edit);
    addHomeUtilityIcon(zone, R.drawable.ic_ui_time_zone);
    addHomeUtilityIcon(settings, R.drawable.ic_ui_settings);
    // Give unrelated actions separate targets without the visual weight of three cards.
    for (TextView control : new TextView[] {edit, zone, settings}) {
      if (actions.getChildCount() > 0) gap(actions, rail ? 6 : 12);
      // Keep the full touch target, but drop the framed-card look for secondary tools.
      control.setBackground(new android.graphics.drawable.InsetDrawable(
          controlSurface(recessShell(dp(9), dp(1), well, well, well)), 0, dp(5), 0, dp(5)));
      control.setPadding(dp(3), 0, dp(3), 0);
      actions.addView(control, rail ? lp(-1, 48) : new LinearLayout.LayoutParams(0, -1, 1));
    }
    parent.addView(actions, lp(-1, rail ? -2 : 48));
  }

  private static final class ClockCityOrder {
    static final List<HomeWeather.City> ALL;
    static {
      List<HomeWeather.City> sorted = new ArrayList<>(HomeWeather.City.homeChoices());
      sorted.sort(java.util.Comparator.comparing(city -> city.english));
      ALL = Collections.unmodifiableList(sorted);
    }
  }

  private static final class ClockRotation {
    final WorldClockMap.Selection selection;
    final List<HomeWeather.City> rows;
    final HomeWeather.City first, focusedCity;
    final int offset, focusRole;

    ClockRotation(WorldClockMap.Selection selection, List<HomeWeather.City> rows,
        HomeWeather.City first, int offset, int focusRole, HomeWeather.City focusedCity) {
      this.selection = selection;
      this.rows = rows;
      this.first = first;
      this.offset = offset;
      this.focusRole = focusRole;
      this.focusedCity = focusedCity;
    }
  }

  // Only transfers an open preview to this activity's replacement views, never to preferences.
  private java.util.function.Supplier<ClockRotation> snapshotWorldClock;

  private void showWorldClockPicker(View opener, ClockRotation restored) {
    Configuration configuration = getResources().getConfiguration();
    boolean wide = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE;
    String mode = get("mode", AppearanceMode.DEFAULT);
    ZoneId deviceZone = ZoneId.systemDefault();
    DateTimeFormatter previewDate = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH);
    class Console extends LinearLayout {
      final LinearLayout maps = col(), choices = col();
      final TextView time = fitText("", 26, 16, 1, fg);
      final TextView subtitle = fitText("", 13, 10, 1, muted);
      final TextView weatherNote = fitText("", 12, 10, 1, muted);
      final TextView zoneLabel = fitText("", 11, 9, 1, muted);
      final TextView home, tokyo, listMode;
      final ListView cities = new ListView(MainActivity.this);
      final WorldClockPixelView map;
      final LinearLayout.LayoutParams mapSize;
      final ClockCities adapter = new ClockCities();
      WorldClockMap.Selection selection = new WorldClockMap.Selection(savedHomeCity(), flag("tokyo", false));
      WorldClockMap.Selection shown;
      List<HomeWeather.City> rows = ClockCityOrder.ALL;
      boolean compactCaption;
      String previewDescription = "";

      Console() {
        super(MainActivity.this);
        setOrientation(wide ? HORIZONTAL : VERTICAL);
        setTag("worldClockConsole");
        setPadding(dp(2), dp(6), dp(2), dp(2));
        home = miniButton("現地", "げんち", "現地 · Preview Home time",
            () -> update(selection.source(false)));
        tokyo = miniButton("東京", "とうきょう", "東京 · Preview Tokyo time",
            () -> update(selection.source(true)));
        LinearLayout sources = row();
        sources.addView(home, new LinearLayout.LayoutParams(0, dp(48), 1));
        gap(sources, 6);
        sources.addView(tokyo, new LinearLayout.LayoutParams(0, dp(48), 1));
        int ocean = oledBlack ? Color.BLACK : well;
        map = new WorldClockPixelView(MainActivity.this, ocean, blend(ocean, muted, .52f),
            blend(ocean, muted, .22f), readableSecondary(accent, ocean, well), fg,
            pins -> performWithFeedback("select", () -> {
              if (pins.size() == 1) {
                HomeWeather.City pin = pins.get(0);
                listMode(ClockCityOrder.ALL);
                update(selection.pin(pin));
                reveal(pin);
              } else listMode(pins);
            }));
        map.setTag("worldClockMap");
        mapSize = wide ? new LinearLayout.LayoutParams(-1, 0, 1) : lp(-1, 110);
        maps.addView(map, mapSize);
        LinearLayout display = col();
        display.setPadding(dp(7), dp(2), dp(7), dp(2));
        time.setPadding(0, 0, 0, 0);
        time.setTextColor(readableSecondary(accent, bg, well));
        time.setContentDescription("Preview local time");
        display.addView(time, lp(-1, 33));
        display.addView(subtitle, lp(-1, 21));
        display.addView(zoneLabel, lp(-1, 16));
        weatherNote.setVisibility(wide ? INVISIBLE : GONE);
        display.addView(weatherNote, lp(-1, 18));
        maps.addView(display, lp(-1, -2));
        display.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        listMode = miniButton("全都市", "ぜんとし", "都市一覧 · All cities", () -> {
          listMode(ClockCityOrder.ALL);
          reveal(selection.previewHome);
        });
        listMode.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        listMode.setPadding(dp(6), 0, dp(6), 0);
        listMode.setTag("worldClockListMode");
        cities.setTag("worldClockCities");
        cities.setDivider(new android.graphics.drawable.ColorDrawable((muted & 0xffffff) | 0x44000000));
        cities.setDividerHeight(dp(1));
        cities.setPadding(0, 0, 0, 0);
        cities.setCacheColorHint(Color.TRANSPARENT);
        cities.setItemsCanFocus(true);
        cities.setAdapter(adapter);
        if (wide) {
          addView(maps, new LinearLayout.LayoutParams(0, -1, 1.16f));
          LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -1, 1);
          right.setMarginStart(dp(12));
          addView(choices, right);
          choices.addView(sources, lp(-1, 48));
          choices.addView(listMode, lp(-1, 48));
          choices.addView(cities, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
          addView(sources, lp(-1, 48));
          addView(maps, lp(-1, -2));
          addView(listMode, lp(-1, 48));
          addView(cities, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        update(restored == null ? selection : restored.selection);
        if (restored != null) {
          listMode(restored.rows);
          int anchor = rows.indexOf(restored.first);
          if (anchor >= 0) cities.setSelectionFromTop(anchor, restored.offset);
        }
      }

      ClockRotation forRotation() {
        View first = cities.getChildAt(0);
        View focused = findFocus();
        int role = focused == home ? 1 : focused == tokyo ? 2 : focused == listMode ? 3 : 0;
        HomeWeather.City focusedCity = focused != null && focused.getTag() instanceof HomeWeather.City
            ? (HomeWeather.City) focused.getTag() : null;
        return new ClockRotation(selection, rows,
            first != null && first.getTag() instanceof HomeWeather.City
                ? (HomeWeather.City) first.getTag() : null, first == null ? 0 : first.getTop(),
            role, focusedCity);
      }

      @Override protected void onMeasure(int width, int height) {
        boolean exact = MeasureSpec.getMode(height) == MeasureSpec.EXACTLY;
        int budget = MeasureSpec.getSize(height);
        if (wide) {
          // In short landscape, spend decorative gaps before clipping a city target.
          int top = dp(6), bottom = dp(2);
          if (exact) {
            int row = dp(48) + cities.getDividerHeight();
            int spare = Math.max(0, budget - 2 * dp(48) - row);
            bottom = Math.min(bottom, spare);
            top = Math.min(top, spare - bottom);
          }
          if (getPaddingTop() != top || getPaddingBottom() != bottom) {
            setPadding(getPaddingLeft(), top, getPaddingRight(), bottom);
          }
        } else if (exact) {
          // Reserve one full city row after real round-to-pixel chrome and list divider.
          int base = getPaddingTop() + getPaddingBottom() + 2 * dp(48)
              + 2 * dp(2) + dp(33) + dp(21);
          // Always reserve both auxiliary lines when shown so preview taps never resize the map.
          int extra = dp(16) + dp(18);
          int city = dp(48) + cities.getDividerHeight();
          boolean compact = WorldClockMap.compactPortraitCaption(budget, base, extra, city, dp(42));
          if (compact != compactCaption) {
            compactCaption = compact;
            applyClockCaption();
          }
          mapSize.height = WorldClockMap.portraitMapHeight(budget,
              base + (compactCaption ? 0 : extra), city, dp(142));
        }
        super.onMeasure(width, height);
      }

      void listMode(List<HomeWeather.City> requested) {
        if (rows.equals(requested)) return;
        rows = requested;
        boolean nearby = rows != ClockCityOrder.ALL;
        listMode.setText(nearby ? "近くの都市 · Nearby   ›   All" : "全都市 · All cities");
        listMode.setContentDescription(nearby
            ? "近くの都市 · Nearby cities. Tap to show all cities." : "都市一覧 · All cities");
        adapter.notifyDataSetChanged();
        cities.setSelectionFromTop(0, 0);
      }

      void reveal(HomeWeather.City pin) {
        int item = rows.indexOf(pin);
        if (item >= 0 && (item < cities.getFirstVisiblePosition() || item > cities.getLastVisiblePosition()))
          cities.setSelectionFromTop(item, 0);
      }

      void update(WorldClockMap.Selection next) {
        if (shown != null && next.previewHome == shown.previewHome && next.tokyo == shown.tokyo) return;
        selection = next;
        if (next.sourceButtonsChanged(shown)) {
          updateWorldClockSource(home, "現地 · Home", !next.tokyo);
          updateWorldClockSource(tokyo, "東京 · Tokyo", next.tokyo);
        }
        shown = next;
        HomeWeather.City pin = next.shownPin(mode);
        map.select(pin);
        ZoneId zone = next.zone(mode, deviceZone);
        ZonedDateTime now = ZonedDateTime.now(zone);
        String clock = HOME_CLOCK_TIME.format(now);
        time.setText(clock);
        String source = pin == null ? "端末 · Device" : pin.japanese + " · " + pin.english;
        String date = previewDate.format(now);
        previewDescription = source + " " + clock + ", " + date;
        subtitle.setText(source + "  /  " + date);
        zoneLabel.setText(zone.getId());
        boolean weatherChanges = !next.tokyo && next.previewHome != null
            && next.previewHome != next.originalHome;
        weatherNote.setText(weatherChanges ? "Home weather will use " + next.previewHome.english : "");
        applyClockCaption();
        // Don't rebind, re-sort or jump the list on each tap. Update only changed visible rows.
        for (int i = 0; i < cities.getChildCount(); i++) {
          View child = cities.getChildAt(i);
          if (child instanceof TextView && child.getTag() instanceof HomeWeather.City)
            adapter.mark((TextView) child, (HomeWeather.City) child.getTag());
        }
      }

      void applyClockCaption() {
        boolean weatherChanges = weatherNote.length() != 0;
        zoneLabel.setVisibility(compactCaption ? GONE : VISIBLE);
        // Landscape gives the map the remaining height. Reserve this caption slot so
        // a pending selection cannot move the pins or invalidate the static map layer.
        weatherNote.setVisibility(compactCaption ? GONE
            : weatherChanges ? VISIBLE : wide ? INVISIBLE : GONE);
        time.setContentDescription(compactCaption ? previewDescription + ", " + zoneLabel.getText()
            + (weatherChanges ? ". " + weatherNote.getText() : "") : previewDescription);
      }

      class ClockCities extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public HomeWeather.City getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return getItem(i).ordinal(); }
        @Override public boolean hasStableIds() { return true; }
        @Override public View getView(int i, View old, ViewGroup parent) {
          final TextView item;
          if (old instanceof TextView) item = (TextView) old;
          else {
            item = fitText("", 16, 12, 1, fg);
            item.setLayoutParams(new AbsListView.LayoutParams(-1, dp(48)));
            item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            item.setPadding(dp(9), 0, dp(8), 0);
            item.setFocusable(true);
            item.setOnClickListener(v -> {
              if (v.getTag() instanceof HomeWeather.City) performWithFeedback("select",
                  () -> update(selection.pin((HomeWeather.City) v.getTag())));
            });
          }
          HomeWeather.City city = getItem(i);
          if (old == null || item.getTag() != city) {
            item.setTag(city);
            item.setText(city.japanese + " · " + city.english);
            explainLabel(item, city.japanese, city.reading, city.english);
            item.setActivated(false);
            item.setBackground(controlSurface(utilityPlate(true)));
            item.setContentDescription(city.japanese + " · " + city.english);
          }
          mark(item, city);
          return item;
        }
        void mark(TextView item, HomeWeather.City city) {
          boolean activeCity = selection.shownPin(mode) == city;
          // ListView owns selected/focus state and can reset it on every layout.
          if (item.isActivated() == activeCity) return;
          item.setActivated(activeCity);
          item.setBackground(controlSurface(activeCity ? selectedPlate() : utilityPlate(true)));
          item.setContentDescription(city.japanese + " · " + city.english
              + (activeCity ? " · 選択中 · Selected" : ""));
        }
      }
    }
    Console console = new Console();
    LauncherDialog.Builder clock = dialogBuilder().returnFocusTo(opener).setView(console)
        .fitPane(wide ? 760 : 438, wide ? 430 : 620).inlineActions()
        .setNegativeButton("戻る · Cancel", null)
        .setPositiveButton("適用 · Apply", (dialog, which) -> {
          WorldClockMap.Selection selection = console.selection;
          HomeWeather.City home = selection.homeToApply();
          boolean changeCity = home != savedHomeCity() && home != null;
          if (!changeCity && selection.tokyo == flag("tokyo", false)) return;
          SharedPreferences.Editor prefsEdit = prefs.edit().putBoolean("tokyo", selection.tokyo);
          if (changeCity) prefsEdit.putString(HomeWeather.City.HOME_PREF, home.id);
          prefsEdit.apply();
          render();
        });
    LauncherDialog presented = clock.setTitle("世界時計 · World clock").create()
        .show(dialogueTop(), well, edge, fg, accent, false);
    if (!presented.isTopPresented()) return;
    java.util.function.Supplier<ClockRotation> owner =
        () -> presented.isTopPresented() ? console.forRotation() : null;
    snapshotWorldClock = owner;
    console.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
      @Override public void onViewAttachedToWindow(View view) {}
      @Override public void onViewDetachedFromWindow(View view) {
        if (snapshotWorldClock == owner) snapshotWorldClock = null;
        view.removeOnAttachStateChangeListener(this);
      }
    });
    if (restored != null && (restored.focusRole != 0 || restored.focusedCity != null)) {
      ViewTreeObserver observer = console.getViewTreeObserver();
      observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
        @Override public boolean onPreDraw() {
          (observer.isAlive() ? observer : console.getViewTreeObserver()).removeOnPreDrawListener(this);
          if (snapshotWorldClock != owner || !presented.isTopPresented()) return true;
          View focus = restored.focusRole == 1 ? console.home : restored.focusRole == 2 ? console.tokyo
              : restored.focusRole == 3 ? console.listMode
              : console.cities.findViewWithTag(restored.focusedCity);
          if (focus != null) focus.requestFocus();
          return true;
        }
      });
    }
  }

  private void updateWorldClockSource(TextView button, String label, boolean selected) {
    button.setSelected(selected);
    button.setText(selected ? "✓ " + label : label);
    button.setContentDescription(selected ? label + " · 選択中 · Selected" : label);
    button.setBackground(controlSurface(selected ? selectedPlate() : utilityPlate(true)));
  }

  private void addHomeUtilityIcon(TextView button, int iconResource) {
    Drawable glyph = getDrawable(iconResource);
    if (glyph == null) return;
    glyph = glyph.mutate();
    glyph.setTint(accent);
    int size = dp(12);
    glyph.setBounds(0, 0, size, size);
    SpannableStringBuilder caption = new SpannableStringBuilder("\ufffc\u2009");
    caption.append(button.getText());
    caption.setSpan(new ImageSpan(glyph, DynamicDrawableSpan.ALIGN_CENTER),
        0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    button.setText(caption);
  }

  private LinearLayout homeToolbar(boolean compact) {
    LinearLayout top = row();
    TextView brand = text("彦星", compact ? 13 : 14, accent);
    if (uiTypeface == null)
      brand.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    brand.setLetterSpacing(.13f);
    explainLabel(brand, "彦星", "ひこぼし", "Hikoboshi launcher. " + SearchGestureTip.GESTURES);
    brand.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    brand.setAccessibilityDelegate(new View.AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(View host,
          android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
            R.id.home_search_action, "検索 · Search"));
      }

      @Override public boolean performAccessibilityAction(View host, int action, Bundle arguments) {
        if (action == R.id.home_search_action) {
          markSearchGestureTipHandled();
          go("search", "open");
          return true;
        }
        return super.performAccessibilityAction(host, action, arguments);
      }
    });
    top.addView(brand, lp(-2, -1));
    return top;
  }

  private FrameLayout buildClockPanel(boolean compact, int dateRoom, LinearLayout toolbar) {
    ConsoleShellDrawable clockFace = recessShell(dp(compact ? 12 : 14),
        dp(1), well, bg, insetRim());
    FrameLayout scene = new FrameLayout(this) {
      @Override protected void dispatchDraw(android.graphics.Canvas canvas) {
        // Clip the landscape to the new silhouette even before arbitrary outline clipping
        // support; keep the rim uncovered.
        int saved = canvas.save();
        clockFace.clipToInnerFace(canvas);
        super.dispatchDraw(canvas);
        canvas.restoreToCount(saved);
      }
    };
    scene.setBackground(clockFace);
    if (!oledBlack) scene.addView(new HorizonView(), new FrameLayout.LayoutParams(-1, -1));
    LinearLayout panel = col();
    panel.setPadding(dp(11), dp(3), dp(10), dp(3));
    scene.addView(panel, new FrameLayout.LayoutParams(-1, -1));
    if (toolbar != null) panel.addView(toolbar, lp(-1, 24));
    LinearLayout calendar = row();
    calendar.setBaselineAligned(false);
    calendar.setPadding(dp(1), 0, 0, 0);
    panel.addView(calendar, new LinearLayout.LayoutParams(-1, 0, 1));

    LinearLayout dateGroup = col();
    dateGroup.setGravity(Gravity.CENTER_VERTICAL);
    date = fitText("", (compact ? 26 : 32) + dateRoom / 2, 14, 1, fg);
    if (uiTypeface == null)
      date.setTypeface(Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 600, false));
    date.setGravity(Gravity.CENTER_VERTICAL);
    dateGroup.addView(date, lp(-1, (compact ? 37 : 43) + dateRoom));
    LinearLayout dateDetails = row();
    dateDetails.setGravity(Gravity.CENTER_VERTICAL);
    season = fitText("", 15, 11, 1, accent);
    season.setGravity(Gravity.CENTER_VERTICAL);
    season.setPaddingRelative(dp(2), 0, 0, 0);
    season.setContentDescription("季節 · Season");
    dateDetails.addView(season, new LinearLayout.LayoutParams(0, -1, 1));
    gap(dateDetails, 3);
    TextView marker = dayPart = fitText("", 15, 11, 1, accent);
    marker.setGravity(Gravity.CENTER_VERTICAL);
    marker.setPaddingRelative(dp(2), 0, 0, 0);
    dateDetails.addView(marker, new LinearLayout.LayoutParams(0, -1, 1));
    gap(dateDetails, 3);
    weatherMarker = fitText("—", 15, 11, 1, readableSecondary(muted, well, bg));
    weatherMarker.setGravity(Gravity.CENTER_VERTICAL);
    weatherMarker.setPaddingRelative(dp(2), 0, 0, 0);
    weatherMarker.setContentDescription("天気 · Weather unavailable");
    explainLabel(weatherMarker, "天気", "てんき", "Weather");
    dateDetails.addView(weatherMarker, new LinearLayout.LayoutParams(0, -1, 1));
    Runnable dayPartHelp = () -> {
      DayPart part = DayPart.at((lastTime == null ? now() : lastTime).getHour());
      definition(marker, part.kanji, part.reading, part.meaning, null);
    };
    press(marker, dayPartHelp, "open", null, null, null);
    setExamine(marker, v -> { sound("open"); dayPartHelp.run(); return true; });
    dateGroup.addView(dateDetails, lp(-1, compact ? 26 : 29));
    calendar.addView(dateGroup, new LinearLayout.LayoutParams(0, -1, 1));
    gap(calendar, 10);

    LinearLayout clockGroup = col();
    clock = new SegmentClockView(this);
    clock.setColonPulseEnabled(active && motion());
    clock.setTextColor(readableSecondary(blend(accent, fg, .28f), well, bg));
    clock.setPadding(0, dp(3), dp(1), dp(2));
    clock.setContentDescription("時刻 · Time");
    clockGroup.addView(clock, new LinearLayout.LayoutParams(-1, 0, 1));

    LinearLayout temperatures = row();
    temperatures.setGravity(Gravity.CENTER_VERTICAL);
    temperatures.setBaselineAligned(false);
    HomeWeather.City home = homeCity();
    localWeather = fitText(home.shortName + " —", compact ? 10 : 12, 8, 1, muted);
    localWeather.setGravity(Gravity.CENTER);
    localWeather.setPadding(dp(2), 0, dp(2), 0);
    localWeather.setContentDescription(home.english + " temperature unavailable");
    explainLabel(localWeather, home.japanese, home.reading, home.english + " temperature in degrees Celsius");
    temperatures.addView(localWeather, new LinearLayout.LayoutParams(0, -1, 1));
    gap(temperatures, 5);
    tokyoWeather = fitText("東京 —", compact ? 10 : 12, 8, 1, muted);
    tokyoWeather.setGravity(Gravity.CENTER);
    tokyoWeather.setPadding(dp(2), 0, dp(2), 0);
    tokyoWeather.setContentDescription("Tokyo temperature unavailable");
    explainLabel(tokyoWeather, "東京", "とうきょう", "Tokyo temperature in degrees Celsius");
    temperatures.addView(tokyoWeather, new LinearLayout.LayoutParams(0, -1, 1));
    clockGroup.addView(temperatures, lp(-1, compact ? 17 : 20));
    calendar.addView(clockGroup, new LinearLayout.LayoutParams(0, -1, 1));
    Runnable seasonHelp = () -> {
      Lexicon.Word word = Lexicon.get(homeSeason(now()));
      if (word != null) definition(season, word);
    };
    press(season, seasonHelp, "open", null, null, null);
    setExamine(season, v -> { sound("open"); seasonHelp.run(); return true; });
    return scene;
  }

  private LinearLayout buildGreetingPanel(boolean compact) {
    LinearLayout panel = col();
    // The background can still be held by touch, but isn't a second reader focus target.
    panel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    greetingOffset = -1;
    panel.setBackground(recessShell(dp(9), dp(1),
        oledBlack ? Color.BLACK : blend(well, bg, .14f), bg, insetRim()));
    panel.setPadding(dp(10), dp(4), dp(10), dp(4));
    LinearLayout header = row();
    TextView caption = text(show("ご挨拶", "ごあいさつ"), 11, readableSecondary(accent, well, bg));
    caption.setAccessibilityHeading(true);
    caption.setSingleLine();
    caption.setLetterSpacing(.03f);
    explainLabel(caption, "ご挨拶", "ごあいさつ", "Greeting");
    header.addView(caption, new LinearLayout.LayoutParams(0, -1, 1));
    TextView hint = text("長押しで英訳", 10, readableSecondary(muted, well, bg));
    hint.setSingleLine();
    explainLabel(hint, "長押しで英訳", "ながおしでえいやく", "Hold for the English translation");
    header.addView(hint, lp(-2, -1));
    panel.addView(header, lp(-1, 15));
    GreetingTickerView ticker = styleText(new GreetingTickerView(this), "", compact ? 16 : 19, fg);
    greet = ticker;
    fitText(ticker, compact ? 16 : 19, 11, 2);
    ticker.setLineSpacing(dp(1), 1);
    ticker.setTickerPreferred(flag("motion", true));
    panel.addView(ticker, new LinearLayout.LayoutParams(-1, 0, 1f));
    View.OnLongClickListener explain = v -> {
      int wordOffset = v == greet ? greetingOffset : -1;
      greetingOffset = -1;
      showGreetingHelp(wordOffset);
      return true;
    };
    setExamine(panel, explain);
    // Leave the node's own text intact so assistive technology reads the current greeting.
    // Label its actions separately instead of substituting instructions for the greeting.
    greet.setAccessibilityDelegate(new View.AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(
          View host, android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction click =
            android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK;
        android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction hold =
            android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK;
        info.removeAction(click);
        info.removeAction(hold);
        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
            click.getId(), "別の挨拶 · Another greeting"));
        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
            hold.getId(), "英訳 · English meaning"));
      }

      @Override public boolean performAccessibilityAction(View host, int action, Bundle arguments) {
        if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK)
          greetingOffset = -1; // Accessibility actions don't point at a particular word.
        return super.performAccessibilityAction(host, action, arguments);
      }
    });
    greet.setSoundEffectsEnabled(false);
    greet.setTag(R.id.examine_touch_custom, true);
    greet.setOnTouchListener((v, e) -> {
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
        ticker.holdPosition(true);
        greetingOffset = ticker.greetingOffsetAt(e.getX(), e.getY());
      } else if (e.getActionMasked() == MotionEvent.ACTION_UP
          || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
        greetingOffset = -1;
        ticker.holdPosition(false);
      }
      return examineTouch.onTouch(v, e);
    });
    setExamine(greet, explain);
    greet.setOnClickListener(v -> {
      salt++;
      lastGreeting = "";
      updateClock();
      sound("navigate");
    });
    return panel;
  }

  private TextView fitText(CharSequence value, int preferred, int floor, int lines, int color) {
    return fitText(text(value, preferred, color), preferred, floor, lines);
  }

  private <T extends TextView> T fitText(T v, int preferred, int floor, int lines) {
    v.setMaxLines(lines);
    v.setEllipsize(TextUtils.TruncateAt.END);
    v.setAutoSizeTextTypeUniformWithConfiguration(floor, preferred, 1,
        android.util.TypedValue.COMPLEX_UNIT_SP);
    return v;
  }

  private TextView miniButton(String title, String kana, String description, Runnable action) {
    String guide = englishGuides() ? EnglishGuide.caption(title, description) : "";
    TextView v = fitText(guide.isEmpty() ? show(title, kana) : englishGuideText(title, guide, muted),
        15, 9, 1, fg);
    v.setGravity(Gravity.CENTER);
    v.setPadding(dp(3), 0, dp(3), 0);
    v.setBackground(controlSurface(utilityPlate(true)));
    v.setContentDescription(description);
    press(v, action, "select", title, kana, description.substring(description.indexOf('·') + 1).trim());
    return v;
  }

  private void retireFavoriteSlot() {
    if (favoriteInlineOrder != null) favoriteInlineOrder.clear();
    favoriteInlineOrder = null;
    favoritesShine.reset();
    if (favoriteSlot != null && favoritePreDraw != null) {
      ViewTreeObserver observer = favoriteSlot.getViewTreeObserver();
      if (observer.isAlive()) observer.removeOnPreDrawListener(favoritePreDraw);
    }
    resetViewMotion(favoriteTiles);
    favoriteSlot = null;
    favoriteTiles = null;
    favoritePreDraw = null;
  }

  private FavoriteInlineOrder favoriteInlineOrder, favoriteGripOwner;

  private static final class FavoriteDragTile {
    final AppEntry app;
    final LinearLayout row;
    final FrameLayout tile;
    final TextView action;
    final View grip;
    final int gridCell;
    final Rect bounds = new Rect();

    FavoriteDragTile(AppEntry app, LinearLayout row, FrameLayout tile, TextView action, View grip,
        int gridCell) {
      this.app = app;
      this.row = row;
      this.tile = tile;
      this.action = action;
      this.grip = grip;
      this.gridCell = gridCell;
    }
  }

  /** Grip-owned local gesture. An ordinary tile touch never enters this controller. */
  private final class FavoriteInlineOrder {
    final LinearLayout tray;
    final int slots, count, renderedEnd, columns;
    final boolean grid;
    final List<FavoriteDragTile> tiles = new ArrayList<>();
    final int[] location = new int[2];
    final Rect trayBounds = new Rect(), gripBounds = new Rect();
    FavoriteDragTile source, target;
    Drawable marker;
    float startX, startY, originalRowLift, originalTileLift;
    boolean dragging;

    FavoriteInlineOrder(LinearLayout tray, int slots, int count, boolean grid, int renderedEnd,
        int columns) {
      this.tray = tray;
      this.slots = slots;
      this.count = count;
      this.grid = grid;
      this.renderedEnd = renderedEnd;
      this.columns = columns;
    }

    int adjacentCell(int source, int horizontal, int vertical) {
      int direction = tray.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1 : 1;
      int target = FavoriteGridSlots.adjacent(source, source / slots * slots, renderedEnd, columns,
          horizontal * direction, vertical);
      for (FavoriteDragTile cell : tiles) if (cell.gridCell == target) return target;
      return -1; // Unavailable apps occupy their reserved cell but cannot be displaced.
    }

    private void bounds(View view, Rect result) {
      view.getLocationOnScreen(location);
      result.set(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    boolean begin(MotionEvent event) {
      if (tiles.size() < 2 || !focusedTray()) return false;
      float x = event.getRawX(), y = event.getRawY();
      bounds(tray, trayBounds);
      if (!trayBounds.contains((int) x, (int) y)) return false;
      for (FavoriteDragTile candidate : tiles) {
        if (candidate.grip == null || !candidate.grip.isShown()) continue;
        bounds(candidate.grip, gripBounds);
        if (!gripBounds.contains((int) x, (int) y)) continue;
        android.view.accessibility.AccessibilityManager accessibility =
            getSystemService(android.view.accessibility.AccessibilityManager.class);
        if (accessibility != null && accessibility.isTouchExplorationEnabled()) return false;
        source = candidate;
        startX = x;
        startY = y;
        resetViewMotion(tray);
        bounds(tray, trayBounds);
        for (FavoriteDragTile tile : tiles) bounds(tile.tile, tile.bounds);
        return true;
      }
      return false;
    }

    private boolean focusedTray() {
      return this == favoriteInlineOrder && active && screenInteractive && page.equals("home")
          && !expanding && tray.isAttachedToWindow() && !LauncherDialog.isShowing(MainActivity.this);
    }

    void touch(MotionEvent event) {
      if (source == null) return;
      if (!focusedTray() || event.getPointerCount() != 1) {
        clear();
        return;
      }
      switch (event.getActionMasked()) {
        case MotionEvent.ACTION_MOVE:
          move(event.getRawX(), event.getRawY());
          break;
        case MotionEvent.ACTION_UP:
          // A quick release can cross grip slop before another MOVE arrives.
          move(event.getRawX(), event.getRawY());
          FavoriteDragTile dragged = source, drop = target;
          clear();
          // The Activity still owns this pointer stream; rebuild the tray after it ends.
          if (drop != null) handler.post(() -> {
            if (!focusedTray()) return;
            if (grid) snapHomeFavorite(dragged.app, drop.gridCell, renderedEnd, slots, false);
            else insertFavorite(dragged.app, drop.app);
          });
          break;
        case MotionEvent.ACTION_CANCEL:
        case MotionEvent.ACTION_POINTER_DOWN:
          clear();
          break;
        default: break;
      }
    }

    private void move(float x, float y) {
      float dx = x - startX, dy = y - startY;
      if (!dragging) {
        int threshold = Math.max(dp(12), ViewConfiguration.get(MainActivity.this).getScaledTouchSlop());
        if (!FavoriteReorder.crossedGripSlop(dx, dy, threshold)) return;
        dragging = true;
        originalRowLift = source.row.getTranslationZ();
        originalTileLift = source.tile.getTranslationZ();
        source.row.setTranslationZ(originalRowLift + dp(5));
        source.tile.setTranslationZ(originalTileLift + dp(5));
        source.tile.setAlpha(.78f);
        sound("select");
        queueHaptic("drag");
      }
      source.tile.setTranslationX(Math.max(trayBounds.left - source.bounds.left,
          Math.min(dx, trayBounds.right - source.bounds.right)));
      source.tile.setTranslationY(Math.max(trayBounds.top - source.bounds.top,
          Math.min(dy, trayBounds.bottom - source.bounds.bottom)));
      FavoriteDragTile next = null;
      for (FavoriteDragTile tile : tiles) {
        if (tile != source && tile.bounds.contains((int) x, (int) y)) {
          next = tile;
          break;
        }
      }
      if (target == next) return;
      if (target != null) target.tile.setForeground(null);
      target = next;
      if (target != null) {
        if (marker == null) {
          GradientDrawable outline = new GradientDrawable();
          outline.setColor(Color.TRANSPARENT);
          outline.setCornerRadius(dp(9));
          outline.setStroke(dp(2), accent);
          marker = outline;
        }
        target.tile.setForeground(marker);
      }
    }

    void clear() {
      if (target != null) target.tile.setForeground(null);
      if (source != null && dragging) {
        source.tile.setAlpha(1f);
        source.tile.setTranslationX(0f);
        source.tile.setTranslationY(0f);
        source.tile.setTranslationZ(originalTileLift);
        source.row.setTranslationZ(originalRowLift);
      }
      dragging = false;
      target = source = null;
    }
  }

  private void turnFavoritesPage(LinearLayout slot, int direction, int pages) {
    if (slot != favoriteSlot || !page.equals("home") || expanding || pages <= 1) return;
    favoritePage = Math.floorMod(favoritePage + direction, pages);
    fillFavorites(direction);
    slot.announceForAccessibility("ショートカット · Shortcuts, page " + (favoritePage + 1) + " of " + pages);
  }

  private void fillFavorites(int direction) {
    LinearLayout slot = favoriteSlot;
    if (slot == null || favoriteWidth <= 0 || favoriteHeight <= 0) return;
    if (favoriteInlineOrder != null) favoriteInlineOrder.clear();
    favoriteInlineOrder = null;
    favoritesShine.reset();
    resetViewMotion(favoriteTiles);
    favoriteTiles = null;
    slot.removeAllViews();
    slot.setGravity(Gravity.TOP);
    List<AppEntry> favorites = orderedFavorites();
    boolean list = FavoriteGridLayout.LIST.equals(FavoriteGridLayout.arrangement(
        get("layout", FavoriteGridLayout.GRID)));
    List<String> gridCells = list ? Collections.emptyList()
        : FavoriteGridSlots.gridPositions(get("favoriteOrder", ""), shortcutUndoIds());
    int overflow = list ? 0 : FavoriteGridSlots.overflowCount(gridCells);
    Map<String, AppEntry> gridApps = new HashMap<>();
    Map<AppEntry, Integer> visibleRanks = new HashMap<>();
    if (!list) {
      for (AppEntry app : favorites) gridApps.put(app.component.flattenToString(), app);
      for (int i = 0; i < Math.min(FavoriteGridLayout.MAX_CELLS, gridCells.size()); i++) {
        AppEntry app = gridApps.get(gridCells.get(i));
        if (app != null) visibleRanks.put(app, visibleRanks.size());
      }
    }
    int gapSize = list ? 3 : compactFavorites ? 5 : 7;
    int rowGap = dp(gapSize), sideInset = dp(5);
    int width = favoriteWidth, usable = favoriteHeight;
    int padTop = favoriteSlot.getPaddingTop(), padBottom = favoriteSlot.getPaddingBottom();
    int titleGap = list ? 4 : 5;
    int columns, rows, rowHeightPx = 0;
    FavoriteGridLayout grid = null;
    if (list) {
      int overhead = padTop + padBottom + dp(titleGap);
      FavoriteListLayout fit = FavoriteListLayout.measure(usable, favorites.size(),
          overhead + dp(24), overhead + dp(28), rowGap, dp(36), dp(45));
      columns = 1;
      rows = fit.rows;
      rowHeightPx = fit.rowHeight;
    } else {
      grid = FavoriteGridLayout.measure(Math.max(0, width - 2 * sideInset),
          Math.max(0, usable - padTop - padBottom - dp(titleGap)), gridCells.size(),
          dp(24), dp(34), rowGap, dp(76), dp(compactFavorites ? 54 : 58));
      columns = grid.columns;
      rows = grid.rows;
    }
    int slots = list ? columns * rows : grid.slots;
    int pages = list ? Math.max(1, (favorites.size() + slots - 1) / slots) : grid.pages;
    favoritePage = Math.max(0, Math.min(favoritePage, pages - 1));

    LinearLayout title = row();
    TextView heading = fitText("よく使うアプリ", 15, 11, 1, accent);
    heading.setAccessibilityHeading(true);
    explainLabel(heading, "よく使うアプリ", "よくつかうアプリ", "Frequently used apps");
    if (list ? Math.min(slots, favorites.size() - favoritePage * slots) > 1
        : slots > 1 && !favorites.isEmpty()) heading.setContentDescription(list
            ? "よく使うアプリ · Frequently used apps. Drag a tile's grip to reorder it."
            : "よく使うアプリ · Frequently used apps. Drag a tile's grip to a grid cell.");
    title.addView(heading, new LinearLayout.LayoutParams(0, -1, 1));
    if (overflow > 0) {
      title.addView(miniButton("＋" + overflow, "", "保存したアプリ · "
          + overflow + " more saved shortcuts in List or Edit Home", this::openHomeAppPicker),
          lp(48, -1));
    }
    if (pages > 1) {
      title.addView(miniButton("‹", "", "前へ · Previous shortcuts",
          () -> turnFavoritesPage(slot, -1, pages)), lp(44, -1));
      TextView pageNumber = text((favoritePage + 1) + " / " + pages, 11, muted);
      pageNumber.setGravity(Gravity.CENTER);
      pageNumber.setContentDescription("ページ · Shortcuts, page " + (favoritePage + 1) + " of " + pages);
      title.addView(pageNumber, lp(40, -1));
      title.addView(miniButton("›", "", "次へ · Next shortcuts",
          () -> turnFavoritesPage(slot, 1, pages)), lp(44, -1));
    }
    int header = pages > 1 ? (list ? 28 : 34) : 24;
    favoriteSlot.addView(title, lp(-1, header));
    gap(favoriteSlot, titleGap);
    int trayHeight = Math.max(0, usable - padTop - dp(header) - dp(titleGap) - padBottom);
    // The recess owns the entire space below the heading, independent of row or page count.
    LinearLayout tray = col();
    tray.setBackground(favoriteRecess(true, list));
    tray.setPadding(sideInset, 0, sideInset, 0);
    favoriteSlot.addView(tray, new LinearLayout.LayoutParams(-1, 0, 1f));
    if (landscapeFavorites && landscapeHomeInsets != null)
      landscapeHomeInsets.add(tray, LandscapeHomeInsets.RIGHT);

    if (favorites.isEmpty()) {
      FavoriteSlots.EmptyTray state = FavoriteSlots.emptyTray(
          !favorites().isEmpty(), appCatalogVerified, appCatalogFailed);
      if (landscapeFavorites && state == FavoriteSlots.EmptyTray.EMPTY) {
        tray.setGravity(Gravity.CENTER);
        TextView hint = fitText(show("編集から追加", "へんしゅうからついか"), 14, 10, 1,
            readableSecondary(muted, well, bg));
        hint.setGravity(Gravity.CENTER);
        explainLabel(hint, "編集から追加", "へんしゅうからついか", "Use Edit Home to add favorites.");
        tray.addView(hint, new LinearLayout.LayoutParams(-1, Math.min(dp(36), trayHeight)));
        return;
      }
      if (state == FavoriteSlots.EmptyTray.EMPTY && trayHeight >= dp(146)) {
        showEmptyFavoriteTray(tray);
        return;
      }
      LinearLayout empty = row();
      empty.setGravity(Gravity.CENTER_VERTICAL);
      empty.setPadding(dp(6), 0, dp(6), 0);
      String hintTitle, reading, english;
      switch (state) {
        case UNAVAILABLE:
          hintTitle = "保存したアプリは現在使えません";
          reading = "ほぞんしたアプリはげんざいつかえません";
          english = "Your saved shortcuts are not currently available. Check them in Edit Home.";
          break;
        case UNVERIFIED:
          hintTitle = "アプリを確認できませんでした";
          reading = "アプリをかくにんできませんでした";
          english = "Couldn't check which apps are available. Your shortcuts have not changed.";
          break;
        case LOADING:
          hintTitle = "アプリを確認中…";
          reading = "アプリをかくにんちゅう";
          english = "Checking which apps are available…";
          break;
        default:
          hintTitle = reading = "いつものアプリをここに";
          english = "Put your everyday apps here";
      }
      TextView hint = fitText(show(hintTitle, reading), 14, 10, 2, readableSecondary(muted, well, bg));
      explainLabel(hint, hintTitle, reading, english);
      empty.addView(hint, new LinearLayout.LayoutParams(0, -1, 1));
      if (state == FavoriteSlots.EmptyTray.UNAVAILABLE) {
        gap(empty, 5);
        empty.addView(miniButton("編集で確認", "へんしゅうでかくにん",
            "編集で確認 · Open Edit Home to check unavailable shortcuts",
            () -> go("homeEditor", "open")), lp(112, 44));
      } else if (state == FavoriteSlots.EmptyTray.EMPTY) {
        gap(empty, 5);
        empty.addView(miniButton("アプリを選ぶ", "アプリをえらぶ",
            "アプリを選ぶ · Choose Home shortcuts", this::openHomeAppPicker), lp(112, 44));
      }
      tray.setGravity(Gravity.CENTER_VERTICAL);
      tray.addView(empty, new LinearLayout.LayoutParams(-1, Math.min(dp(56), trayHeight)));
      return;
    }

    int from = favoritePage * slots, to = Math.min(favorites.size(), from + slots);
    int renderedEnd = list ? from + slots : Math.min(FavoriteGridLayout.MAX_CELLS, from + slots);
    int occupiedRows = list ? (to - from + columns - 1) / columns : rows;
    int visibleRows, verticalInset, cellWidth;
    if (list) {
      if (rowHeightPx <= 0) return;
      // Preserve the list's original spacing and four-row capacity.
      rowHeightPx = Math.min(rowHeightPx,
          Math.max(0, (trayHeight - (occupiedRows - 1) * rowGap) / occupiedRows));
      if (rowHeightPx == 0) return;
      int spareFit = (trayHeight + rowGap) / (rowHeightPx + rowGap);
      visibleRows = landscapeFavorites ? occupiedRows : Math.max(occupiedRows, Math.min(rows, spareFit));
      if (landscapeFavorites) tray.setGravity(Gravity.CENTER_VERTICAL);
      int spareHeight = trayHeight - visibleRows * rowHeightPx - (visibleRows - 1) * rowGap;
      verticalInset = Math.min(dp(5), Math.max(0, spareHeight / 2));
      cellWidth = width - 2 * sideInset;
    } else {
      FavoriteGridLayout.Footprint footprint = grid.pack(renderedEnd - from, dp(compactFavorites ? 112 : 118),
          dp(compactFavorites ? 90 : 98), dp(5));
      if (footprint.tileWidth <= 0 || footprint.tileHeight <= 0) return;
      visibleRows = footprint.rows;
      rowHeightPx = footprint.tileHeight;
      verticalInset = footprint.verticalInset;
      cellWidth = footprint.tileWidth;
      // Keep all cells fixed regardless of the number or positions of the occupied ones.
      slot.setGravity(Gravity.CENTER_VERTICAL);
      LinearLayout.LayoutParams recess = new LinearLayout.LayoutParams(
          footprint.width(rowGap) + sideInset * 2, footprint.height(rowGap));
      recess.gravity = Gravity.START | Gravity.TOP;
      tray.setLayoutParams(recess);
    }
    tray.setPadding(sideInset, verticalInset, sideInset, verticalInset);
    favoriteTiles = col();
    favoriteTiles.setClipChildren(false);
    favoriteTiles.setClipToPadding(false);
    tray.addView(favoriteTiles, lp(-1, -2));
    FavoriteInlineOrder order = new FavoriteInlineOrder(favoriteTiles, slots,
        list ? favorites.size() : visibleRanks.size(), !list, renderedEnd, columns);
    favoriteInlineOrder = order;
    int gripSize = (list ? to - from < 2 : slots < 2) || rowHeightPx < dp(36) ? 0
        : !list && cellWidth >= dp(68) && rowHeightPx >= dp(60) ? 30 : 23;
    for (int index = 0; index < visibleRows; index++) {
      int start = from + index * columns;
      if (index > 0) gap(favoriteTiles, gapSize);
      LinearLayout line = row();
      if (!list) line.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
      line.setBaselineAligned(false);
      line.setClipChildren(false);
      line.setClipToPadding(false);
      for (int i = 0; i < columns && (list || start + i < renderedEnd); i++) {
        if (i > 0) gap(line, gapSize);
        int at = start + i;
        String id = !list && at < gridCells.size() ? gridCells.get(at) : "";
        AppEntry app = list ? (at < to ? favorites.get(at) : null) : gridApps.get(id);
        View cell;
        if (app != null) {
          cell = favoriteCell(order, line, app, list, list ? at : visibleRanks.get(app), gripSize, at);
        } else if (!list) {
          FrameLayout empty = new FrameLayout(this);
          empty.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
          empty.setBackground(favoriteRecess(false, false));
          if (id.isEmpty()) order.tiles.add(new FavoriteDragTile(null, line, empty, null, null, at));
          cell = empty;
        } else {
          cell = new View(this);
          cell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
          cell.setBackground(favoriteRecess(false, true));
        }
        line.addView(cell, list ? new LinearLayout.LayoutParams(0, -1, 1)
            : new LinearLayout.LayoutParams(cellWidth, -1));
      }
      favoriteTiles.addView(line, new LinearLayout.LayoutParams(-1, rowHeightPx));
    }
    if (direction != 0 && motion()) {
      favoriteTiles.setTranslationX(dp(7) * direction);
      favoriteTiles.animate().translationX(0f).setDuration(105).setInterpolator(PAGE_SLIDE).start();
    }
  }

  private void openHomeAppPicker() {
    page = "homeEditor";
    sound("open");
    render();
  }

  private void showEmptyFavoriteTray(LinearLayout tray) {
    tray.setGravity(Gravity.CENTER);
    LinearLayout marks = row();
    marks.setGravity(Gravity.CENTER);
    marks.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    for (int i = 0; i < 3; i++) {
      if (i > 0) gap(marks, 6);
      TextView wellMark = text(i == 1 ? "+" : "", 15, readableSecondary(accent, well, bg));
      wellMark.setGravity(Gravity.CENTER);
      wellMark.setBackground(favoriteRecess(false, false));
      marks.addView(wellMark, lp(33, 26));
    }
    tray.addView(marks, lp(-1, 26));
    gap(tray, 6);
    TextView hint = fitText("いつものアプリをここに", 14, 11, 2,
        readableSecondary(muted, well, bg));
    hint.setGravity(Gravity.CENTER);
    explainLabel(hint, "いつものアプリをここに", "", "Put your everyday apps here");
    tray.addView(hint, lp(-1, 34));
    gap(tray, 6);
    TextView choose = miniButton("アプリを選ぶ", "アプリをえらぶ",
        "アプリを選ぶ · Choose Home shortcuts", this::openHomeAppPicker);
    choose.setBackground(controlSurface(utilityPlate(true)));
    tray.addView(choose, lp(134, 48));
  }

  private Drawable favoriteRecess(boolean tray, boolean list) {
    int upper = oledBlack ? Color.BLACK
        : blend(well, Color.BLACK, lightNavigation ? .09f : tray ? .22f : .34f);
    int lower = oledBlack ? Color.BLACK : tray ? blend(well, bg, .28f) : well;
    int rim = oledBlack
        ? (tray ? NightPalette.oledDivider(edge) : blend(bg, edge, .30f))
        : blend(bg, edge, lightNavigation ? (tray ? .35f : .24f) : (tray ? .51f : .36f));
    return recessShell(dp(tray ? 11 : list ? 8 : 10), dp(1), upper, lower, rim);
  }

  private View favoriteCell(FavoriteInlineOrder order, LinearLayout row, AppEntry app,
      boolean list, int position, int gripSize, int gridCell) {
    int appAccent = appColor(app);
    AppIconPalette.Face colors = lightNavigation || oledBlack
        ? AppIconPalette.favoriteFace(appAccent, edge, oledBlack)
        : AppIconPalette.darkFace(appAccent, hi, lo, edge, true);
    int glyphInk = colors.ink;
    TextView cell = fitText(AppNames.favoriteGlyph(app.glyph, app.label, app.katakanaGlyph),
        list ? 24 : 27, 9, 1, glyphInk);
    // Keep the selected font family; Android provides bold even for a single-weight face.
    cell.setTypeface(cell.getTypeface(), Typeface.BOLD);
    cell.setGravity(Gravity.CENTER);
    cell.setIncludeFontPadding(true);
    cell.setPadding(dp(list ? 10 : 4), dp(3), dp(list ? 10 : 4), dp(3));
    ConsoleShellDrawable face = iconShell(dp(list ? 10 : 12),
        dp(list ? 1 : 2), colors, AppIconPalette.neonHalo(colors, appAccent, lightNavigation), lightNavigation);
    favoritesShine.register(cell, face, app.component.flattenToString());
    // The full-size tile shows only the glyph; hold and screen readers retain the app name.
    cell.setContentDescription(app.label);
    press(cell, () -> launch(app, cell), "select", null, null, null);
    setExamine(cell, v -> { showHomeShortcutHelp(app, position, order.count); return true; });
    cell.setAccessibilityDelegate(new View.AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(View view,
          android.view.accessibility.AccessibilityNodeInfo info) {
        HOME_SHORTCUT_HELP_ACTION.onInitializeAccessibilityNodeInfo(view, info);
        if (position > 0) info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
            R.id.favorite_move_earlier, "前へ移動 · Move shortcut earlier"));
        if (position + 1 < order.count) info.addAction(
            new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                R.id.favorite_move_later, "後ろへ移動 · Move shortcut later"));
        if (order.grid) {
          addGridMove(info, R.id.favorite_grid_left, "左へ移動 · Move one cell left", -1, 0);
          addGridMove(info, R.id.favorite_grid_right, "右へ移動 · Move one cell right", 1, 0);
          addGridMove(info, R.id.favorite_grid_up, "上へ移動 · Move one cell up", 0, -1);
          addGridMove(info, R.id.favorite_grid_down, "下へ移動 · Move one cell down", 0, 1);
        }
      }

      private void addGridMove(android.view.accessibility.AccessibilityNodeInfo info, int action,
          String label, int dx, int dy) {
        if (order.adjacentCell(gridCell, dx, dy) >= 0)
          info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(action, label));
      }

      @Override public boolean performAccessibilityAction(View view, int action, Bundle args) {
        if (order == favoriteInlineOrder && view.isAttachedToWindow()) {
          if (action == R.id.favorite_move_earlier && position > 0) return moveFavorite(app, -1);
          if (action == R.id.favorite_move_later && position + 1 < order.count) return moveFavorite(app, 1);
          if (order.grid && order.focusedTray()) {
            int target = -1;
            if (action == R.id.favorite_grid_left) target = order.adjacentCell(gridCell, -1, 0);
            else if (action == R.id.favorite_grid_right) target = order.adjacentCell(gridCell, 1, 0);
            else if (action == R.id.favorite_grid_up) target = order.adjacentCell(gridCell, 0, -1);
            else if (action == R.id.favorite_grid_down) target = order.adjacentCell(gridCell, 0, 1);
            if (target >= 0) return snapHomeFavorite(app, target, order.renderedEnd, order.slots, true);
          }
        }
        return super.performAccessibilityAction(view, action, args);
      }
    });
    FrameLayout tile = new FrameLayout(this);
    tile.addView(cell, new FrameLayout.LayoutParams(-1, -1));
    View grip = null;
    if (gripSize > 0) {
      TextView handle = text("⠿", 13, glyphInk);
      handle.setAlpha(.68f);
      handle.setGravity(Gravity.CENTER);
      handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      tile.addView(handle, new FrameLayout.LayoutParams(dp(gripSize), dp(gripSize), Gravity.TOP | Gravity.END));
      grip = handle;
    }
    order.tiles.add(new FavoriteDragTile(app, row, tile, cell, grip, gridCell));
    return tile;
  }

  private void showHomeShortcutHelp(AppEntry app, int position, int total) {
    sound("open");
    String reading = appReading(app);
    String title = app.label + (reading.isEmpty() || reading.equals(app.label) ? "" : "\n" + reading);
    LauncherDialog.Builder details = dialogBuilder()
        .setMessage(title + (app.kana.isEmpty() || app.kana.equals(app.label) ? "" : "\n\n" + app.kana))
        .setNegativeButton("閉じる", null)
        .setPositiveButton("編集", (dialog, which) -> editApp(app));
    if (total > 1) details.setNeutralButton("移動 · Move shortcut", (dialog, which) -> {
      LauncherDialog.Builder move = dialogBuilder().setNegativeButton("閉じる", null);
      if (position > 0) move.setNeutralButton("前へ移動 · Move earlier", (d, button) -> moveFavorite(app, -1));
      if (position + 1 < total)
        move.setPositiveButton("後ろへ移動 · Move later", (d, button) -> moveFavorite(app, 1));
      showConsole(move.setMessage("Move this shortcut in Home's order, including across pages."),
          "ホームの順番 · Home shortcut order");
    });
    showConsole(details, "アプリの名前");
  }

  private void closeHomeEditor() {
    go("home", "back");
  }

  private boolean setPinned(AppEntry app, boolean pin) {
    return changeShortcutPin(app.component.flattenToString(), app.label, pin);
  }

  private boolean changeShortcutPin(String key, String title, boolean pin) {
    Set<String> set = favorites();
    boolean wasPinned = set.contains(key);
    if (pin && !wasPinned && !FavoriteGridLayout.canAdd(get("layout", FavoriteGridLayout.GRID), set.size())) {
      toast("グリッドは8件まで · Grid is full. Use List to keep more shortcuts.");
      return false;
    }
    handleShortcutPinChange(key, title, wasPinned, pin);
    SharedPreferences.Editor edit = prefs.edit();
    saveCurrentShortcutSlots(edit, key, title);
    if (pin) set.add(key);
    else set.remove(key);
    edit.putStringSet("favorites", set).apply();
    sound("complete");
    return true;
  }

  private void handleShortcutPinChange(String key, String title, boolean wasPinned, boolean pin) {
    if (!page.equals("homeEditor") || wasPinned == pin) return;
    if (pin) {
      if (pendingShortcutUndo != null && pendingShortcutUndo.key.equals(key)) clearShortcutUndo();
      return;
    }
    FavoriteUndo removed = new FavoriteUndo(shortcutUndoIds(), key);
    if (!removed.captured()) return;
    clearShortcutUndo();
    pendingShortcutUndo = removed;
    shortcutUndoLabel = title;
    announceShortcutUndo = true;
    int duration = 6_500;
    android.view.accessibility.AccessibilityManager service =
        getSystemService(android.view.accessibility.AccessibilityManager.class);
    if (service != null) duration = service.getRecommendedTimeoutMillis(duration,
        android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT
            | android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS);
    shortcutUndoUntil = SystemClock.uptimeMillis() + duration;
    handler.postDelayed(expireShortcutUndo, duration);
  }

  /** Includes temporarily unavailable pins so Undo also preserves their saved placement. */
  private List<String> shortcutUndoIds() {
    Set<String> pinned = favorites();
    LinkedHashSet<String> ordered = new LinkedHashSet<>();
    for (String id : get("favoriteOrder", "").split("\n"))
      if (pinned.contains(id)) ordered.add(id);
    for (AppEntry entry : orderedFavorites()) ordered.add(entry.component.flattenToString());
    pinned.removeAll(ordered);
    List<String> unplaced = new ArrayList<>(pinned);
    Collections.sort(unplaced);
    ordered.addAll(unplaced);
    return new ArrayList<>(ordered);
  }

  private List<String> savedFavoriteSlots() {
    return Arrays.asList(get("favoriteOrder", "").split("\n"));
  }

  private void saveCurrentShortcutSlots(SharedPreferences.Editor edit, String id, String title) {
    List<String> saved = savedFavoriteSlots();
    List<String> live = shortcutUndoIds();
    if (!live.contains(id) && !saved.contains(id)) live.add(id);
    String stored = get("favoriteOrder", "");
    if (FavoriteGridSlots.sparse(stored)) {
      if (pendingShortcutUndo != null && !live.contains(pendingShortcutUndo.key))
        live.add(pendingShortcutUndo.key);
      if (!live.contains(id)) live.add(id);
      edit.putString("favoriteOrder", FavoriteGridSlots.encode(FavoriteGridSlots.positions(stored, live)));
    } else edit.putString("favoriteOrder", String.join("\n", FavoriteSlots.replaceVisible(saved, live)));
    edit.putString("homePinLabel:" + id, AppNames.safeLabel(title));
  }

  private void clearShortcutUndo() {
    handler.removeCallbacks(expireShortcutUndo);
    if (shortcutUndoNotice != null && shortcutUndoNotice.getParent() instanceof ViewGroup)
      ((ViewGroup) shortcutUndoNotice.getParent()).removeView(shortcutUndoNotice);
    shortcutUndoNotice = null;
    pendingShortcutUndo = null;
    shortcutUndoLabel = null;
    announceShortcutUndo = false;
  }

  private void restoreShortcutUndo(FavoriteUndo removed) {
    if (removed != pendingShortcutUndo || SystemClock.uptimeMillis() >= shortcutUndoUntil) return;
    List<String> restored = removed.restore(shortcutUndoIds());
    Set<String> pins = favorites();
    pins.add(removed.key);
    String stored = get("favoriteOrder", "");
    String restoredOrder = FavoriteGridSlots.sparse(stored)
        ? FavoriteGridSlots.encode(FavoriteGridSlots.positions(stored, restored))
        : String.join("\n", FavoriteSlots.replaceVisible(savedFavoriteSlots(), restored));
    prefs.edit().putStringSet("favorites", pins).putString("favoriteOrder", restoredOrder).apply();
    clearShortcutUndo();
    sound("complete");
    render();
  }

  private void showShortcutUndo() {
    FavoriteUndo removed = pendingShortcutUndo;
    if (editorOverlayHost == null || removed == null) return;
    if (SystemClock.uptimeMillis() >= shortcutUndoUntil) {
      clearShortcutUndo();
      return;
    }
    LinearLayout toast = row();
    toast.setGravity(Gravity.CENTER_VERTICAL);
    toast.setClickable(true); // Do not act on the editor row under the notice.
    toast.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    toast.setPadding(dp(12), dp(4), dp(4), dp(4));
    toast.setBackground(menuSurface(12));
    toast.setElevation(dp(3));
    TextView message = fitText("", 14, 10, 2, fg);
    toast.addView(message, new LinearLayout.LayoutParams(0, -1, 1));
    gap(toast, 6);
    TextView undo = fitText(show("元に戻す", "もとにもどす"), 14, 10, 1, fg);
    undo.setGravity(Gravity.CENTER);
    undo.setBackground(controlSurface(utilityPlate(true)));
    undo.setContentDescription("元に戻す · Undo removing " + shortcutUndoLabel);
    press(undo, () -> restoreShortcutUndo(removed), "", "元に戻す", "もとにもどす",
        "Undo removing this Home shortcut");
    toast.addView(undo, lp(82, 48));
    FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(
        dp(contentWidth() - 2 * gutter()), dp(56), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
    position.bottomMargin = dp(6);
    editorOverlayHost.addView(toast, position);
    shortcutUndoNotice = toast;
    String caption = shortcutUndoLabel + " · " + show("ホームから外しました", "ホームからはずしました");
    if (!announceShortcutUndo) message.setText(caption);
    else message.post(() -> {
      if (pendingShortcutUndo != removed || shortcutUndoNotice != toast || !message.isAttachedToWindow())
        return;
      message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
      message.setText(caption);
      announceShortcutUndo = false;
    });
  }

  /** Controls and the existing content/rail can scroll independently above the dock and IME. */
  private void attachShortcutLanes(boolean indexed, boolean railOnRight) {
    LinearLayout lanes = viewportColumn(ShortcutLandscapeLayout.WIDTH_CAP);
    lanes.setOrientation(LinearLayout.HORIZONTAL);
    lanes.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    lanes.setBaselineAligned(false);
    lanes.setPadding(dp(8), dp(4), dp(8), dp(4));
    LinearLayout.LayoutParams size = page.equals("notes") ? new LinearLayout.LayoutParams(-1, 0, 1)
        : lp(-1, -1);
    size.gravity = Gravity.CENTER_HORIZONTAL;
    workspace.addView(lanes, size);

    ScrollView tools = shortcutViewport();
    shortcutControls = col();
    shortcutControls.setPadding(dp(10), dp(6), dp(10), dp(8));
    shortcutControls.setBackground(menuSurface(12));
    tools.addView(shortcutControls, new ScrollView.LayoutParams(-1, -2));
    float controlsWeight = ShortcutLandscapeLayout.controlWeight(page);
    lanes.addView(tools, new LinearLayout.LayoutParams(0, -1, controlsWeight));
    gap(lanes, 8);

    LinearLayout content = row();
    content.setBaselineAligned(false);
    content.setBackground(menuSurface(12));
    lanes.addView(content, new LinearLayout.LayoutParams(0, -1, 1f - controlsWeight));
    scroll = shortcutViewport();
    body.setPadding(dp(indexed && !railOnRight ? 5 : 10), dp(6),
        dp(indexed && railOnRight ? 5 : 10), dp(9));
    if (indexed) {
      kanaRail = new KanaRail(false);
      LinearLayout.LayoutParams rail = lp(46, -1);
      rail.topMargin = dp(7);
      rail.bottomMargin = dp(5);
      if (!railOnRight) content.addView(kanaRail, rail);
      content.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1f));
      if (railOnRight) content.addView(kanaRail, rail);
    } else content.addView(scroll, lp(-1, -1));
    scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
  }

  private ScrollView shortcutViewport() {
    ScrollView viewport = new ScrollView(this);
    viewport.setFillViewport(true);
    viewport.setClipToPadding(false);
    viewport.setVerticalScrollBarEnabled(false);
    return viewport;
  }

  private LinearLayout shortcutControlsOrBody() {
    return shortcutControls == null ? body : shortcutControls;
  }

  private void shortcutHeading(LinearLayout parent, String japanese, String reading, String english) {
    if (parent == body) { heading(japanese, reading, english); return; }
    LinearLayout title = explainLabel(label(japanese, reading, 20, english), japanese, reading, english);
    title.setAccessibilityHeading(true);
    parent.addView(title, lp(-1, -2));
    gap(parent, 8);
  }

  private void homeEditor() {
    showShortcutUndo();
    LinearLayout controls = shortcutControlsOrBody();
    LinearLayout title = shortcutControls == null ? row() : col();
    LinearLayout editorTitle = explainLabel(label("ホーム編集", "ホームへんしゅう", 24),
        "ホーム編集", "ホームへんしゅう", "Edit the Home screen");
    editorTitle.setAccessibilityHeading(true);
    title.addView(editorTitle, shortcutControls == null
        ? new LinearLayout.LayoutParams(0, -2, 1) : lp(-1, -2));
    if (shortcutControls != null) gap(title, 6);
    TextView finish = inspectableMenuButton("完了", "かんりょう", "Finish editing Home",
        this::closeHomeEditor);
    if (shortcutControls == null) title.addView(finish);
    else title.addView(finish, lp(-1, 48));
    controls.addView(title);
    gap(controls, 10);
    TextView hint = glossText("追加・外すボタンでホームを変更",
        "ついか・はずすボタンでホームをへんこう",
        "Add or remove Home shortcuts. Hold an app name for its English title.", 14, muted);
    controls.addView(hint);
    gap(controls, 10);
    addUnavailableShortcuts(unavailableShortcutIds());
    showIndexedApps(true);
  }

  private List<String> unavailableShortcutIds() {
    Set<String> catalog = new HashSet<>();
    for (AppEntry entry : apps) catalog.add(entry.component.flattenToString());
    return FavoriteSlots.unavailable(shortcutUndoIds(), catalog, appCatalogVerified);
  }

  private String lastShortcutLabel(String id) {
    String title = get("name:" + id, "");
    if (title.isEmpty()) title = get("homePinLabel:" + id, "");
    if (!title.isEmpty()) return AppNames.safeLabel(title);
    ComponentName component = ComponentName.unflattenFromString(id);
    return component == null ? "アプリ" : AppNames.safeLabel(component.getPackageName());
  }

  private void addUnavailableShortcuts(List<String> unavailable) {
    if (!appCatalogVerified) {
      body.addView(appCatalogFailed
          ? glossText("アプリの状態を確認できませんでした。", "アプリのじょうたいをかくにんできませんでした",
              "Couldn't verify the app list. Your saved shortcuts are unchanged.", 14, muted)
          : glossText("アプリの状態を確認中…", "アプリのじょうたいをかくにんちゅう",
              "Checking which saved apps are available…", 14, muted));
      return;
    }
    if (unavailable.isEmpty()) return;
    gap(body, 12);
    body.addView(glossText("今は開けないアプリ", "いまはひらけないアプリ",
        "Apps that aren't currently available", 16, accent));
    body.addView(glossText("使えるようになれば、元の位置に戻ります。", "つかえるようになれば、もとのいちにもどります",
        "These saved shortcuts return to their position when available again. Remove a shortcut only if you no longer want it.", 13, muted));
    gap(body, 5);
    for (String id : unavailable) {
      String title = lastShortcutLabel(id);
      LinearLayout line = row();
      line.setGravity(Gravity.CENTER_VERTICAL);
      line.setPadding(dp(9), dp(3), dp(4), dp(3));
      line.setBackground(utilityPlate(false));
      TextView name = text(title, 14, fg);
      name.setMaxLines(2);
      name.setEllipsize(TextUtils.TruncateAt.END);
      explainLabel(name, title, "", "Android doesn't currently list this shortcut as available. Its saved Home position is kept.");
      line.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
      gap(line, 8);
      line.addView(homeRemoveButton(id, title), lp(62, 48));
      body.addView(line, lp(-1, -2));
      gap(body, 5);
    }
  }

  private TextView homeRemoveButton(String key, String label) {
    String title = "外す", reading = "はずす";
    String help = "Remove this shortcut from Home. The app stays installed.";
    TextView remove = fitText(show(title, reading), 13, 10, 1,
        lightNavigation ? 0xff781b21 : 0xffffbbb4);
    remove.setGravity(Gravity.CENTER);
    remove.setPadding(dp(4), 0, dp(4), 0);
    remove.setBackground(utilityPlate(true));
    remove.setContentDescription(label + " · ホームから外す · Remove from Home");
    press(remove, () -> {
      // The same reversible action used by the Add Apps picker; no uninstall intent.
      changeShortcutPin(key, label, false);
      render();
    }, "", title, reading, help);
    inspectSetting(remove, title, reading, help);
    return remove;
  }

  private int dailyOffset, greetingOffset = -1;

  private void showGreetingHelp(int wordOffset) {
    String greeting = lastGreeting;
    if (greeting.isEmpty()) return;
    sound("open");
    String reading = ReadingText.kana(greeting);
    String english = GreetingEnglish.translate(greeting);
    StringBuilder message = new StringBuilder(greeting);
    if (!reading.equals(greeting)) message.append("\n").append(reading);
    if (!english.isEmpty()) message.append("\n\n").append(english);

    String lookup = "";
    if (!get("language", "ruby").equals("kana") && wordOffset >= 0) {
      for (int i = 0; i < greeting.length(); ) {
        ReadingText.Part part = ReadingText.match(greeting, i);
        if (part == null) { i++; continue; }
        if (wordOffset >= i && wordOffset < i + part.writing.length()) {
          lookup = part.writing;
          Lexicon.Word word = Lexicon.get(lookup);
          message.append("\n\n").append(lookup).append("（").append(part.reading).append("）");
          if (word != null) message.append(" · ").append(word.meaning);
          break;
        }
        i += part.writing.length();
      }
    }
    LauncherDialog.Builder dialog = dialogBuilder()
        .setMessage(message.toString())
        .setPositiveButton("閉じる", null);
    if (!lookup.isEmpty()) {
      String target = lookup;
      dialog.setNeutralButton("辞書", (d, which) -> {
        go("dictionary", "open");
        query = target;
        render();
      });
    }
    showConsole(dialog, "ご挨拶 · Greeting");
  }

  private void addQuickActions(LinearLayout parent, boolean tight) {
    addQuickActions(parent, tight, tight ? 44 : 52);
  }

  private void addQuickActions(LinearLayout parent, boolean tight, int touchHeight) {
    LinearLayout quick = row();
    quick.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    boolean english = englishGuides();
    for (HomeQuickActions.Slot slot : HomeQuickActions.Slot.values()) {
      int i = slot.ordinal();
      HomeQuickActions.Target target = quickAction(slot);
      HomeQuickActions.BuiltIn builtIn = target.builtIn;
      AppEntry app = quickActionApp(target);
      String title = builtIn != null ? builtIn.title : app != null ? app.label : "アプリ";
      String reading = builtIn != null ? builtIn.reading : app != null ? appReading(app) : "";
      String meaning = builtIn != null ? builtIn.english : app != null ? quickActionAppName(app)
          : (appCatalogVerified ? "Saved app is unavailable · " : "Checking saved app · ")
              + target.packageName();
      String glyph = builtIn != null ? builtIn.glyph : app != null
          ? AppNames.favoriteGlyph(app.glyph, app.label, app.katakanaGlyph) : "…";
      LinearLayout block = col();
      block.setGravity(Gravity.CENTER);
      block.setBackground(quickActionPlate(tight, COLOR_ID[i]));
      int glyphColor = readableSecondary(blend(COLOR_ID[i], fg, .30f), hi, lo);
      int iconBox = english ? (tight ? 18 : 23) : tight ? 24 : 28;
      // Use one font, optical weight, and baseline for the four kanji, including the dense 記.
      TextView icon = fitText(glyph, tight ? 18 : 22, 10, 1, glyphColor);
      if (uiTypeface == null) icon.setTypeface(icon.getTypeface(), Typeface.BOLD);
      icon.setGravity(Gravity.CENTER);
      icon.setIncludeFontPadding(true);
      icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      block.addView(icon, lp(iconBox, iconBox));
      if (english) {
        String guide = EnglishGuide.caption(title, meaning);
        TextView hint = fitText(guide, 9, 7, 1, readableSecondary(muted, hi, lo));
        hint.setGravity(Gravity.CENTER);
        hint.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        block.addView(hint, lp(-1, 10));
      }
      TextView buttonText = fitText(show(title, reading), tight ? 11 : 13, 8, 1, fg);
      buttonText.setGravity(Gravity.CENTER);
      block.addView(buttonText, lp(-1, english ? (tight ? 15 : 18) : tight ? 17 : 20));
      block.setContentDescription(title + " · " + meaning);
      press(block, () -> runQuickAction(slot, block), "open", title, reading, meaning);
      if (builtIn == HomeQuickActions.BuiltIn.STORY) {
        setExamine(block, v -> {
          sound("open");
          String definition = "To read. Tap the Home shortcut to open your book library.";
          Lexicon.Word word = Lexicon.get(title);
          if (word == null) word = new Lexicon.Word(title, reading, "To read", "");
          definition(v, title, reading, definition, word, null, false, false, () -> {
            LauncherDialog.dismissTop(this);
            readerFromHome = true;
            go("reader", "open");
          });
          return true;
        });
        block.setAccessibilityDelegate(examineAction("読むを調べる · Examine Read"));
      } else if (app != null) {
        setExamine(block, v -> { appTitleHelp(block, app); return true; });
        block.setAccessibilityDelegate(ENGLISH_APP_NAME_ACTION);
      }
      if (i > 0) gap(quick, tight ? 5 : 7);
      quick.addView(block, new LinearLayout.LayoutParams(0, -1, 1));
    }
    parent.addView(quick, lp(-1, touchHeight));
  }

  private HomeQuickActions.Target quickAction(HomeQuickActions.Slot slot) {
    return HomeQuickActions.read(slot, get(slot.preference, null));
  }

  private AppEntry quickActionApp(HomeQuickActions.Target target) {
    if (target.component != null)
      for (AppEntry app : apps)
        if (target.component.equals(app.component.flattenToString())) return app;
    return null;
  }

  private String quickActionAppName(AppEntry app) {
    return TextUtils.isEmpty(app.kana) ? app.label : app.kana;
  }

  private void runQuickAction(HomeQuickActions.Slot slot, View opener) {
    HomeQuickActions.Target target = quickAction(slot);
    if (target.builtIn != null) {
      switch (target.builtIn) {
        case STORY: go("library", ""); return;
        case DICTIONARY: go("dictionary", "open"); return;
        case STUDY: openStudyApps(opener); return;
        case NOTES: go("notes", "open"); return;
      }
    }
    AppEntry app = quickActionApp(target);
    if (app != null) {
      launch(app, opener);
      return;
    }
    showConsole(dialogBuilder()
        .setMessage(target.packageName() + "\n\n"
            + (appCatalogVerified ? "This app is not available. Your assignment is still saved."
                : "The app list is not ready. Try again after the list finishes loading."))
        .setNegativeButton("閉じる · Close", null)
        .setPositiveButton("割り当てを変更 · Change assignment", (d, which) ->
            showQuickActionChoices(null, slot)), "クイック操作 · Quick actions");
  }

  private void showQuickActionEditor(View opener) {
    HomeQuickActions.Slot[] slots = HomeQuickActions.Slot.values();
    CharSequence[] names = new CharSequence[slots.length];
    for (int i = 0; i < slots.length; i++) {
      HomeQuickActions.Target target = quickAction(slots[i]);
      AppEntry app = quickActionApp(target);
      String name = target.builtIn != null ? target.builtIn.title + " · " + target.builtIn.english
          : app != null ? app.label : target.packageName()
              + (appCatalogVerified ? " · Unavailable" : " · Checking app");
      names[i] = (i + 1) + " · " + name;
    }
    showConsole(dialogBuilder().returnFocusTo(opener)
        .setMessage("Choose a numbered tile to change what it opens. Tiles are numbered left to right on Home.")
        .setItems(names, (d, which) -> showQuickActionChoices(opener, slots[which]))
        .setNegativeButton("閉じる · Close", null), "クイック操作 · Quick actions");
  }

  private void showQuickActionChoices(View opener, HomeQuickActions.Slot slot) {
    HomeQuickActions.BuiltIn[] builtIns = HomeQuickActions.BuiltIn.values();
    HomeQuickActions.Target current = quickAction(slot);
    CharSequence[] names = new CharSequence[builtIns.length + 1];
    for (int i = 0; i < builtIns.length; i++) {
      HomeQuickActions.BuiltIn action = builtIns[i];
      names[i] = (action == current.builtIn ? "✓ " : "") + action.title + " · " + action.english;
    }
    names[builtIns.length] = "アプリを選ぶ · Choose an installed app";
    LauncherDialog.Builder dialog = dialogBuilder().returnFocusTo(opener)
        .setItems(names, (d, which) -> {
          if (which < builtIns.length)
            assignQuickAction(slot, HomeQuickActions.builtIn(builtIns[which]));
          else showQuickActionAppPicker(opener, slot);
        })
        .setNegativeButton("戻る · Back", (d, which) -> showQuickActionEditor(opener));
    if (get(slot.preference, null) != null) {
      dialog.setNeutralButton("この枠を既定に戻す · Reset this tile", (d, which) ->
          showConsole(dialogBuilder().returnFocusTo(opener)
              .setMessage("Restore " + slot.original.english + " to this tile? The other three tiles stay unchanged.")
              .setNegativeButton("キャンセル · Cancel", (confirm, button) ->
                  showQuickActionChoices(opener, slot))
              .setPositiveButton("既定に戻す · Reset", (confirm, button) -> assignQuickAction(slot, null)),
              "クイック操作 · Quick actions"));
    }
    showConsole(dialog, "操作 " + (slot.ordinal() + 1) + " · Quick action " + (slot.ordinal() + 1));
  }

  private void showQuickActionAppPicker(View opener, HomeQuickActions.Slot slot) {
    // Reuse the exact launcher-visible catalog. A package or activity is never entered by hand.
    List<AppEntry> choices = new ArrayList<>();
    for (AppEntry app : apps)
      if (HomeQuickActions.installed(app.component.flattenToString()) != null) choices.add(app);
    LauncherDialog.Builder dialog = dialogBuilder().returnFocusTo(opener)
        .setNegativeButton("戻る · Back", (d, which) -> showQuickActionChoices(opener, slot));
    if (choices.isEmpty()) {
      dialog.setMessage(appCatalogVerified ? "No available apps were found."
          : "The app list is not ready. Go back and try again shortly.");
    } else {
      Map<String, Integer> counts = new HashMap<>();
      for (AppEntry app : choices) counts.merge(app.label, 1, Integer::sum);
      CharSequence[] labels = new CharSequence[choices.size()];
      String selected = quickAction(slot).component;
      for (int i = 0; i < choices.size(); i++) {
        AppEntry app = choices.get(i);
        String id = app.component.flattenToString();
        labels[i] = (id.equals(selected) ? "✓ " : "") + app.label
            + (counts.get(app.label) == 1 ? "" : "\n" + id);
      }
      dialog.setItems(labels, (d, which) -> {
        AppEntry picked = choices.get(which);
        HomeQuickActions.Target target = HomeQuickActions.installed(picked.component.flattenToString());
        if (target != null && availableQuickActionApp(picked)) assignQuickAction(slot, target);
        else toast("アプリを選べません · App no longer available");
      }).inspectListItems((view, which) ->
          setExamine(view, v -> { appTitleHelp(view, choices.get(which)); return true; }));
    }
    showConsole(dialog, "アプリを選ぶ · Choose an installed app");
  }

  private boolean availableQuickActionApp(AppEntry app) {
    try {
      ActivityInfo info = getPackageManager().getActivityInfo(app.component, 0);
      return info.enabled && info.exported && info.applicationInfo.enabled;
    } catch (PackageManager.NameNotFoundException | SecurityException unavailable) {
      return false;
    }
  }

  private void assignQuickAction(HomeQuickActions.Slot slot, HomeQuickActions.Target target) {
    if (target == null || target.builtIn == slot.original) prefs.edit().remove(slot.preference).apply();
    else put(slot.preference, target.encode());
    sound("complete");
    render();
    toast("操作を変更しました · Quick action updated");
  }

  private void openStudyApps(View opener) {
    ArrayList<AppEntry> matches = new ArrayList<>();
    for (AppEntry app : apps) if (StudyMenu.matches(app.pkg)) matches.add(app);
    if (matches.isEmpty()) {
      go("vocab", "open");
      return;
    }
    if (matches.size() == 1) {
      launch(matches.get(0), opener);
      return;
    }

    // A single classroom blackboard, rather than another box around separate cards.
    int board = oledBlack ? Color.BLACK : 0xff1b392f;
    int chalk = 0xfff5f5df, paleChalk = 0xffc7dacc, wood = 0xff98754e;
    GradientDrawable blackboard = new GradientDrawable();
    blackboard.setColor(board);
    blackboard.setCornerRadius(dp(4));
    blackboard.setStroke(dp(2), wood);
    LinearLayout choices = col();
    choices.setBackground(blackboard);
    choices.setPaddingRelative(dp(10), dp(8), dp(10), dp(4));
    LinearLayout boardTitle = label("本日の学習", "ほんじつのがくしゅう", 16,
        chalk, paleChalk, "Today's study");
    boardTitle.setAccessibilityHeading(true);
    explainLabel(boardTitle, "本日の学習", "ほんじつのがくしゅう", "Today's study");
    choices.addView(boardTitle, lp(-1, -2));
    gap(choices, 5);
    View chalkLine = new View(this);
    chalkLine.setBackgroundColor(blend(board, paleChalk, .32f));
    chalkLine.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    choices.addView(chalkLine, lp(-1, 1));

    Configuration config = getResources().getConfiguration();
    boolean paired = ShortcutLandscapeLayout.studyPairs(config.orientation == Configuration.ORIENTATION_LANDSCAPE,
        config.screenWidthDp, config.fontScale);
    LinearLayout pair = null;
    int index = 0;
    LauncherDialog[] activeMenu = new LauncherDialog[1];
    for (AppEntry app : matches) {
      String name = app.label;
      String reading = appReading(app);
      StudyMenu detail = StudyMenu.description(app.pkg);
      LinearLayout caption = label(name, reading, 17, chalk, paleChalk, app.originalName);
      if (detail != StudyMenu.OTHER) {
        if (englishGuides()) caption.addView(text(detail.english, 12, paleChalk), lp(-1, -2));
        else caption.addView(label(detail.title, detail.reading, 12, paleChalk, paleChalk, null),
            lp(-1, -2));
      }
      caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

      LinearLayout choice = row();
      choice.setMinimumHeight(dp(48));
      choice.setPaddingRelative(dp(4), dp(5), dp(4), dp(5));
      TextView key = fitText(AppNames.favoriteGlyph(app.glyph, app.label, app.katakanaGlyph),
          23, 15, 1, blend(chalk, appColor(app), .14f));
      key.setGravity(Gravity.CENTER);
      key.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      choice.addView(key, lp(34, 38));
      gap(choice, 9);
      choice.addView(caption, new LinearLayout.LayoutParams(0, -2, 1f));
      TextView arrow = text("›", 20, paleChalk);
      arrow.setGravity(Gravity.CENTER);
      arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      choice.addView(arrow, lp(14, 38));

      StateListDrawable feedback = new StateListDrawable();
      feedback.addState(new int[] {android.R.attr.state_pressed},
          new ColorDrawable(blend(board, paleChalk, .23f)));
      feedback.addState(new int[] {android.R.attr.state_focused},
          new ColorDrawable(blend(board, paleChalk, .16f)));
      feedback.addState(new int[0], new ColorDrawable(Color.TRANSPARENT));
      choice.setBackground(feedback);
      choice.setFocusable(true);
      choice.setSoundEffectsEnabled(false);
      choice.setHapticFeedbackEnabled(false);
      choice.setOnClickListener(v -> performWithFeedback("select", () -> {
        if (activeMenu[0] != null) activeMenu[0].dismiss();
        launch(app, opener);
      }));
      String spokenTitle = show(name, reading);
      String spokenDescription = englishGuides() ? detail.english : show(detail.title, detail.reading);
      choice.setContentDescription(spokenTitle
          + (englishGuides() && !app.originalName.equals(spokenTitle) ? " · " + app.originalName : "")
          + (spokenDescription.isEmpty() ? "" : " · " + spokenDescription));
      setExamine(choice, v -> {
        sound("open");
        definition(v, name, reading, app.originalName
            + (detail == StudyMenu.OTHER ? "" : " · " + detail.english), null);
        return true;
      });
      choice.setAccessibilityDelegate(ENGLISH_APP_NAME_ACTION);
      if (!paired) choices.addView(choice, lp(-1, -2));
      else {
        if ((index & 1) == 0) {
          pair = row();
          pair.setBaselineAligned(false);
          choices.addView(pair, lp(-1, -2));
        } else gap(pair, 7);
        pair.addView(choice, new LinearLayout.LayoutParams(0, -2, 1f));
        index++;
      }
    }
    if (pair != null && (index & 1) != 0) {
      gap(pair, 7);
      pair.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1f));
    }

    // The chalk/eraser on the wood tray are just flat pixels, never separate controls.
    gap(choices, 3);
    LinearLayout chalkTray = row();
    chalkTray.setGravity(Gravity.BOTTOM | Gravity.START);
    chalkTray.setBackgroundColor(oledBlack ? 0xff3d2e21 : 0xff6d5036);
    chalkTray.setPaddingRelative(dp(6), 0, dp(6), dp(2));
    chalkTray.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    View chalkStick = new View(this), eraser = new View(this);
    chalkStick.setBackgroundColor(chalk);
    eraser.setBackgroundColor(wood);
    chalkTray.addView(chalkStick, lp(15, 2));
    gap(chalkTray, 6);
    chalkTray.addView(eraser, lp(18, 4));
    choices.addView(chalkTray, lp(-1, 8));

    activeMenu[0] = showConsole(dialogBuilder().returnFocusTo(opener).setView(choices)
        .pinActions().setNegativeButton("戻る", null), "学ぶ");
  }

  private void addDailyCard(LinearLayout parent, boolean tight) {
    addDailyCard(parent, tight, 0f);
  }

  private void addDailyCard(LinearLayout parent, boolean tight, float extraHeightWeight) {
    LinearLayout split = row();
    split.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    split.setBaselineAligned(false);
    int cardHeight = tight ? 53 : 62;

    LinearLayout shell = row();
    shell.setGravity(Gravity.CENTER_VERTICAL);
    shell.setBaselineAligned(false);
    shell.setBackground(utilityPlate(false));
    shell.setPadding(dp(7), dp(3), dp(7), dp(3));
    dailyCard = shell;
    LinearLayout words = col();
    dailyWordContent = words;
    TextView caption = fitText("今日の言葉", 10, 8, 1, accent);
    caption.setGravity(Gravity.CENTER);
    FrameLayout captionRow = new FrameLayout(this);
    captionRow.addView(caption, new FrameLayout.LayoutParams(-1, -1));
    dailySavedMark = text("✓", 10, accent);
    dailySavedMark.setGravity(Gravity.CENTER);
    dailySavedMark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    dailySavedMark.setVisibility(View.INVISIBLE);
    captionRow.addView(dailySavedMark, new FrameLayout.LayoutParams(dp(13), -1, Gravity.END));
    words.addView(captionRow, lp(-1, 13));
    dailyLabel = fitText("", tight ? 25 : 29, 11, 1, fg);
    dailyLabel.setGravity(Gravity.CENTER);
    words.addView(dailyLabel, new LinearLayout.LayoutParams(-1, 0, 1));
    shell.addView(words, new LinearLayout.LayoutParams(0, -1, 1));
    press(shell, () -> showDailyDefinition(shell), "open", null, null, null);
    shell.setContentDescription("今日の言葉 · Word of the day");
    setExamine(shell, v -> {
      sound("open");
      showDailyDefinition(v);
      return true;
    });
    shell.setOnTouchListener(new TrainCardTouch(shell, examineTouch,
        () -> performWithFeedback("select", this::advanceDailyWord),
        () -> dailyCanLoad() && dailyCard == shell));
    shell.setAccessibilityDelegate(new View.AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(
          View host, android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        info.removeAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
            android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, "意味を見る · Open definition"));
        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
            R.id.daily_next_word_action, "次の言葉 · Next word"));
      }

      @Override public boolean performAccessibilityAction(View host, int action, Bundle arguments) {
        if (action == R.id.daily_next_word_action && host == dailyCard && dailyCanLoad()) {
          performWithFeedback("select", MainActivity.this::advanceDailyWord);
          return true;
        }
        return super.performAccessibilityAction(host, action, arguments);
      }
    });
    split.addView(shell, new LinearLayout.LayoutParams(0, -1, 1f));
    gap(split, tight ? 4 : 7);
    dailyTrain = new ShinkansenView(this, oledBlack, lightNavigation);
    dailyTrain.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    dailyTrain.setMotionEnabled(active && motion());
    dailyTrain.setStaticMode(flag(TRAIN_STATIC, false));
    dailyTrain.setExpress(trainExpress);
    dailyTrain.setTrainModel(TrainRoster.read(get(TrainRoster.PREF, "")).model);
    ConsoleShellDrawable bezel = utilityPlate(false);
    FrameLayout trainCard = new FrameLayout(this) {
      @Override protected void dispatchDraw(android.graphics.Canvas canvas) {
        int checkpoint = canvas.save();
        if (bezel.clipToFace(canvas)) super.dispatchDraw(canvas);
        canvas.restoreToCount(checkpoint);
        bezel.drawFaceLip(canvas);
      }

      @Override public void onInitializeAccessibilityNodeInfo(
          android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.ToggleButton.class.getName());
        info.setCheckable(true);
        info.setChecked(isSelected());
      }
    };
    dailyTrainCard = trainCard;
    trainCard.setBackground(bezel);
    trainCard.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    ShinkansenView train = dailyTrain;
    trainCard.addView(train, new FrameLayout.LayoutParams(-1, -1));
    describeTrainCard(trainCard, flag(TRAIN_STATIC, false));
    trainCard.setTag(R.id.examine_touch_custom, true);
    press(trainCard, () -> {
      boolean showStatic = !flag(TRAIN_STATIC, false);
      put(TRAIN_STATIC, showStatic);
      train.setStaticMode(showStatic);
      describeTrainCard(trainCard, showStatic);
    }, "select", "列車と砂嵐", "れっしゃとすなあらし",
        "Train and TV static. Tap to switch between the moving landscape and a retro TV signal.");
    setExamine(trainCard, opener -> {
      showTrainStation(opener, train, -1);
      return true;
    });
    java.util.function.BooleanSupplier trainAvailable = () ->
        active && screenInteractive && dailyTrain == train && !LauncherDialog.isShowing(this);
    Runnable changeSpeed = () -> performWithFeedback("select", () -> {
      boolean wasStatic = flag(TRAIN_STATIC, false);
      trainExpress = TrainSpeedAction.nextExpress(trainExpress, wasStatic);
      train.setExpress(trainExpress);
      if (wasStatic) {
        put(TRAIN_STATIC, false);
        train.setStaticMode(false);
      }
      describeTrainCard(trainCard, false);
    });
    trainCard.setAccessibilityDelegate(new View.AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(
          View host, android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        if (!host.isEnabled()) return;
        info.removeAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK);
        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
            android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK,
            "駅で列車を選ぶ · Choose a train at the station"));
        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
            R.id.train_speed_action, TrainSpeedAction.label(trainExpress, flag(TRAIN_STATIC, false))));
      }

      @Override public boolean performAccessibilityAction(View host, int action, Bundle arguments) {
        if (action != R.id.train_speed_action)
          return super.performAccessibilityAction(host, action, arguments);
        if (host != trainCard || !host.isEnabled() || !host.isAttachedToWindow()
            || !host.isShown() || !host.hasWindowFocus() || !trainAvailable.getAsBoolean()) return false;
        changeSpeed.run();
        return true;
      }
    });
    trainCard.setOnTouchListener(new TrainCardTouch(trainCard, examineTouch, changeSpeed, trainAvailable));
    split.addView(trainCard, new LinearLayout.LayoutParams(0, -1, 1f));
    parent.addView(split, new LinearLayout.LayoutParams(-1, dp(cardHeight), extraHeightWeight));
  }

  private void describeTrainCard(View card, boolean staticMode) {
    card.setSelected(staticMode);
    TrainRoster.Choice choice = TrainRoster.read(get(TrainRoster.PREF, ""));
    String scenery = TrainSpeedAction.description(trainExpress, staticMode);
    card.setContentDescription(scenery
        + " " + choice.title + " · " + choice.english + "."
        + " Hold to open the train station.");
  }

  private void showTrainStation(View opener, ShinkansenView train, int restoreScroll) {
    if (dailyTrain != train || !opener.isAttachedToWindow()) return;
    Configuration config = getResources().getConfiguration();
    boolean landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE;
    boolean wide = landscape && config.screenWidthDp >= 460 && config.screenHeightDp >= 220;
    boolean compact = landscape && !wide;
    TrainRoster.Choice current = TrainRoster.read(get(TrainRoster.PREF, ""));
    LinearLayout station = wide ? row() : col();
    LinearLayout platformPane = compact ? row() : col();
    if (compact) platformPane.setGravity(Gravity.CENTER_VERTICAL);
    station.setGravity(Gravity.TOP);
    station.addView(platformPane, wide
        ? new LinearLayout.LayoutParams(0, -1, 5f) : lp(-1, -2));
    String spokenTitle = show("彦星駅", "ひこぼしえき") + " · Hikoboshi Station";
    station.setAccessibilityPaneTitle(spokenTitle);
    int signFace = lightNavigation ? 0xff23505a : 0xff172a35;
    int boardFace = lightNavigation ? 0xff203441 : 0xff111b25;
    int signInk = 0xfff5f7ed;
    int boardInk = 0xffffdd90;
    int boardSoft = 0xffd4dfdf;

    // A real sign above the tracks, then one continuous departure board (no button plates).
    LinearLayout sign = col();
    sign.setBackgroundColor(signFace);
    sign.setPaddingRelative(dp(12), dp(compact ? 3 : 5), dp(12), dp(compact ? 4 : 6));
    LinearLayout name = label("彦星駅", "ひこぼしえき", 17, signInk, boardSoft, "Hikoboshi Station");
    name.setAccessibilityHeading(true);
    name.setContentDescription(spokenTitle);
    explainLabel(name, "彦星駅", "ひこぼしえき", "Hikoboshi Station. Choose a train for the Home scenery card.");
    sign.addView(name, lp(-1, -2));
    platformPane.addView(sign, compact
        ? new LinearLayout.LayoutParams(0, -2, 1f) : lp(-1, -2));
    TrainStationArt platformArt = new TrainStationArt(this, current.model, lightNavigation);
    platformPane.addView(platformArt, wide
        ? new LinearLayout.LayoutParams(-1, 0, 1f) : compact ? lp(92, 38) : lp(-1, 78));
    if (wide) {
      gap(platformPane, 8);
      TextView close = button("閉じる", "とじる", "Close station", () -> {
        if (trainStationDialog != null) trainStationDialog.dismiss();
      });
      platformPane.addView(close, lp(-1, -2));
    }
    gap(station, wide ? 12 : compact ? 4 : 8);

    LinearLayout departures = col();
    departures.setBackgroundColor(boardFace);
    LinearLayout board = col();
    board.setBackgroundColor(boardFace);
    TextView heading = text(show("番線  /  発車案内", "ばんせん  /  はっしゃあんない"), 12, boardInk);
    if (englishGuides()) heading.setText(englishGuideText("番線  /  発車案内", "Departures", boardSoft));
    heading.setPaddingRelative(dp(10), dp(6), dp(9), dp(5));
    heading.setContentDescription(show("番線、発車案内", "ばんせん、はっしゃあんない")
        + " · Departures");
    heading.setAccessibilityHeading(true);
    explainLabel(heading, "番線・発車案内", "ばんせん・はっしゃあんない",
        "Platform and departures. Tap a row to choose the train you want.");
    departures.addView(heading, lp(-1, -2));
    final TrainRoster.Choice[] selection = {current};
    java.util.EnumMap<TrainRoster.Choice, java.util.function.Consumer<Boolean>> rowStyles =
        new java.util.EnumMap<>(TrainRoster.Choice.class);
    for (TrainRoster.Choice choice : TrainRoster.Choice.values()) {
      View rule = new View(this);
      rule.setBackgroundColor(0xff435564);
      rule.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      board.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
      String platform = Integer.toString(choice.ordinal() + 1);
      LinearLayout entry = row();
      entry.setGravity(Gravity.CENTER_VERTICAL);
      entry.setMinimumHeight(dp(48));
      entry.setPaddingRelative(dp(8), dp(5), dp(8), dp(5));
      StateListDrawable states = new StateListDrawable();
      states.addState(new int[] {android.R.attr.state_pressed}, new ColorDrawable(0xff426068));
      states.addState(new int[] {android.R.attr.state_focused}, new ColorDrawable(0xff39565c));
      states.addState(new int[] {android.R.attr.state_selected}, new ColorDrawable(0xff304947));
      states.addState(new int[0], new ColorDrawable(boardFace));
      entry.setBackground(states);

      TextView number = text(platform, 14, boardInk);
      number.setGravity(Gravity.CENTER);
      number.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      entry.addView(number, lp(25, 25));
      gap(entry, 8);
      LinearLayout caption = label(choice.title, choice.reading, 15, signInk, boardSoft, choice.english);
      TextView trainName = (TextView) caption.getChildAt(caption.getChildCount() - 1);
      boolean readingVisible = ruby() && caption.getChildCount() > 1
          && caption.getChildAt(0).getVisibility() == View.VISIBLE;
      String spokenTrain = trainName.getText().toString()
          + (readingVisible ? " · " + choice.reading : "")
          + " · " + choice.english;
      caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
      String status = englishGuides() ? "✓ Selected" : "✓ " + show("選択中", "せんたくちゅう");
      TextView badge = text(status, 11, boardInk);
      caption.addView(badge, lp(-1, -2));
      entry.addView(caption, new LinearLayout.LayoutParams(0, -2, 1f));
      gap(entry, 4);
      android.widget.ImageView sprite = new android.widget.ImageView(this);
      android.graphics.drawable.BitmapDrawable art = new android.graphics.drawable.BitmapDrawable(
          getResources(), ShinkansenView.trainBitmap(choice.model));
      art.setFilterBitmap(false);
      sprite.setImageDrawable(art);
      sprite.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
      sprite.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      entry.addView(sprite, lp(39, 16));
      String platformLabel = "番線 " + platform + " · Platform " + platform + " · ";
      java.util.function.Consumer<Boolean> rowStyle = selected -> {
        entry.setSelected(selected);
        number.setTextColor(selected ? boardFace : boardInk);
        number.setBackgroundColor(selected ? boardInk : 0xff353e41);
        trainName.setTextColor(selected ? boardInk : signInk);
        badge.setVisibility(selected ? View.VISIBLE : View.GONE);
        entry.setContentDescription(platformLabel + spokenTrain
            + (selected ? " · 選択中 · Selected" : ""));
      };
      rowStyles.put(choice, rowStyle);
      rowStyle.accept(choice == current);
      press(entry, () -> {
        if (choice == selection[0]) return;
        rowStyles.get(selection[0]).accept(false);
        selection[0] = choice;
        rowStyle.accept(true);
        put(TrainRoster.PREF, choice.stored);
        platformArt.showTrain(choice.model, motion() && active && screenInteractive);
        if (dailyTrain == train && opener.isAttachedToWindow()) {
          train.setTrainModel(choice.model);
          describeTrainCard(opener, flag(TRAIN_STATIC, false));
        }
        entry.announceForAccessibility(choice.english + " selected.");
      }, "select", null, null, null);
      explainLabel(entry, choice.title, choice.reading, choice.explanation);
      entry.setAccessibilityDelegate(ENGLISH_MEANING_ACTION);
      board.addView(entry, lp(-1, -2));
    }
    // Landscape uses one scroll surface. In compact landscape the preview and
    // Close occupy fixed tiers; the departure viewport gets the remaining safe height.
    ScrollView departureViewport = new ScrollView(this) {
      @Override public boolean dispatchTouchEvent(MotionEvent event) {
        ViewParent parent = getParent();
        if (parent != null && event.getActionMasked() == MotionEvent.ACTION_DOWN)
          parent.requestDisallowInterceptTouchEvent(true);
        boolean handled = super.dispatchTouchEvent(event);
        if (parent != null && (event.getActionMasked() == MotionEvent.ACTION_UP
            || event.getActionMasked() == MotionEvent.ACTION_CANCEL))
          parent.requestDisallowInterceptTouchEvent(false);
        return handled;
      }
    };
    departureViewport.setClipToPadding(false);
    departureViewport.addView(board, new ScrollView.LayoutParams(-1, -2));
    departureViewport.setVerticalScrollBarEnabled(true);
    int boardHeight = Math.max(72, Math.min(292, config.screenHeightDp - 202));
    departures.addView(departureViewport, landscape
        ? new LinearLayout.LayoutParams(-1, 0, 1f) : lp(-1, boardHeight));
    station.addView(departures, wide ? new LinearLayout.LayoutParams(0, -1, 6f)
        : compact ? new LinearLayout.LayoutParams(-1, 0, 1f) : lp(-1, -2));
    LauncherDialog.Builder builder = dialogBuilder().returnFocusTo(opener).setView(station);
    if (wide) builder.fitPane(796, 460);
    else {
      // Fit only the compact landscape shell; keep the stock native Close action.
      if (compact) builder.fitPane(430, 460);
      builder.pinActions().setNegativeButton("閉じる", null);
    }
    if (restoreScroll < 0) sound("open");
    LauncherDialog dialog = builder.create()
        .show(dialogueTop(), well, edge, fg, accent, restoreScroll < 0 && motion());
    if (!dialog.isPresented()) return;
    trainStationDialog = dialog;
    trainStationDepartures = departureViewport;
    station.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
      @Override public void onViewAttachedToWindow(View view) {}
      @Override public void onViewDetachedFromWindow(View view) {
        if (trainStationDialog == dialog) {
          trainStationDialog = null;
          trainStationDepartures = null;
        }
        station.removeOnAttachStateChangeListener(this);
      }
    });
    if (restoreScroll > 0) {
      ViewTreeObserver observer = departureViewport.getViewTreeObserver();
      observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
        @Override public boolean onPreDraw() {
          (observer.isAlive() ? observer : departureViewport.getViewTreeObserver())
              .removeOnPreDrawListener(this);
          if (trainStationDialog == dialog && departureViewport == trainStationDepartures
              && departureViewport.isAttachedToWindow())
            departureViewport.scrollTo(0, restoreScroll);
          return true;
        }
      });
    }
  }

  private void syncDailyWordDay(long day) {
    if (dailyWordDay == day) return;
    cancelDailyLookup();
    dailyWordDay = day;
    dailyOffset = DailyWordIndex.cursorOffset(day, get(DailyWordIndex.cursorKey(day), null));
    dailyWord = null;
    dailyDictionaryResolved = dailyDictionaryFailed = false;
    dailyRecent.clear();
  }

  private void updateDaily(long day) {
    if (dailyLabel == null) return;
    syncDailyWordDay(day);
    setDailyWord(dailyWord == null ? fallbackDailyWord(day, dailyOffset) : dailyWord);
    if (!dailyDictionaryResolved && dailyLookup == null) requestDailyWord(day, dailyOffset, false);
  }

  private boolean dailyCanLoad() {
    return active && screenInteractive && !degraded && !isFinishing() && !isDestroyed()
        && dailyLabel != null && page.equals("home") && !expanding && !io.isShutdown();
  }

  private void refreshVisibleDaily() {
    if (dailyCanLoad()) updateDaily(now().toLocalDate().toEpochDay());
  }

  private void showDailyDefinition(View anchor) {
    if (dailyWord != null && anchor == dailyCard)
      definition(anchor, dailyWord, this::updateDailySavedMark);
  }

  private void advanceDailyWord() {
    if (!dailyCanLoad()) return;
    long day = now().toLocalDate().toEpochDay();
    syncDailyWordDay(day);
    int advance = DailyWordIndex.next(dailyLookup == null ? dailyOffset : dailyLookup.advance);
    if (dailyDictionaryFailed) finishDailyWord(day, advance, null, true);
    else requestDailyWord(day, advance, true);
  }

  private void requestDailyWord(long day, int advance, boolean manual) {
    if (!dailyCanLoad()) return;
    cancelDailyLookup();
    if (!dictionaryWarm) {
      dictionaryWarm = true;
      keepDictionaryWarmFor(5_000L);
    }
    DailyLookup request = new DailyLookup(day, advance, manual);
    dailyLookup = request;
    io.execute(request);
  }

  private void cancelDailyLookup() {
    DailyLookup request = dailyLookup;
    dailyLookup = null;
    if (request != null) {
      request.signal.cancel();
      io.remove(request);
    }
  }

  private static String dailyWordKey(Lexicon.Word word) {
    return word.kanji + "\n" + word.kana;
  }

  private final class DailyLookup implements Runnable {
    final long day;
    final int advance;
    final boolean manual;
    final Set<String> recent = new HashSet<>(dailyRecent);
    final CancellationSignal signal = new CancellationSignal();

    DailyLookup(long day, int advance, boolean manual) {
      this.day = day;
      this.advance = advance;
      this.manual = manual;
    }

    @Override public void run() {
      Lexicon.Word found = null;
      int chosen = advance;
      try {
        // The bundled corpus has at most five entries for any writing + reading.
        // Even an adversarial ordering leaves a fresh word within this fixed bound.
        for (int i = 0; i <= 5 * DAILY_RECENT_LIMIT; i++) {
          found = dictionary.dailyWord(day, chosen, signal);
          if (found == null || !recent.contains(dailyWordKey(found))) break;
          found = null;
          if (i < 5 * DAILY_RECENT_LIMIT) chosen = DailyWordIndex.next(chosen);
        }
      } catch (java.io.IOException | RuntimeException unavailable) {
        found = null; // A damaged, missing, or cancelled dictionary never prevents Home opening.
      }
      if (signal.isCanceled()) return;
      Lexicon.Word result = found;
      int resultOffset = chosen;
      handler.post(() -> {
        if (dailyLookup != this) return;
        dailyLookup = null;
        if (dailyCanLoad() && dailyWordDay == day) finishDailyWord(day, resultOffset, result, manual);
      });
    }
  }

  private void finishDailyWord(long day, int offset, Lexicon.Word result, boolean manual) {
    dailyDictionaryResolved = true;
    dailyDictionaryFailed = result == null;
    dailyOffset = offset;
    Lexicon.Word word = result == null ? fallbackDailyWord(day, offset) : result;
    setDailyWord(word);
    if (result != null) {
      String key = dailyWordKey(word);
      dailyRecent.remove(key);
      dailyRecent.addLast(key);
      if (dailyRecent.size() > DAILY_RECENT_LIMIT) dailyRecent.removeFirst();
    }
    if (manual) {
      put(DailyWordIndex.cursorKey(day), day + ":" + offset);
      if (dailyWordContent != null) enter(dailyWordContent, 4, 195);
      if (dailyCard != null) dailyCard.announceForAccessibility(word.kanji);
    }
  }

  private Lexicon.Word fallbackDailyWord(long day, int advance) {
    if (dailyRotation == null) dailyRotation = new DailyWordRotation(Lexicon.WORDS.length);
    return Lexicon.WORDS[dailyRotation.index(day, advance)];
  }

  private void setDailyWord(Lexicon.Word next) {
    boolean changed = next != dailyWord;
    dailyWord = next;
    if (changed || dailyLabel.length() == 0) {
      if (ruby() && !dailyWord.kana.equals(dailyWord.kanji) && !dailyWord.kana.isEmpty()) {
        SpannableString rubyWord = new SpannableString(dailyWord.kanji);
        rubyWord.setSpan(new RubySpan(dailyWord.kana, muted), 0, rubyWord.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        dailyLabel.setText(rubyWord);
      } else dailyLabel.setText(show(dailyWord.kanji, dailyWord.kana));
    }
    if (changed || dailySavedMark.getTag() == null) updateDailySavedMark();
  }

  private void updateDailySavedMark() {
    if (dailySavedMark == null || dailyCard == null || dailyWord == null) return;
    boolean saved = savedWords.isSaved(dailyWord);
    dailySavedMark.setTag(saved);
    dailySavedMark.setVisibility(saved ? View.VISIBLE : View.INVISIBLE);
    dailyCard.setContentDescription("今日の言葉 · " + dailyWord.kanji + " · " + dailyWord.meaning
        + (saved ? " · 保存済み · Saved word" : ""));
  }

  private final class HorizonView extends View {
    private final android.graphics.Paint paint =
        new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path far = new android.graphics.Path();
    private final android.graphics.Path near = new android.graphics.Path();
    private final int terrainInk = blend(accent, bg, .72f) & 0x00ffffff;
    private final int skyInk = accent & 0x00ffffff;
    private final float sunRadius = dp(13), starRadius = dp(1);

    HorizonView() {
      super(MainActivity.this);
      setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
      far.rewind();
      far.moveTo(0, h);
      far.lineTo(w * .29f, h * .67f);
      far.lineTo(w * .47f, h * .80f);
      far.lineTo(w * .68f, h * .38f);
      far.lineTo(w * .84f, h * .70f);
      far.lineTo(w, h * .56f);
      far.lineTo(w, h);
      far.close();
      near.rewind();
      near.moveTo(0, h);
      near.lineTo(w * .21f, h * .83f);
      near.lineTo(w * .39f, h * .90f);
      near.lineTo(w * .60f, h * .77f);
      near.lineTo(w * .81f, h * .89f);
      near.lineTo(w, h * .77f);
      near.lineTo(w, h);
      near.close();
    }

    @Override protected void onDraw(android.graphics.Canvas canvas) {
      float w = getWidth(), h = getHeight();
      paint.setColor(terrainInk | (65 << 24));
      canvas.drawPath(far, paint);
      paint.setColor(terrainInk | (87 << 24));
      canvas.drawPath(near, paint);
      paint.setColor(skyInk | (69 << 24));
      canvas.drawCircle(w * .69f, h * .20f, sunRadius, paint);
      paint.setColor(skyInk | (92 << 24));
      for (int i = 1; i < 9; i++)
        canvas.drawCircle(w * (.44f + i * .055f), h * (.10f + (i * 19 % 71) / 170f), starRadius, paint);
    }
  }

  private HomeWeather.City savedHomeCity() {
    String id = get(HomeWeather.City.HOME_PREF, "");
    return id.isEmpty() ? null : HomeWeather.City.homeForId(id);
  }

  private HomeWeather.City homeCity() {
    HomeWeather.City city = savedHomeCity();
    return city == null ? HomeWeather.City.ATLANTA : city;
  }

  private ZoneId clockZone(boolean tokyo) {
    return AppearanceMode.clockZone(get("mode", AppearanceMode.DEFAULT),
        tokyo, ZoneId.systemDefault(), savedHomeCity());
  }

  private String homeSeason(ZonedDateTime dateTime) {
    return CalendarText.season(dateTime.toLocalDate(),
        !flag("tokyo", false) && homeCity().lat < 0);
  }

  private ZonedDateTime now() {
    return now(flag("tokyo", false));
  }

  private ZonedDateTime now(boolean tokyo) {
    return ZonedDateTime.now(clockZone(tokyo));
  }

  private static final DateTimeFormatter HOME_CLOCK_TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
  private static final DateTimeFormatter HOME_ENGLISH_DATE = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH);
  private static final DateTimeFormatter HOME_ENGLISH_WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH);

  private ZoneId practiceHomeZone() {
    HomeWeather.City city = savedHomeCity();
    return PracticeFlame.homeZone(city == null ? null : city.zone, ZoneId.systemDefault());
  }

  private long lastPracticeMark() {
    try {
      return prefs.getLong(PracticeFlame.MARKED_AT_PREF, PracticeFlame.UNMARKED);
    } catch (ClassCastException invalid) {
      return PracticeFlame.UNMARKED;
    }
  }

  private void togglePracticeToday(View target) {
    if (target != practiceFlame
        || !PracticeFlame.showOnPage(flag(PracticeFlame.SHOW_PREF, false), page, expanding)) return;
    java.time.Instant now = java.time.Instant.now();
    ZoneId zone = practiceHomeZone();
    long next = PracticeFlame.afterTap(lastPracticeMark(), now, zone);
    boolean undo = next == PracticeFlame.UNMARKED;
    SharedPreferences.Editor edit = prefs.edit();
    if (undo) edit.remove(PracticeFlame.MARKED_AT_PREF);
    else edit.putLong(PracticeFlame.MARKED_AT_PREF, next);
    edit.apply();
    syncPracticeFlame();
    sound(undo ? "back" : "complete");
  }

  private void syncPracticeFlame() {
    handler.removeCallbacks(practiceRollover);
    if (practiceFlame == null) return;
    java.time.Instant now = java.time.Instant.now();
    ZoneId zone = practiceHomeZone();
    long delay = PracticeFlame.resetDelay(lastPracticeMark(), now, zone);
    updatePracticeFlame(delay > 0);
    if (delay > 0 && active && screenInteractive && !degraded)
      handler.postDelayed(practiceRollover, delay);
  }

  private void updatePracticeFlame(boolean lit) {
    if (practiceFlame.getContentDescription() != null && practiceFlame.isSelected() == lit) return;
    practiceFlame.setSelected(lit);
    int tint = lit ? PracticeFlame.EMBER : HomeKanjiGlow.NONE;
    int ink = PracticeFlame.ink(tint, lightNavigation, readableSecondary(muted, well, bg), well, bg);
    applyHomeKanjiInk(practiceFlame, ink, tint);
    String state = lit ? "今日は練習済み。タップで取り消す · Today marked. Tap to undo"
        : "今日の練習を記録 · Mark today’s practice";
    practiceFlame.setContentDescription("火 · Practice flame · " + state);
  }

  private void updateClock() {
    if (date == null && weekday == null) return;
    boolean tokyo = flag("tokyo", false);
    ZonedDateTime t = now(tokyo);
    updateStatusWeekday(t);
    if (date == null) return;
    long minute = t.toEpochSecond() / 60;
    if (renderedMinute == minute && !lastGreeting.isEmpty() && lastTime != null
        && lastTime.getZone().equals(t.getZone())) return;
    boolean newHeader = renderedMinute == Long.MIN_VALUE;
    renderedMinute = minute;
    DayPart part = DayPart.at(t.getHour());
    if (dailyTrain != null) dailyTrain.setScene(tokyo, part == DayPart.NIGHT);
    boolean newDate = lastTime == null || !lastTime.toLocalDate().equals(t.toLocalDate())
        || !lastTime.getZone().equals(t.getZone());
    boolean newDayPart = lastTime == null || part != DayPart.at(lastTime.getHour());
    if (newDate) lastGreeting = "";
    lastTime = t;
    if (newHeader || newDate) {
      String ds = t.getMonthValue() + "月" + t.getDayOfMonth() + "日";
      String dr = CalendarText.dateReading(t.toLocalDate());
      updateDaily(t.toLocalDate().toEpochDay());
      if (ruby()) {
        SpannableString rd = new SpannableString(ds);
        String[] parts = dr.split(" ");
        int divide = ds.indexOf('月') + 1;
        if (parts.length >= 2) {
          rd.setSpan(new RubySpan(parts[0], muted), 0, divide, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
          rd.setSpan(new RubySpan(parts[1], muted), divide, ds.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        date.setText(rd);
      } else if (englishGuides()) date.setText(englishGuideText(ds, t.format(HOME_ENGLISH_DATE), muted));
      else date.setText(show(ds, dr));
      explainLabel(date, ds, dr, t.format(HOME_ENGLISH_DATE));
      String s = homeSeason(t);
      Lexicon.Word w = Lexicon.get(s);
      season.setText(show(s, w.kana));
      season.setContentDescription(s + " · 季節 · Season");
      applyHomeKanjiGlow(season, flag("seasonColor", true) ? HomeKanjiGlow.season(s) : HomeKanjiGlow.NONE, fg);
    }
    String time = t.format(HOME_CLOCK_TIME);
    clock.setText(time);
    String timeReading = ClockReading.kana(t.getHour(), t.getMinute());
    clock.setContentDescription(time + " · " + timeReading + " · Time");
    explainLabel(clock, time, timeReading, null);
    if (dayPart != null && (newHeader || newDayPart)) {
      dayPart.setText(part.kanji);
      applyHomeKanjiGlow(dayPart, HomeKanjiGlow.dayPart(part), fg);
      dayPart.setContentDescription(part.kanji + " · 時間帯 · " + part.meaning);
    }
    String greeting =
        CalendarText.greeting(
            t.withZoneSameInstant(clockZone(false)),
            t.withZoneSameInstant(clockZone(true)),
            tokyo,
            get("name", ""),
            salt,
            flag("simpleGreeting", false),
            homeCity().lat < 0);
    if (!lastGreeting.equals(greeting) || greet.length() == 0) {
      greetingOffset = -1;
      lastGreeting = greeting;
      greet.setText(englishGuides()
          ? englishGuideText(greeting, GreetingEnglish.translate(greeting), muted)
          : annotate(greeting));
    }
    updateHomeWeather();
  }

  private void updateStatusWeekday(ZonedDateTime selected) {
    if (weekday == null) return;
    long day = selected.toLocalDate().toEpochDay();
    if (displayedWeekday == day) return;
    displayedWeekday = day;
    String title = CalendarText.weekday(selected.toLocalDate());
    String reading = WEEKDAY_READINGS[selected.getDayOfWeek().getValue() - 1];
    String english = selected.format(HOME_ENGLISH_WEEKDAY);
    weekday.setText(compactStatusWeekday && title.length() > 1 ? title.substring(0, 1) : title);
    applyHomeKanjiGlow(weekday, HomeKanjiGlow.weekday(selected.getDayOfWeek()), fg);
    weekday.setContentDescription(title + " · " + reading + " · " + english);
    explainLabel(weekday, title, reading, english);
  }

  private void applyHomeKanjiGlow(TextView view, int tint, int foreground) {
    applyHomeKanjiInk(view, HomeKanjiGlow.ink(tint, lightNavigation, foreground, well, bg), tint);
  }

  private void applyHomeKanjiInk(TextView view, int ink, int tint) {
    if (view.getCurrentTextColor() != ink) view.setTextColor(ink);
    int shadow = HomeKanjiGlow.shadow(tint, lightNavigation);
    if (view.getShadowColor() != shadow)
      view.setShadowLayer(shadow == 0 ? 0f : dp(lightNavigation ? 1.5f : 2.0f), 0f, 0f, shadow);
  }

  private int readableSecondary(int preferred, int top, int bottom) {
    return AppIconPalette.contrast(preferred, top) >= 4.5
        && AppIconPalette.contrast(preferred, bottom) >= 4.5 ? preferred : fg;
  }

  private void updateHomeWeather() {
    if (weatherMarker == null || localWeather == null || tokyoWeather == null) return;
    boolean enabled = flag("homeWeather", true) && !needsFirstCity();
    weatherMarker.setVisibility(enabled ? View.VISIBLE : View.GONE);
    ((View) localWeather.getParent()).setVisibility(enabled ? View.VISIBLE : View.GONE);
    if (!enabled) {
      applyHomeKanjiGlow(weatherMarker, HomeKanjiGlow.NONE, readableSecondary(muted, well, bg));
      if (dailyTrain != null) dailyTrain.setWeather(HomeWeather.Condition.UNAVAILABLE);
      return;
    }
    long now = System.currentTimeMillis();
    HomeWeather.City home = homeCity();
    HomeWeather.Reading local = readHomeWeather(home);
    HomeWeather.Reading tokyo = readHomeWeather(HomeWeather.City.TOKYO);
    requestHomeWeatherIfNeeded(home, local, tokyo, now);
    HomeWeather.City selected = HomeWeather.City.selected(flag("tokyo", false), home);
    displayWeatherTemperature(localWeather, home, local, now, selected);
    displayWeatherTemperature(tokyoWeather, HomeWeather.City.TOKYO, tokyo, now, selected);
    HomeWeather.Reading current = selected == HomeWeather.City.TOKYO ? tokyo : local;
    HomeWeather.Condition condition = HomeWeather.visibleCondition(current, now);
    if (dailyTrain != null) dailyTrain.setWeather(condition);
    HomeWeather.Availability availability = HomeWeather.availability(current, now, weatherInFlight);
    boolean loading = availability == HomeWeather.Availability.LOADING;
    String glyph = loading ? "…" : condition.glyph;
    if (!TextUtils.equals(weatherMarker.getText(), glyph)) weatherMarker.setText(glyph);
    applyHomeKanjiGlow(weatherMarker, HomeKanjiGlow.weather(condition),
        readableSecondary(condition == HomeWeather.Condition.UNAVAILABLE
            || availability == HomeWeather.Availability.CACHED ? muted : fg, well, bg));
    String value = HomeWeather.temperatureDescription(current, now, weatherInFlight);
    String details = selected.english + " · " + (loading ? value : condition.english
        + (availability == HomeWeather.Availability.UNAVAILABLE ? "" : " · " + value));
    if (!TextUtils.equals(weatherMarker.getContentDescription(), details)) {
      weatherMarker.setContentDescription(details);
      explainLabel(weatherMarker, condition.japanese, condition.reading,
          details + "\n\nWeather data: Open-Meteo (CC BY 4.0).");
    }
  }

  private void requestHomeWeatherIfNeeded(HomeWeather.City home, HomeWeather.Reading local, HomeWeather.Reading tokyo, long now) {
    if (!active || !screenInteractive || weatherInFlight || weatherIo.isShutdown()
        || (local != null && local.fresh(now) && tokyo != null && tokyo.fresh(now))) return;
    long elapsed = SystemClock.elapsedRealtime();
    Long lastAttempt = weatherAttempts.get(home);
    if (lastAttempt != null && elapsed - lastAttempt < 10 * 60_000L) return;
    ConnectivityManager manager = statusNetworkManager;
    if (manager != null) {
      if (!weatherNetwork.canAttempt(manager::getActiveNetwork)) return;
    } else {
      // A failed or unavailable subscription has no reliable cached state.
      ConnectivityManager fallback = getSystemService(ConnectivityManager.class);
      if (fallback == null || fallback.getActiveNetwork() == null) return;
    }
    weatherAttempts.put(home, elapsed);
    weatherInFlight = true;
    weatherIo.execute(() -> {
      if (!weatherForeground || !screenInteractive) {
        handler.post(() -> {
          weatherInFlight = false;
          if (isDestroyed()) return;
          // This dispatch never opened a connection: preserve the previous retry budget.
          if (java.util.Objects.equals(weatherAttempts.get(home), elapsed)) {
            if (lastAttempt == null) weatherAttempts.remove(home);
            else weatherAttempts.put(home, lastAttempt);
          }
          weatherRetryOnWake = !screenInteractive;
          // If the screen woke while this completion was queued, try the current Home now.
          if (active && screenInteractive) updateHomeWeather();
        });
        return;
      }
      EnumMap<HomeWeather.City, HomeWeather.Reading> fetched = new EnumMap<>(HomeWeather.City.class);
      try {
        fetched = HomeWeatherFetch.fetch(home, System.currentTimeMillis());
      } catch (java.io.IOException | org.json.JSONException | RuntimeException unavailable) {
        // The last usable model reading stays available, and the next retry is throttled.
      }
      EnumMap<HomeWeather.City, HomeWeather.Reading> result = fetched;
      handler.post(() -> {
        weatherInFlight = false;
        if (isDestroyed()) return;
        SharedPreferences.Editor edit = null;
        for (Map.Entry<HomeWeather.City, HomeWeather.Reading> item : result.entrySet()) {
          String key = "homeWeather." + item.getKey().name() + ".";
          HomeWeather.Reading value = item.getValue();
          HomeWeather.Reading previous = readHomeWeather(item.getKey());
          if (previous != null && (previous.reportedAt > value.reportedAt
              || previous.reportedAt == value.reportedAt && previous.celsius == value.celsius
                  && previous.code == value.code)) continue;
          if (edit == null) edit = prefs.edit();
          edit.putLong(key + "at", value.reportedAt).putInt(key + "celsius", value.celsius)
              .putInt(key + "code", value.code);
        }
        if (edit != null) edit.apply();
        if (active) updateHomeWeather();
      });
    });
  }

  private HomeWeather.Reading readHomeWeather(HomeWeather.City city) {
    String key = "homeWeather." + city.name() + ".";
    long reportedAt = prefs.getLong(key + "at", 0L);
    return reportedAt == 0 ? null : new HomeWeather.Reading(
        prefs.getInt(key + "code", -1), prefs.getInt(key + "celsius", 0), reportedAt);
  }

  private void displayWeatherTemperature(TextView view, HomeWeather.City city,
      HomeWeather.Reading reading, long now, HomeWeather.City selected) {
    String label = HomeWeather.label(city, reading, now, weatherInFlight);
    boolean currentCity = city == selected;
    int ink = readableSecondary(currentCity ? blend(fg, accent, .28f) : muted, well, bg);
    if (view.getBackground() == null && currentCity)
      view.setBackground(recessShell(dp(5), dp(1),
          well, bg, insetRim()));
    boolean cached = HomeWeather.availability(reading, now, weatherInFlight)
        == HomeWeather.Availability.CACHED;
    String visualKey = label + '|' + ink + '|' + cached;
    if (!visualKey.equals(view.getTag())) {
      view.setTag(visualKey);
      if (cached) {
        Drawable mark = getDrawable(R.drawable.ic_cached_weather_clock);
        if (mark != null) {
          mark = mark.mutate();
          mark.setTint(ink);
          mark.setBounds(0, 0, dp(8), dp(8));
          int at = city.shortName.length() + 1;
          SpannableStringBuilder withMark = new SpannableStringBuilder(label);
          withMark.insert(at, "\ufffc\u2009");
          withMark.setSpan(new ImageSpan(mark, DynamicDrawableSpan.ALIGN_CENTER), at, at + 1,
              Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
          view.setText(withMark);
        } else view.setText(label);
      } else view.setText(label);
      view.setTextColor(ink);
    }
    String details = city.english + " · " + (currentCity ? "Selected city · " : "")
        + HomeWeather.temperatureDescription(reading, now, weatherInFlight);
    if (!TextUtils.equals(view.getContentDescription(), details)) {
      view.setContentDescription(details);
      explainLabel(view, city.japanese, city.reading,
          details + "\n\nWeather data: Open-Meteo (CC BY 4.0).");
    }
  }

  // Audio-route events only: don't query Wi-Fi or battery, and never poll audio.
  private void watchHeadphoneStatus() {
    if (!active || !screenInteractive || degraded || notchHeadphones == null) {
      stopHeadphoneStatus();
      return;
    }
    if (statusAudioCallback != null) return;
    optionalStartup("Watch headphone status", () -> {
      AudioManager manager = getSystemService(AudioManager.class);
      if (manager == null) return;
      headphoneOutputs.clear();
      AudioDeviceCallback callback = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] devices) {
          if (statusAudioCallback == this) applyHeadphoneOutputs(devices, true);
        }

        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] devices) {
          if (statusAudioCallback == this) applyHeadphoneOutputs(devices, false);
        }
      };
      manager.registerAudioDeviceCallback(callback, handler);
      statusAudioManager = manager;
      statusAudioCallback = callback;
      applyHeadphoneOutputs(manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS), true);
    });
  }

  private void stopHeadphoneStatus() {
    AudioManager manager = statusAudioManager;
    AudioDeviceCallback callback = statusAudioCallback;
    statusAudioManager = null;
    statusAudioCallback = null;
    headphoneOutputs.clear();
    if (manager != null && callback != null)
      optionalStartup("Stop watching headphone status", () -> manager.unregisterAudioDeviceCallback(callback));
  }

  private static int headphoneType(int type) {
    switch (type) {
      case AudioDeviceInfo.TYPE_WIRED_HEADSET:
      case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
      case AudioDeviceInfo.TYPE_USB_HEADSET:
      case AudioDeviceInfo.TYPE_BLE_HEADSET: return 1;
      case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
      case AudioDeviceInfo.TYPE_BLUETOOTH_SCO: return 2;
      default: return 0;
    }
  }

  private void applyHeadphoneOutputs(AudioDeviceInfo[] devices, boolean connected) {
    if (!active || !screenInteractive || degraded) return;
    for (AudioDeviceInfo device : devices) {
      if (device == null || !device.isSink()) continue;
      int kind = headphoneType(device.getType());
      if (kind == 0) continue;
      if (connected) headphoneOutputs.put(device.getId(), kind);
      else headphoneOutputs.delete(device.getId());
    }
    int state = 0;
    for (int i = 0; i < headphoneOutputs.size(); i++) {
      int kind = headphoneOutputs.valueAt(i);
      if (kind == 1) { state = 1; break; }
      state = kind;
    }
    if (state == headphoneConnection) return;
    headphoneConnection = state;
    updateHeadphoneLabel();
    if (root != null && notchHeadphones != null) root.requestApplyInsets();
  }

  private void updateHeadphoneLabel() {
    if (notchHeadphones == null) return;
    boolean bluetooth = headphoneConnection == 2;
    String japanese = bluetooth ? "Bluetooth音声" : "ヘッドホン";
    String reading = bluetooth ? "ブルートゥースおんせい" : "へっどほん";
    String english = bluetooth ? "Bluetooth audio connected" : "Headphones connected";
    notchHeadphones.setContentDescription(japanese + " · " + english);
    explainLabel(notchHeadphones, japanese, reading, english);
  }

  private boolean deviceIndicatorsCanRefresh() {
    return active && screenInteractive && !degraded && notchWifi != null && notchBattery != null;
  }

  private void dirtyWifiIndicator() {
    wifiIndicatorDirty = true;
    connectionIndicators.schedule();
  }

  private void refreshDeviceIndicatorsNow() {
    batteryIndicatorDirty = wifiIndicatorDirty = true;
    connectionIndicators.refreshNow();
  }

  private void updateDeviceIndicators() {
    if (!deviceIndicatorsCanRefresh()) return;
    optionalStartup("Device indicators", () -> {
      if (batteryIndicatorDirty) {
        BatteryManager bm = getSystemService(BatteryManager.class);
        cachedBattery = bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        batteryIndicatorDirty = false;
      }
      if (wifiIndicatorDirty) {
        cachedWifiBars = readWifiBadge();
        wifiIndicatorDirty = false;
      }
      int wifiBars = cachedWifiBars;
      if (wifiRenderedFor != notchWifi || wifiBars != displayedWifiBars) {
        String description = WifiBadgeSignal.description(wifiBars);
        String reading = wifiBars == WifiBadgeSignal.DISCONNECTED ? "みせつぞく"
            : wifiBars == WifiBadgeSignal.UNKNOWN ? "ふめい" : "";
        notchWifi.setText(wifiBadge(wifiBars));
        notchWifi.setContentDescription(description);
        explainLabel(notchWifi, WifiBadgeSignal.label(wifiBars), reading, description);
        wifiRenderedFor = notchWifi;
        displayedWifiBars = wifiBars;
      }
      int actual = cachedBattery;
      boolean capMode = flag(BatteryDisplayScale.PREF, false);
      if (batteryRenderedFor != notchBattery || actual != displayedBattery
          || capMode != displayedBattery80Mode || cachedCharging != displayedCharging) {
        int level = BatteryDisplayScale.displayedPercent(actual, capMode);
        String battery = level == BatteryDisplayScale.UNKNOWN ? "" : level + "%";
        String description = BatteryDisplayScale.description(actual, capMode)
            + (cachedCharging ? " · 充電中 · Charging" : "");
        if (notchBatteryIcon != null) {
          notchBatteryIcon.setBatteryPercent(level);
          notchBatteryIcon.setCharging(cachedCharging);
        }
        notchBattery.setText(battery);
        notchBattery.setContentDescription(description);
        explainLabel(notchBattery, cachedCharging ? "電 · 充電中" : "電池",
            cachedCharging ? "でん · じゅうでんちゅう" : "でんち", description);
        batteryRenderedFor = notchBattery;
        displayedBattery = actual;
        displayedBattery80Mode = capMode;
        displayedCharging = cachedCharging;
      }
    });
  }

  private int readWifiBadge() {
    try {
      ConnectivityManager manager = getSystemService(ConnectivityManager.class);
      Network network = manager == null ? null : manager.getActiveNetwork();
      NetworkCapabilities cap = network == null ? null : manager.getNetworkCapabilities(network);
      boolean wifi = cap != null && cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
      // A VPN can obscure its physical connection. Do not turn that ambiguity into an X.
      boolean known = cap != null && (wifi || !cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN));
      int state = WifiBadgeSignal.activeConnection(manager != null, network != null, known, wifi);
      if (!WifiBadgeSignal.connected(state)) return state;
      int bars = WifiBadgeSignal.bars(cap.getSignalStrength());
      if (bars == WifiBadgeSignal.SIGNAL_UNAVAILABLE
          && cap.getTransportInfo() instanceof android.net.wifi.WifiInfo)
        return WifiBadgeSignal.bars(((android.net.wifi.WifiInfo) cap.getTransportInfo()).getRssi());
      return bars;
    } catch (SecurityException unavailable) {
      return WifiBadgeSignal.UNKNOWN;
    }
  }

  private CharSequence wifiBadge(int bars) {
    HandheldWifiDrawable badge = new HandheldWifiDrawable(bars, uiTypeface);
    badge.setBounds(0, 0, dp(56), dp(15));
    SpannableString text = new SpannableString(WifiBadgeSignal.label(bars));
    text.setSpan(new ImageSpan(badge, DynamicDrawableSpan.ALIGN_CENTER),
        0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    return text;
  }

  private boolean readerFurigana = true;
  private CancellationSignal readerLookup;
  private ReaderPassage examinedPassage;
  private TextView examineStatus;

  private LinearLayout readingPlate() {
    LinearLayout plate = col();
    plate.setBackground(menuSurface(14));
    plate.setPadding(dp(14), dp(14), dp(14), dp(14));
    return plate;
  }

  private void addReaderTextInput() {
    LinearLayout editor = readingPlate();
    editor.addView(glossText("日本語を入力、貼り付け、または他のアプリから共有できます。",
        "にほんごをにゅうりょく、はりつけ、またはほかのアプリからきょうゆうできます。",
        "Type or paste Japanese here, or share text to Hikoboshi from another app.", 15, fg));
    gap(editor, 10);
    RotationEditText draft = styleInput(new RotationEditText(), show("読む文章", "よむぶんしょう"));
    draft.setTag("readerDraftInput");
    draft.setSingleLine(false);
    draft.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
    draft.setImeOptions(draft.getImeOptions() | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        | (shortcutControls != null ? EditorInfo.IME_FLAG_NO_EXTRACT_UI : 0));
    draft.setSaveEnabled(false);
    draft.setGravity(Gravity.TOP | Gravity.START);
    draft.setMinLines(shortcutControls == null ? 4 : 3);
    draft.setMaxLines(8);
    draft.setFilters(new InputFilter[] {new InputFilter.LengthFilter(SharedReaderInput.MAX_CHARS)});
    seedConfigurationEditor(draft);
    editor.addView(draft, lp(-1, -2));
    gap(editor, 6);
    TextView length = text("", 12, muted);
    length.setGravity(Gravity.END);
    Runnable showLength = () -> {
      int used = draft.length(), limit = SharedReaderInput.MAX_CHARS;
      length.setText(String.format(Locale.getDefault(), "%,d / %,d", used, limit));
      length.setContentDescription(used + " of " + limit + " text units used");
      length.setTextColor(used == limit ? accent : muted);
    };
    showLength.run();
    draft.addTextChangedListener(new TextWatcher() {
      @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {
        if (count > 0 && start == 0 && count == text.length()) draft.readerPasteClipped = false;
      }
      @Override public void onTextChanged(CharSequence text, int start, int before, int count) { showLength.run(); }
      @Override public void afterTextChanged(Editable text) {
        if (text.length() == 0) draft.readerPasteClipped = false;
      }
    });
    editor.addView(length, lp(-1, -2));
    gap(editor, 9);
    LinearLayout actions = row();
    actions.addView(button("貼り付け", "はりつけ", "Paste text from your clipboard", () -> {
      SharedReaderInput.Result paste = clipboardReaderText();
      if (paste.text.isEmpty()) {
        toast("貼り付けられる文章がありません。No text to paste.");
        sound("unavailable");
        return;
      }
      draft.setText(paste.text);
      draft.readerPasteClipped = paste.clipped;
      draft.setSelection(draft.length());
      if (paste.clipped)
        toast("文章の先頭部分のみを貼り付けました。 · Only the beginning was pasted.");
      else draft.announceForAccessibility("Text pasted");
    }), new LinearLayout.LayoutParams(0, -2, 1));
    gap(actions, 6);
    actions.addView(button("読み始める", "よみはじめる", "Read the text you entered", () -> {
      String plain = SharedReaderInput.copy(draft.getText());
      if (plain.isEmpty()) {
        toast("読む文章を入力してください。Enter some text to read.");
        sound("unavailable");
        return;
      }
      sharedReaderText = plain;
      sharedReaderClipped = draft.readerPasteClipped;
      InputMethodManager keyboard = getSystemService(InputMethodManager.class);
      if (keyboard != null) keyboard.hideSoftInputFromWindow(draft.getWindowToken(), 0);
      if (scroll != null) scroll.scrollTo(0, 0);
      go("reader", "open");
    }), new LinearLayout.LayoutParams(0, -2, 1));
    editor.addView(actions, lp(-1, -2));
    body.addView(editor, lp(-1, -2));
    gap(body, 10);
    body.addView(glossText("文章は保存されません。", "ぶんしょうはほぞんされません。",
        "Pasted and shared passages aren’t saved.", 13, muted), lp(-1, -2));
  }

  private SharedReaderInput.Result clipboardReaderText() {
    // Invoked only by the Paste button. Never inspect clipboard contents in the background.
    try {
      android.content.ClipboardManager clipboard = getSystemService(android.content.ClipboardManager.class);
      ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
      return clip == null || clip.getItemCount() == 0 ? SharedReaderInput.EMPTY
          : SharedReaderInput.copyWithStatus(clip.getItemAt(0).getText());
    } catch (RuntimeException inaccessible) {
      return SharedReaderInput.EMPTY;
    }
  }

  private static final String YOMU_STORY_TITLE = "どんぐりと山猫";
  private static final String YOMU_STORY_ENGLISH = "The Acorns and the Wildcat";
  private LibraryShelfView libraryShelf;
  private LinearLayout libraryList;
  // Changed on the Activity thread; the serial I/O worker only reads it.
  private volatile long yomuShelfGeneration;
  private TextView addEpubControl;
  private boolean importingEpub;
  private String removingEpubId;
  private String yomuFocusBookId;
  private boolean restoreYomuShelfFocus, restoreYomuAccessibilityFocus;
  private String yomuShelfStatusJa, yomuShelfStatusEn;
  private boolean yomuShelfFull;
  private EpubLibrary.Book yomuBook;
  private boolean bundledYomu, loadingYomu;
  private int yomuChapter, yomuPart;
  // Mutated only by the Activity thread; read by the serial I/O worker.
  private volatile int yomuEpoch;
  private String yomuText, yomuCredits;
  private List<Integer> yomuOffsets = Collections.emptyList();

  private void libraryPage() {
    LinearLayout controls = shortcutControlsOrBody();
    controls.addView(button("ホームに戻る", "ホームにもどる", "Back to Home",
        () -> go("home", "back")), lp(-1, 48));
    gap(controls, shortcutControls == null ? 12 : 8);
    shortcutHeading(controls, "本棚", "ほんだな", "Book library");
    LibraryShelfView shelf = new LibraryShelfView(this, lo, insetRim(),
        readableSecondary(fg, well, bg), accent);
    libraryShelf = shelf;
    shelf.setBackground(menuSurface(12));
    controls.addView(shelf, lp(-1, shortcutControls == null ? 70 : 46));
    gap(controls, 10);
    controls.addView(glossText("端末のEPUBと日本語の童話", "たんまつのいーぱぶとにほんごのどうわ",
        "Read your EPUB files and a Japanese children's story, offline.", 14, muted), lp(-1, -2));
    gap(controls, 10);
    addEpubControl = settingsButton("EPUBを追加", "いーぱぶをついか", "Add a local EPUB", this::pickEpub);
    addEpubControl.setEnabled(!importingEpub && removingEpubId == null);
    controls.addView(addEpubControl, lp(-1, 48));
    LinearLayout local = libraryList = col();
    if (shortcutControls == null) {
      gap(body, 12);
      body.addView(local, lp(-1, -2));
      gap(body, 14);
    }
    settingsLabel("日本語の童話", "にほんごのどうわ", "Japanese children's story");
    gap(body, 5);
    LinearLayout story = col();
    story.setPadding(dp(12), dp(7), dp(12), dp(7));
    story.setMinimumHeight(dp(56));
    story.setBackground(controlSurface(utilityPlate(true)));
    story.addView(label(YOMU_STORY_TITLE, "どんぐりとやまねこ", 17, YOMU_STORY_ENGLISH), lp(-1, -2));
    story.addView(glossText("宮沢賢治", "みやざわけんじ", "Kenji Miyazawa", 13, muted), lp(-1, -2));
    story.setContentDescription(YOMU_STORY_TITLE + " · " + YOMU_STORY_ENGLISH + " · Kenji Miyazawa");
    press(story, this::openYomuStory, "open", YOMU_STORY_TITLE, "どんぐりとやまねこ", YOMU_STORY_ENGLISH);
    body.addView(story, lp(-1, -2));
    if (shortcutControls != null) {
      gap(body, 12);
      body.addView(local, lp(-1, -2));
    }
    refreshYomuShelf(local);
  }

  private boolean ownsYomuShelf(LinearLayout local) {
    return local != null && libraryList == local && page.equals("library")
        && !expanding && !isFinishing() && !isDestroyed();
  }

  private void refreshYomuShelf(LinearLayout local) {
    if (!ownsYomuShelf(local) || io.isShutdown()) return;
    final long generation = ++yomuShelfGeneration;
    local.removeAllViews();
    local.addView(glossText(importingEpub ? "EPUBを読み込み中…" : "本を確認中…", "",
        importingEpub ? "Importing EPUB…" : "Checking your local books…", 14, muted), lp(-1, -2));
    io.execute(() -> {
      if (generation != yomuShelfGeneration) return;
      List<EpubLibrary.Book> loaded = null;
      try { loaded = new EpubLibrary(this).books(); }
      catch (java.io.IOException | RuntimeException ignored) { /* Report without paths or book text. */ }
      if (generation != yomuShelfGeneration) return;
      List<EpubLibrary.Book> books = loaded;
      handler.post(() -> {
        if (generation != yomuShelfGeneration) return;
        if (!ownsYomuShelf(local)) return;
        local.removeAllViews();
        boolean empty = books == null || books.isEmpty();
        String statusJa = yomuShelfStatusJa, statusEn = yomuShelfStatusEn;
        yomuShelfStatusJa = yomuShelfStatusEn = null;
        if (yomuShelfFull) {
          yomuShelfFull = false;
          statusJa = empty ? "本棚の空き容量が足りません。"
              : "本棚がいっぱいです。本の横の「外す」で空きを作れます。";
          statusEn = empty ? "There is not enough room in the local library for this EPUB."
              : "Your library is full. Use Remove beside an imported book to make room.";
        }
        if (statusJa != null) {
          String announcement = englishGuides() ? statusEn : statusJa;
          View message = glossText(statusJa, "", statusEn, 14, muted);
          local.addView(message, lp(-1, -2));
          gap(local, 5);
          message.post(() -> {
            if (ownsYomuShelf(local) && message.isAttachedToWindow())
              message.announceForAccessibility(announcement);
          });
        }
        if (books == null || books.isEmpty()) {
          local.addView(glossText(books == null ? "本棚を開けませんでした" : "追加した本はありません", "",
              books == null ? "Could not load the local shelf." : "No imported books yet.", 14, muted), lp(-1, -2));
          finishYomuShelfFocus(local, null);
          return;
        }
        settingsLabelIn(local, "追加した本", "ついかしたほん", "Imported books");
        gap(local, 5);
        TextView focus = null;
        for (int i = 0; i < books.size(); i++) {
          EpubLibrary.Book book = books.get(i);
          String neighbor = i + 1 < books.size() ? books.get(i + 1).id : i > 0 ? books.get(i - 1).id : null;
          LinearLayout entry = row();
          entry.setGravity(Gravity.CENTER_VERTICAL);
          TextView title = button(book.title, "", "Open this local EPUB", () -> {
            if (removingEpubId == null) openEpubBook(book);
          });
          title.setSingleLine(false);
          title.setMinHeight(dp(48));
          title.setContentDescription(book.title + " · Local EPUB");
          entry.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
          gap(entry, 6);
          TextView remove = settingsButton("外す", "はずす", "Remove this imported copy", null);
          remove.setMinWidth(dp(52));
          remove.setMinHeight(dp(48));
          remove.setEnabled(removingEpubId == null && !importingEpub);
          remove.setContentDescription(book.title + " · 本棚から外す · Remove from library");
          remove.setOnClickListener(v -> confirmEpubRemoval(local, remove, book, neighbor));
          entry.addView(remove, lp(-2, -2));
          local.addView(entry, lp(-1, -2));
          if (book.id.equals(yomuFocusBookId)) focus = title;
          gap(local, 5);
        }
        finishYomuShelfFocus(local, focus);
      });
    });
  }

  private void confirmEpubRemoval(LinearLayout local, View opener, EpubLibrary.Book book, String neighbor) {
    if (!ownsYomuShelf(local) || importingEpub || removingEpubId != null || io.isShutdown()) return;
    boolean keyboardFocus = opener.hasFocus(), accessibilityFocus = opener.isAccessibilityFocused();
    showConsole(dialogBuilder().returnFocusTo(opener).pinActions()
        .setMessage("「" + book.title + "」を本棚から外しますか？\n\n"
            + "Hikoboshiに取り込んだコピーだけを削除します。元のEPUBファイルは削除されません。\n\n"
            + "Remove “" + book.title + "” from your bookshelf?\n"
            + "Only this imported copy is removed. Your original EPUB stays where it is.")
        .setNegativeButton("戻る", null)
        .setPositiveButton("外す", (dialog, which) -> removeYomuCopy(local, opener, book, neighbor, keyboardFocus, accessibilityFocus)),
        "本棚から外す");
  }

  private void removeYomuCopy(LinearLayout local, View opener, EpubLibrary.Book book, String neighbor,
      boolean keyboardFocus, boolean accessibilityFocus) {
    if (!ownsYomuShelf(local) || importingEpub || removingEpubId != null || io.isShutdown()) return;
    removingEpubId = book.id;
    opener.setEnabled(false);
    if (addEpubControl != null) addEpubControl.setEnabled(false);
    Context application = getApplicationContext();
    io.execute(() -> {
      boolean ok = false;
      try {
        new EpubLibrary(application).removeBook(book);
        ok = true; // Already absent is also safe and the shelf needs a refresh.
      } catch (java.io.IOException | RuntimeException ignored) { }
      boolean removed = ok;
      handler.post(() -> {
        if (!book.id.equals(removingEpubId)) return;
        removingEpubId = null;
        if (!ownsYomuShelf(libraryList)) return;
        if (addEpubControl != null) addEpubControl.setEnabled(!importingEpub);
        yomuShelfStatusJa = removed ? "本棚から外しました。" : "本棚から外せませんでした。";
        yomuShelfStatusEn = removed ? "Removed from your bookshelf." : "Could not remove this copy.";
        yomuFocusBookId = removed ? neighbor : book.id;
        restoreYomuShelfFocus = keyboardFocus && local == libraryList;
        restoreYomuAccessibilityFocus = accessibilityFocus && local == libraryList;
        refreshYomuShelf(libraryList);
      });
    });
  }

  private void finishYomuShelfFocus(LinearLayout owner, View preferred) {
    boolean restore = restoreYomuShelfFocus, accessibility = restoreYomuAccessibilityFocus;
    restoreYomuShelfFocus = restoreYomuAccessibilityFocus = false;
    yomuFocusBookId = null;
    View target = preferred != null ? preferred : addEpubControl;
    if ((restore || accessibility) && target != null) target.post(() -> {
      if (!ownsYomuShelf(owner) || !target.isAttachedToWindow()) return;
      if (restore) target.requestFocus();
      if (accessibility) target.performAccessibilityAction(
          android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
    });
  }

  private void settingsLabelIn(LinearLayout parent, String title, String reading, String meaning) {
    LinearLayout label = inspectSetting(label(title, reading, 16, meaning), title, reading, meaning);
    label.setAccessibilityHeading(true);
    parent.addView(label, lp(-1, -2));
  }

  private void pickEpub() {
    if (importingEpub || removingEpubId != null) return;
    try {
      Intent select = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
          .setType("*/*")
          .putExtra(Intent.EXTRA_MIME_TYPES,
              new String[] {"application/epub+zip", "application/octet-stream", "application/zip"});
      startActivityForResult(select, REQUEST_EPUB);
    } catch (ActivityNotFoundException | SecurityException unavailable) {
      toast("ファイルを選べませんでした · Could not open the file picker.");
    }
  }

  private void importEpub(Uri item) {
    if (importingEpub || removingEpubId != null || io.isShutdown() || !"content".equals(item.getScheme())) return;
    importingEpub = true;
    yomuShelfStatusJa = yomuShelfStatusEn = null;
    yomuShelfFull = false;
    if (addEpubControl != null) addEpubControl.setEnabled(false);
    if (ownsYomuShelf(libraryList)) {
      libraryList.removeAllViews();
      libraryList.addView(glossText("EPUBを読み込み中…", "", "Importing EPUB…", 14, muted));
    }
    io.execute(() -> {
      boolean imported = false, full = false;
      try (java.io.InputStream input = getContentResolver().openInputStream(item)) {
        if (input != null) imported = new EpubLibrary(this).importBook(input, epubDisplayName(item)) != null;
      } catch (EpubLibrary.LibraryFull limit) {
        full = true;
      } catch (java.io.IOException | RuntimeException rejected) {
        // Invalid input or a lost read grant must never leave a partial shelf entry.
      }
      boolean success = imported, shelfFull = full;
      handler.post(() -> {
        importingEpub = false;
        if (!ownsYomuShelf(libraryList)) return;
        if (addEpubControl != null) addEpubControl.setEnabled(removingEpubId == null);
        yomuShelfFull = shelfFull;
        if (!shelfFull) toast(success ? "本棚に追加しました · Book added to your local shelf."
            : "EPUBを追加できませんでした · Could not add this EPUB.");
        refreshYomuShelf(libraryList);
      });
    });
  }

  private String epubDisplayName(Uri item) {
    try (android.database.Cursor row = getContentResolver().query(item,
        new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
      if (row != null && row.moveToFirst()) {
        String name = row.getString(0);
        if (name != null) {
          name = name.replaceFirst("(?i)\\.epub$", "").trim();
          int end = name.offsetByCodePoints(0, Math.min(100, name.codePointCount(0, name.length())));
          if (end > 0) return name.substring(0, end);
        }
      }
    } catch (RuntimeException unavailable) { /* A provider need not expose metadata. */ }
    return "Imported EPUB";
  }

  private void openYomuStory() {
    closeYomuVolume();
    bundledYomu = loadingYomu = true;
    go("story", "");
    loadYomuChapter(0, false);
  }

  private void openEpubBook(EpubLibrary.Book book) {
    closeYomuVolume();
    yomuBook = book;
    loadingYomu = true;
    go("book", "");
    loadYomuChapter(0, false);
  }

  private void closeYomuVolume() {
    yomuEpoch++;
    yomuBook = null;
    bundledYomu = loadingYomu = false;
    yomuText = yomuCredits = null;
    yomuOffsets = Collections.emptyList();
    yomuChapter = yomuPart = 0;
  }

  private int yomuChapterCount() {
    return bundledYomu ? 1 : yomuBook == null ? 0 : yomuBook.chapterTitles.size();
  }

  private void loadYomuChapter(int chapter, boolean atEnd) {
    if (chapter < 0 || chapter >= yomuChapterCount() || io.isShutdown()) return;
    int request = ++yomuEpoch;
    boolean story = bundledYomu;
    EpubLibrary.Book book = yomuBook;
    boolean alreadyLoading = loadingYomu && yomuChapter == chapter;
    yomuChapter = chapter;
    yomuPart = 0;
    yomuText = null;
    yomuOffsets = Collections.emptyList();
    loadingYomu = true;
    resetYomuViewport();
    if (!alreadyLoading) render();
    io.execute(() -> {
      if (request != yomuEpoch) return;
      String text = null, credits = null;
      try {
        if (story) {
          text = yomuAsset("yomu-acorns-and-wildcat.txt");
          try { credits = yomuAsset("yomu-acorns-and-wildcat-source.txt"); }
          catch (java.io.IOException unavailable) { /* Keep the story readable. */ }
        } else text = new EpubLibrary(this).readChapter(book, chapter);
      } catch (java.io.IOException | RuntimeException unavailable) { /* Use the inline retry. */ }
      if (request != yomuEpoch) return;
      String passage = text, source = credits;
      List<Integer> offsets = passage == null ? Collections.emptyList() : LibraryTextPages.offsets(passage);
      if (request != yomuEpoch) return;
      handler.post(() -> {
        if (request != yomuEpoch || isDestroyed() || isFinishing()
            || !page.equals(story ? "story" : "book")) return;
        loadingYomu = false;
        yomuText = passage;
        if (source != null) yomuCredits = source;
        yomuOffsets = offsets;
        yomuPart = atEnd ? Math.max(0, yomuOffsets.size() - 2) : 0;
        render();
      });
    });
  }

  private String yomuAsset(String file) throws java.io.IOException {
    try (java.io.Reader reader = new java.io.InputStreamReader(getAssets().open(file),
        java.nio.charset.StandardCharsets.UTF_8)) {
      StringBuilder text = new StringBuilder();
      char[] buffer = new char[4096];
      int read;
      while ((read = reader.read(buffer)) != -1) {
        if (text.length() + read > 250_000) throw new java.io.IOException("Reading asset too large");
        text.append(buffer, 0, read);
      }
      return text.toString();
    }
  }

  private void libraryReaderPage() {
    if (!bundledYomu && yomuBook == null) {
      libraryPage(); // Old saved story route from before the library.
      return;
    }
    LinearLayout controls = shortcutControlsOrBody();
    controls.addView(button("本棚に戻る", "ほんだなにもどる", "Back to the library",
        () -> go("library", "back")), lp(-1, 48));
    gap(controls, 12);
    if (bundledYomu) {
      shortcutHeading(controls, YOMU_STORY_TITLE, "どんぐりとやまねこ", YOMU_STORY_ENGLISH);
      controls.addView(glossText("宮沢賢治", "みやざわけんじ", "Kenji Miyazawa", 14, muted), lp(-1, -2));
      if (yomuCredits != null) {
        gap(controls, 6);
        controls.addView(settingsButton("出典", "しゅってん", "Read the story's source and credits",
            () -> showConsole(dialogBuilder().setMessage(yomuCredits).setNegativeButton("閉じる", null),
                "出典 · Source and credits")), lp(-1, 48));
      }
    } else {
      shortcutHeading(controls, yomuBook.title, "", "Local EPUB");
      controls.addView(text(yomuBook.chapterTitles.get(yomuChapter), 16, muted), lp(-1, -2));
      if (yomuChapterCount() > 1) {
        gap(controls, 6);
        controls.addView(settingsButton("目次", "もくじ", "Choose a chapter", this::chooseYomuChapter), lp(-1, 48));
      }
    }
    gap(controls, 12);
    if (loadingYomu) {
      body.addView(glossText("読み込み中…", "", "Loading reading text…", 14, muted));
      return;
    }
    if (yomuOffsets.size() < 2 || yomuText == null) {
      body.addView(glossText("文章を開けませんでした", "", "Could not open the reading text.", 14, muted));
      body.addView(settingsButton("再試行", "さいしこう", "Retry opening the text",
          () -> loadYomuChapter(yomuChapter, false)), lp(-1, 48));
      return;
    }
    if (yomuOffsets.size() > 2) {
      controls.addView(text((yomuPart + 1) + " / " + (yomuOffsets.size() - 1), 13, muted));
      gap(controls, 5);
    }
    addLookupPassage(yomuText.substring(yomuOffsets.get(yomuPart), yomuOffsets.get(yomuPart + 1)), false, false);
    gap(controls, 10);
    LinearLayout pages = row();
    TextView previous = settingsButton("前へ", "まえへ", "Read the previous page or chapter",
        () -> turnYomuPage(-1));
    TextView next = settingsButton("次へ", "つぎへ", "Read the next page or chapter",
        () -> turnYomuPage(1));
    previous.setEnabled(yomuPart > 0 || yomuChapter > 0);
    next.setEnabled(yomuPart + 2 < yomuOffsets.size() || yomuChapter + 1 < yomuChapterCount());
    pages.addView(previous, new LinearLayout.LayoutParams(0, dp(48), 1));
    gap(pages, 6);
    pages.addView(next, new LinearLayout.LayoutParams(0, dp(48), 1));
    controls.addView(pages, lp(-1, -2));
  }

  private void chooseYomuChapter() {
    EpubLibrary.Book book = yomuBook;
    if (book == null) return;
    CharSequence[] titles = book.chapterTitles.toArray(new CharSequence[0]);
    showConsole(dialogBuilder().setItems(titles, (dialog, which) -> {
      if (book == yomuBook && which != yomuChapter) loadYomuChapter(which, false);
    }).recycleChoiceRows().setNegativeButton("閉じる", null), "目次 · Chapters");
  }

  private void turnYomuPage(int direction) {
    int next = yomuPart + direction;
    if (next >= 0 && next + 1 < yomuOffsets.size()) {
      yomuPart = next;
      resetYomuViewport();
      render();
    } else loadYomuChapter(yomuChapter + direction, direction < 0);
  }

  private void resetYomuViewport() {
    clearReaderExamine();
    if (scroll != null) scroll.scrollTo(0, 0);
  }

  private boolean readerFromHome;

  private void backFromReader() {
    if (readerFromHome) go("home", "back");
    else returnToWordsFromTool();
  }

  private void readerPage() {
    LinearLayout controls = shortcutControlsOrBody();
    controls.addView(readerFromHome
        ? button("ホームに戻る", "ホームにもどる", "Back to Home", this::backFromReader)
        : button("言葉に戻る", "ことばにもどる", "Back to Words", this::backFromReader), lp(-1, -2));
    gap(controls, 12);
    shortcutHeading(controls, "文章を読む", "ぶんしょうをよむ", "Read pasted or shared text");
    if (sharedReaderText.isEmpty()) addReaderTextInput();
    else addLookupPassage(sharedReaderText, true, sharedReaderClipped);
  }

  private void addLookupPassage(String source, boolean showEnd, boolean clipped) {
    if (clipped) {
      shortcutControlsOrBody().addView(glossText("文章の先頭部分のみを表示しています。",
          "ぶんしょうのせんとうぶぶんのみをひょうじしています。",
          "This passage is too long to show in full. Only the beginning is shown.", 13, muted));
    }
    LinearLayout controls = shortcutControlsOrBody();
    controls.addView(glossText("単語をタップ。範囲を選んで辞書でも調べられます。",
        "たんごをタップ。はんいをえらんでじしょでもしらべられます。",
        "Tap a word to look it up, or select text and choose Dictionary.", 14, muted));
    gap(controls, 8);
    LinearLayout plate = readingPlate();
    ReaderPassage passage = new ReaderPassage();
    ArrayList<int[]> spans = new ArrayList<>();
    SpannableString[] annotated = {null};
    Runnable showPassage = () -> {
      if (readerFurigana && annotated[0] == null) annotated[0] = readerRuby(source, spans);
      passage.setText(readerFurigana ? annotated[0] : source, TextView.BufferType.SPANNABLE);
    };
    settingsSwitch(controls, "振り仮名を表示", "ふりがなをひょうじ",
        "Show available readings above known words without changing the original text.",
        readerFurigana, checked -> {
          readerFurigana = checked;
          showPassage.run();
        });
    showPassage.run();
    TextView status = text("", 14, muted);
    status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    status.setVisibility(View.GONE);
    bindPassageExamine(passage, status, source, spans);
    gap(body, 8);
    plate.addView(passage, lp(-1, -2));
    plate.addView(status, lp(-1, -2));
    body.addView(plate, lp(-1, -2));
    if (showEnd && !clipped) {
      gap(body, 10);
      body.addView(glossText("文章の終わり", "ぶんしょうのおわり", "End of passage.", 13, muted));
    }
  }

  private void bindPassageExamine(ReaderPassage passage, TextView status, String source,
      List<int[]> spans) {
    passage.setTextIsSelectable(true);
    android.view.GestureDetector detector = new android.view.GestureDetector(this,
        new android.view.GestureDetector.SimpleOnGestureListener() {
          @Override public boolean onDown(MotionEvent event) { return true; }
          @Override public boolean onSingleTapUp(MotionEvent event) {
            if (passage.hasSelection()) return false;
            // The annotated passage is cached, but hidden ruby must not affect a
            // plain tap's candidate ranking after the user turns it off.
            List<int[]> shownHints = ReaderContext.visibleRubyHints(readerFurigana, spans);
            int at = readerTappedOffset(passage, shownHints, event.getX(), event.getY());
            readerTap(passage, status, source, shownHints, at);
            return false;
          }
        });
    passage.setOnTouchListener((v, event) -> { detector.onTouchEvent(event); return false; });
    passage.setCustomSelectionActionModeCallback(new android.view.ActionMode.Callback() {
      private static final int LOOK_UP = 3772;
      @Override public boolean onCreateActionMode(android.view.ActionMode mode, android.view.Menu menu) {
        menu.add(0, LOOK_UP, 0, "辞書 · Dictionary")
            .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM);
        return true;
      }
      @Override public boolean onPrepareActionMode(android.view.ActionMode mode, android.view.Menu menu) {
        return false;
      }
      @Override public boolean onActionItemClicked(android.view.ActionMode mode, android.view.MenuItem item) {
        if (item.getItemId() != LOOK_UP) return false;
        int start = passage.getSelectionStart(), end = passage.getSelectionEnd();
        mode.finish();
        lookupReader(passage, status, source, Math.min(start, end), Math.max(start, end));
        return true;
      }
      @Override public void onDestroyActionMode(android.view.ActionMode mode) {}
    });
    passage.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
      @Override public void onViewAttachedToWindow(View view) {}
      @Override public void onViewDetachedFromWindow(View view) {
        if (examinedPassage == passage) clearReaderExamine();
      }
    });
  }

  private void clearReaderExamine() {
    if (readerLookup != null) readerLookup.cancel();
    readerLookup = null;
    if (examinedPassage != null) examinedPassage.showMatch(null);
    if (examineStatus != null) readerStatus(examineStatus, "", "", "");
    examinedPassage = null;
    examineStatus = null;
  }

  private final class ReaderPassage extends TextView {
    private final android.graphics.Path matchPath = new android.graphics.Path();
    private final android.graphics.Paint matchPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private ReaderContext.Range match;
    private android.icu.text.BreakIterator wordBoundaries;

    ReaderPassage() {
      super(MainActivity.this);
      setTextSize(20);
      setTextColor(fg);
      setTextLocale(Locale.JAPANESE);
      setGravity(Gravity.TOP | Gravity.START);
      setIncludeFontPadding(true);
      setLineSpacing(dp(6), 1.06f);
      applyUiTypeface(this);
      matchPaint.setColor((accent & 0x00ffffff) | 0x50000000);
    }

    android.icu.text.BreakIterator wordBoundaries(String source) {
      // A bound passage keeps its original text when display aids are toggled.
      // Build ICU's segmentation state only after the first lookup, on the UI thread.
      if (wordBoundaries == null) {
        wordBoundaries = android.icu.text.BreakIterator.getWordInstance(Locale.JAPANESE);
        wordBoundaries.setText(source);
      }
      return wordBoundaries;
    }

    void showMatch(ReaderContext.Range range) {
      match = range;
      invalidate();
    }

    @Override protected void onDraw(android.graphics.Canvas canvas) {
      android.text.Layout layout = getLayout();
      if (layout != null && match != null && match.end <= length()) {
        int save = canvas.save();
        canvas.translate(getTotalPaddingLeft(), getTotalPaddingTop());
        matchPath.rewind();
        layout.getSelectionPath(match.start, match.end, matchPath);
        canvas.drawPath(matchPath, matchPaint);
        canvas.restoreToCount(save);
      }
      super.onDraw(canvas);
    }
  }

  private int readerTappedOffset(ReaderPassage passage, List<int[]> spans, float touchX, float touchY) {
    android.text.Layout layout = passage.getLayout();
    if (layout == null || passage.length() == 0) return -1;
    float x = touchX - passage.getTotalPaddingLeft() + passage.getScrollX();
    float y = touchY - passage.getTotalPaddingTop() + passage.getScrollY();
    if (y < 0 || y >= layout.getHeight()) return -1;
    int line = layout.getLineForVertical((int) y);
    if (x < layout.getLineLeft(line) || x >= layout.getLineRight(line)) return -1;
    int start = layout.getLineStart(line), end = layout.getLineVisibleEnd(line);
    if (start >= end) return -1;
    int offset = layout.getOffsetForHorizontal(line, x);
    for (int i = ReaderContext.firstEndingAtOrAfter(spans, offset); i < spans.size(); i++) {
      int[] span = spans.get(i);
      if (span[0] > offset) break;
      if (span[0] < start || span[1] > end) continue;
      CharSequence text = passage.getText();
      if (!(text instanceof Spanned)) continue;
      if (((Spanned) text).getSpans(span[0], span[1], RubySpan.class).length == 0) continue;
      float left = layout.getPrimaryHorizontal(span[0]), right = layout.getPrimaryHorizontal(span[1]);
      if (x < left || x >= right) continue;
      // ReplacementSpan has one cursor interval; apportion it across the drawn base characters.
      String spelling = text.subSequence(span[0], span[1]).toString();
      int cps = spelling.codePointCount(0, spelling.length());
      int hit = Math.min(cps - 1, (int) ((x - left) * cps / (right - left)));
      return span[0] + spelling.offsetByCodePoints(0, hit);
    }
    if (offset > start && (offset >= end || (!layout.isRtlCharAt(offset)
        && x < layout.getPrimaryHorizontal(offset)))) offset--;
    CharSequence source = passage.getText();
    if (offset > start && Character.isLowSurrogate(source.charAt(offset))) offset--;
    return offset >= start && offset < end ? offset : -1;
  }

  private SpannableString readerRuby(String source, List<int[]> spans) {
    SpannableString annotated = new SpannableString(source);
    for (int i = 0; i < source.length(); ) {
      ReadingText.Part part = ReadingText.match(source, i);
      if (part != null) {
        int end = i + part.writing.length();
        // Do not paint a partial reading over the inside of an unknown kanji compound.
        if (!(i > 0 && hanAt(source.codePointBefore(i)) && hanAt(source.codePointAt(i)))
            && !(end < source.length() && hanAt(source.codePointBefore(end))
                && hanAt(source.codePointAt(end)))) {
          spans.add(new int[] {i, end});
          if (!part.writing.equals(part.reading))
            annotated.setSpan(new RubySpan(part.reading, muted), i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
          i = end;
          continue;
        }
      }
      i += Character.charCount(source.codePointAt(i));
    }
    return annotated;
  }

  private static boolean hanAt(int cp) {
    return Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN;
  }

  private void readerTap(ReaderPassage passage, TextView status, String source, List<int[]> spans, int at) {
    if (at < 0 || at >= source.length()) return;
    android.icu.text.BreakIterator words = passage.wordBoundaries(source);
    int end = words.following(at);
    if (end == android.icu.text.BreakIterator.DONE) return;
    int[] around = new int[7];
    int first = 3, last = 3;
    around[3] = end;
    while (first > 0) {
      int boundary = words.previous();
      if (boundary == android.icu.text.BreakIterator.DONE) break;
      around[--first] = boundary;
    }
    words.following(at);
    while (last + 1 < around.length) {
      int boundary = words.next();
      if (boundary == android.icu.text.BreakIterator.DONE) break;
      around[++last] = boundary;
    }
    List<ReaderContext.Range> ranges = ReaderContext.tapRanges(
        source, at, Arrays.copyOfRange(around, first, last + 1), spans);
    if (!ranges.isEmpty()) lookupReader(passage, status, source, ranges, true);
  }

  private void readerStatus(TextView view, String japanese, String reading, String english) {
    view.setText(japanese);
    view.setVisibility(japanese.isEmpty() ? View.GONE : View.VISIBLE);
    if (!japanese.isEmpty()) explainLabel(view, japanese, reading, english);
  }

  private void readerFailure(ReaderPassage passage, TextView status,
      String japanese, String reading, String english) {
    // The persistent status sits below the passage. A word in a long passage can be
    // many screens away from it; announce via the existing short toast only in that case.
    ScrollView viewport = scroll;
    boolean offscreen = false;
    if (viewport != null && passage.isAttachedToWindow()) {
      int[] position = new int[2];
      viewport.getLocationOnScreen(position);
      int top = position[1] + viewport.getPaddingTop();
      int bottom = position[1] + viewport.getHeight() - viewport.getPaddingBottom();
      passage.getLocationOnScreen(position);
      offscreen = ReaderContext.failureNeedsToast(position[1] + passage.getHeight(),
          top, bottom, dp(40));
    }
    status.setAccessibilityLiveRegion(offscreen
        ? View.ACCESSIBILITY_LIVE_REGION_NONE : View.ACCESSIBILITY_LIVE_REGION_POLITE);
    readerStatus(status, japanese, reading, english);
    if (offscreen) toast(japanese + "\n" + english);
  }

  private void lookupReader(ReaderPassage passage, TextView status, String source, int from, int to) {
    if (from < 0 || to <= from || to > source.length() || to - from > ReaderContext.MAX_LOOKUP_CHARS
        || !ReaderContext.hasJapanese(source.substring(from, to))) {
      clearReaderExamine();
      examinedPassage = passage;
      examineStatus = status;
      readerFailure(passage, status, "日本語の単語を選んでください。", "にほんごのたんごをえらんでください。",
          "Select a short Japanese word to look it up.");
      return;
    }
    lookupReader(passage, status, source, Collections.singletonList(new ReaderContext.Range(from, to)), false);
  }

  private void lookupReader(ReaderPassage passage, TextView status, String source,
      List<ReaderContext.Range> ranges, boolean fromTap) {
    clearReaderExamine();
    if (io.isShutdown()) return;
    String origin = page;
    examinedPassage = passage;
    examineStatus = status;
    status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    readerStatus(status, "辞書を検索中…", "じしょをけんさくちゅう", "Searching the offline dictionary…");
    CancellationSignal signal = new CancellationSignal();
    readerLookup = signal;
    dictionaryWarm = true;
    keepDictionaryWarmFor(active ? 30_000L : 5_000L);
    io.execute(() -> {
      List<Lexicon.Word> matches = Collections.emptyList();
      ReaderContext.Range winner = null;
      boolean failed = false;
      try {
        // Retain a query budget for fallback verb keys, separate from the capped range list.
        int remainingVerbLookups = 12;
        for (ReaderContext.Range range : ranges) {
          signal.throwIfCanceled();
          String surface = source.substring(range.start, range.end).trim();
          List<Lexicon.Word> exact = dictionary.readerExact(surface, signal);
          matches = fromTap ? ReaderContext.credibleExact(surface, range, exact) : exact;
          if (matches.isEmpty()) {
            Lexicon.Word curated = Lexicon.get(surface);
            if (curated != null) matches = Collections.singletonList(curated);
          }
          if (matches.isEmpty() && remainingVerbLookups > 0) {
            List<Lexicon.Word> verbs = new ArrayList<>();
            for (String candidate : ReaderContext.verbCandidates(surface)) {
              if (remainingVerbLookups == 0) break;
              remainingVerbLookups--;
              for (Lexicon.Word hit : dictionary.readerExact(candidate, signal))
                if (ReaderContext.attestedVerb(candidate, hit)) verbs.add(hit);
            }
            matches = verbs;
          }
          if (!matches.isEmpty()) { winner = range; break; }
        }
      } catch (OperationCanceledException cancelled) {
        return;
      } catch (java.io.IOException | RuntimeException unavailable) {
        matches = Collections.emptyList();
        failed = true;
      }
      if (signal.isCanceled()) return;
      if (failed) for (ReaderContext.Range range : ranges) {
        Lexicon.Word curated = Lexicon.get(source.substring(range.start, range.end).trim());
        if (curated != null) { winner = range; matches = Collections.singletonList(curated); break; }
      }
      List<Lexicon.Word> choices = SavedWordIndex.uniqueWords(matches);
      boolean unavailable = failed;
      ReaderContext.Range selected = winner;
      handler.post(() -> {
        if (signal.isCanceled() || readerLookup != signal || isDestroyed() || !active
            || !page.equals(origin) || !passage.isAttachedToWindow()
            || (origin.equals("reader") && sharedReaderText != source)) return;
        readerLookup = null;
        readerStatus(status, "", "", "");
        if (choices.isEmpty()) {
          if (unavailable) readerFailure(passage, status, "オフライン辞書を開けませんでした。",
              "オフラインじしょをひらけませんでした。", "The offline dictionary could not be opened.");
          else readerFailure(passage, status, "一致する語がありません。選ぶ範囲を変えてください。",
                  "いっちするごがありません。えらぶはんいをかえてください。",
                  "No exact match. Adjust the selected text and try again.");
        } else {
          passage.showMatch(selected);
          String sentence = ReaderContext.sentence(source, selected.start, selected.end);
          if (choices.size() == 1) {
            definition(passage, ReaderContext.withSentence(choices.get(0), sentence));
            return;
          }
          String lookupSurface = source.substring(selected.start, selected.end).trim();
          int count = Math.min(6, choices.size());
          String[] names = new String[count];
          for (int i = 0; i < count; i++) {
            Lexicon.Word word = choices.get(i);
            names[i] = word.kanji + (word.kana.equals(word.kanji) ? "" : " · " + word.kana);
          }
          showConsole(dialogBuilder().inspectActions(null).inspectHeading(null)
              .setItems(names, (d, index) -> {
                if (index >= 0 && index < count)
                  definition(passage, ReaderContext.withSentence(choices.get(index), sentence));
              }).setNegativeButton("閉じる", null), lookupSurface);
        }
      });
    });
  }

  private CharSequence annotate(String input) {
    String mode = get("language", "ruby");
    if (mode.equals("kanji")) return input;
    SpannableStringBuilder out = new SpannableStringBuilder();
    for (int i = 0; i < input.length(); ) {
      ReadingText.Part part = ReadingText.match(input, i);
      if (part != null) {
        int start = out.length();
        if (mode.equals("kana")) out.append(part.reading);
        else {
          out.append(part.writing);
          if (!known(part.writing + "|" + part.reading))
            out.setSpan(
                new RubySpan(part.reading, muted),
                start,
                out.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        i += part.writing.length();
      } else {
        int end = i + Character.charCount(input.codePointAt(i));
        out.append(input, i, end);
        i = end;
      }
    }
    return out;
  }

  private final class RubySpan extends ReplacementSpan {
    final String reading;
    final int color;
    final boolean useUiTypeface;

    RubySpan(String r, int c) {
      this(r, c, false);
    }

    RubySpan(String r, int c, boolean useUiTypeface) {
      reading = r;
      color = c;
      this.useUiTypeface = useUiTypeface;
    }

    @Override
    public int getSize(
        android.graphics.Paint p,
        CharSequence t,
        int start,
        int end,
        android.graphics.Paint.FontMetricsInt fm) {
      float old = p.getTextSize(), a = p.measureText(t, start, end);
      Typeface face = p.getTypeface();
      if (!useUiTypeface && uiTypeface != null && uiTypeface.equals(face)) p.setTypeface(Typeface.DEFAULT);
      p.setTextSize(old * (useUiTypeface ? .55f : .45f));
      float b = p.measureText(reading);
      p.setTypeface(face);
      p.setTextSize(old);
      if (fm != null) {
        android.graphics.Paint.FontMetricsInt normal = p.getFontMetricsInt();
        fm.ascent = normal.ascent - (int) (old * .55f);
        fm.top = fm.ascent;
        fm.descent = normal.descent;
        fm.bottom = normal.bottom;
      }
      return (int) Math.ceil(Math.max(a, b));
    }

    @Override
    public void draw(
        android.graphics.Canvas c,
        CharSequence t,
        int start,
        int end,
        float x,
        int top,
        int y,
        int bottom,
        android.graphics.Paint p) {
      float sz = p.getTextSize();
      int old = p.getColor();
      float width = getSize(p, t, start, end, null);
      c.drawText(t, start, end, x + (width - p.measureText(t, start, end)) / 2, y, p);
      Typeface face = p.getTypeface();
      if (!useUiTypeface && uiTypeface != null && uiTypeface.equals(face)) p.setTypeface(Typeface.DEFAULT);
      p.setTextSize(sz * (useUiTypeface ? .55f : .45f));
      p.setColor(color);
      c.drawText(reading, x + (width - p.measureText(reading)) / 2, y - sz * .9f, p);
      p.setTypeface(face);
      p.setTextSize(sz);
      p.setColor(old);
    }
  }

  private View iconKey(String glyph, int color, int size) {
    if (glyph.equals("本") || glyph.equals("学") || glyph.equals("字")) {
      View v = new GlyphKey(glyph, color);
      v.setContentDescription(glyph);
      v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      return v;
    }
    TextView v = text(glyph, size, color);
    v.setGravity(Gravity.CENTER);
    return v;
  }

  private final class GlyphKey extends View {
    final String glyph;
    final android.graphics.Paint paint =
        new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

    GlyphKey(String g, int c) {
      super(MainActivity.this);
      glyph = g;
      paint.setColor(c);
      paint.setStyle(android.graphics.Paint.Style.STROKE);
      paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
      paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
      paint.setStrokeWidth(3.8f);
    }

    void line(android.graphics.Canvas c, float... a) {
      android.graphics.Path p = new android.graphics.Path();
      p.moveTo(a[0], a[1]);
      for (int i = 2; i < a.length; i += 2) p.lineTo(a[i], a[i + 1]);
      c.drawPath(p, paint);
    }

    @Override
    protected void onDraw(android.graphics.Canvas c) {
      super.onDraw(c);
      c.save();
      c.translate(getWidth() / 2f, getHeight() / 2f);
      float scale = Math.min(getWidth(), getHeight()) / 64f;
      c.scale(scale, scale);
      if (glyph.equals("本")) {
        line(c, -18, -10, 18, -10);
        line(c, 0, -21, 0, 22);
        line(c, -1, -9, -8, 3, -20, 15);
        line(c, 1, -9, 8, 3, 20, 15);
        line(c, -9, 10, 9, 10);
      } else {
        if (glyph.equals("学")) {
          line(c, -13, -23, -9, -17);
          line(c, -2, -23, 1, -17);
          line(c, 13, -23, 8, -16);
          line(c, -18, -6, -18, -12, 18, -12, 18, -6);
        } else {
          line(c, 0, -23, 1, -16);
          line(c, -19, -6, -19, -13, 19, -13, 19, -6);
        }
        line(c, -11, -3, 11, -3, 0, 5, 0, 19, -3, 22, -7, 20);
        line(c, -19, 8, 19, 8);
      }
      c.restore();
    }
  }

  private View tile(String glyph, String title, String r, int color, Runnable action) {
    LinearLayout c = col();
    c.setGravity(Gravity.CENTER_HORIZONTAL);
    View key = iconKey(glyph, blend(color, fg, .25f), 30);
    key.setBackground(utilityPlate(true));
    key.setElevation(dp(2));
    c.addView(key, lp(49, 49));
    gap(c, 7);
    if (!r.isEmpty()) {
      TextView small = readingGuide(r, 9, muted);
      small.setGravity(Gravity.CENTER);
      small.setVisibility(ruby() ? View.VISIBLE : View.GONE);
      c.addView(small, lp(-1, -2));
    } else gap(c, 3);
    TextView label = text(show(title, r), 12, fg);
    label.setMaxLines(2);
    label.setEllipsize(TextUtils.TruncateAt.END);
    label.setGravity(Gravity.CENTER);
    c.addView(label, lp(-1, -2));
    c.setMinimumHeight(dp(92));
    press(c, action, "select", title, r, title);
    return c;
  }

  private void addGrid(LinearLayout parent, List<View> views, int cols) {
    for (int i = 0; i < views.size(); i += cols) {
      LinearLayout line = row();
      line.setGravity(Gravity.TOP);
      for (int j = 0; j < cols; j++) {
        View v = i + j < views.size() ? views.get(i + j) : new View(this);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(dp(2), 0, dp(2), 0);
        line.addView(v, p);
      }
      parent.addView(line, lp(-1, -2));
      gap(parent, 8);
    }
  }

  private LinearLayout actionRow(
      LinearLayout parent, String glyph, String k, String r, String meaning, Runnable action) {
    return actionRow(parent, iconKey(glyph, accent, 23), k, r, meaning, action);
  }

  // Settings uses real kanji in the selected UI font, not the illustrated shortcut marks.
  private LinearLayout settingsActionRow(
      LinearLayout parent, String glyph, String k, String r, String meaning, Runnable action) {
    TextView key = fitText(glyph, 23, 14, 1, accent);
    key.setGravity(Gravity.CENTER);
    key.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    LinearLayout line = actionRow(parent, key, k, r, meaning, action);
    key.setBackground(null);
    line.setMinimumHeight(dp(64));
    // The group supplies the resting outline. Keep a visible, unboxed focus/press state.
    int tint = (lightNavigation ? fg : accent) & 0x00ffffff;
    StateListDrawable feedback = new StateListDrawable();
    feedback.addState(new int[] {android.R.attr.state_enabled, android.R.attr.state_pressed},
        new ColorDrawable(((lightNavigation ? 31 : 44) << 24) | tint));
    feedback.addState(new int[] {android.R.attr.state_enabled, android.R.attr.state_focused},
        new ColorDrawable(((lightNavigation ? 22 : 34) << 24) | tint));
    feedback.addState(new int[0], new ColorDrawable(Color.TRANSPARENT));
    line.setBackground(feedback);
    line.setPaddingRelative(dp(6), dp(8), dp(6), dp(8));
    return line;
  }

  private LinearLayout actionRow(
      LinearLayout parent, View key, String k, String r, String meaning, Runnable action) {
    return actionRow(parent, key, k, r, meaning, action, label(k, r, 17, meaning));
  }

  private LinearLayout actionRow(
      LinearLayout parent, View key, String k, String r, String meaning, Runnable action,
      LinearLayout caption) {
    LinearLayout l = row();
    key.setBackground(utilityPlate(true));
    l.addView(key, lp(46, 46));
    gap(l, 12);
    l.addView(caption, new LinearLayout.LayoutParams(0, -2, 1));
    TextView more = text("›", 25, muted);
    l.addView(more, lp(18, 48));
    l.setPadding(0, dp(7), 0, dp(7));
    press(l, action, "select", k, r, meaning);
    parent.addView(l, lp(-1, -2));
    separator(parent);
    return l;
  }

  private void reloadApps(boolean invalidateLabels) {
    final int generation = appScans.advance();
    final List<AppEntry> before = apps;
    final boolean firstLoad = !appsLoaded;
    if (appIo.isShutdown()) return;
    appIo.execute(() -> {
      android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
      if (invalidateLabels) {
        appJa.clear();
        appEn.clear();
      }
      // Preserve cache invalidation even when a refresh that doesn't clear labels
      // overtakes a package-change refresh on the same serial worker.
      if (!appScans.canContinue(generation)) return;
      List<AppEntry> found;
      ExactAppSearchIndex<AppEntry> exact;
      DrawerCatalogProjection projection;
      boolean changed;
      try {
        found = queryApps(generation);
        if (found == null || !appScans.canContinue(generation)) return;
        changed = !sameAppCatalog(before, found);
        exact = (changed || firstLoad) ? buildExactAppSearchIndex(found) : null;
        if (changed || firstLoad) for (AppEntry app : found) {
          if (!appScans.canContinue(generation)) return;
          // These strings depend on the immutable catalog entry, not the current theme
          // or language setting. Do normalization once on the catalog worker.
          app.drawerGlyph = app.gameGlyph.isEmpty()
              ? AppNames.drawerIcon(app.pkg, app.label, app.katakanaGlyph) : app.gameGlyph;
          app.drawerEnglishGuide = EnglishGuide.caption(app.label, app.kana);
        }
        projection = (changed || firstLoad) ? DrawerCatalogProjection.build(found,
            app -> AppDrawerIndex.sectionFor(app.pkg, app.customReading, app.displayReading,
                app.label, app.katakanaGlyph),
            app -> app.displayReading.isEmpty() ? app.katakanaGlyph + app.label : app.displayReading,
            app -> app.label) : null;
      } catch (RuntimeException | LinkageError failure) {
        android.util.Log.w(LOG_TAG, "Could not refresh app list", failure);
        handler.post(() -> {
          if (isDestroyed() || degraded || !appScans.isCurrent(generation)) return;
          boolean verificationChanged = !appsLoaded || appCatalogVerified || !appCatalogFailed;
          appsLoaded = true;
          appCatalogVerified = false;
          appCatalogFailed = true;
          if (verificationChanged) {
            appCatalogUiDirty = true;
            renderAppCatalogIfNeeded();
          }
        });
        return;
      }
      if (!appScans.canContinue(generation)) return;
      List<AppEntry> snapshot = found;
      handler.post(() -> {
        if (isDestroyed() || degraded || !appScans.isCurrent(generation)) return;
        boolean verificationChanged = !appCatalogVerified;
        appsLoaded = true;
        appCatalogVerified = true;
        catalogVerifiedAt = SystemClock.elapsedRealtime();
        appCatalogFailed = false;
        if (changed || firstLoad) {
          // All indices were built for this exact ordered snapshot and generation.
          apps = Collections.unmodifiableList(snapshot);
          exactApps = exact;
          drawerApps = projection;
        }
        if (changed || firstLoad || verificationChanged) {
          rememberLoadedShortcutState();
          appCatalogUiDirty = true;
          renderAppCatalogIfNeeded();
        }
      });
    });
  }

  private void renderAppCatalogIfNeeded() {
    if (!active || !appCatalogUiDirty || degraded || LauncherDialog.isShowing(this)) return;
    if (page.equals("apps") && !expanding && touchInProgress) return;
    if (page.equals("search") && !expanding) {
      if (refreshVisibleAppSearch == null) return;
      appCatalogUiDirty = false;
      refreshVisibleAppSearch.run();
      return;
    }
    appCatalogUiDirty = false;
    if (page.equals("apps") && !expanding) render(false, captureDrawerViewport());
    else if (page.equals("home") || page.equals("apps") || page.equals("homeEditor")) render();
  }

  private static boolean sameAppCatalog(List<AppEntry> before, List<AppEntry> after) {
    if (before.size() != after.size()) return false;
    // Both snapshots are ordered lists; this comparison runs on the catalog worker.
    for (int i = 0; i < before.size(); i++) {
      AppEntry a = before.get(i), b = after.get(i);
      if (!a.component.equals(b.component) || !a.label.equals(b.label) || !a.glyph.equals(b.glyph)
          || !a.gameGlyph.equals(b.gameGlyph)
          || !a.katakanaGlyph.equals(b.katakanaGlyph) || !a.customReading.equals(b.customReading)
          || !a.kana.equals(b.kana) || !a.originalName.equals(b.originalName)
          || !a.displayReading.equals(b.displayReading) || !a.iconOverride.equals(b.iconOverride))
        return false;
    }
    return true;
  }

  private List<AppEntry> queryApps(int generation) {
    List<AppEntry> found = new ArrayList<>();
    Set<String> gamePackages = new HashSet<>();
    CatalogLocaleResources<Context, Resources, PackageManager.NameNotFoundException> localeResources =
        new CatalogLocaleResources<>(pkg -> createPackageContext(pkg, 0), (context, locale) -> {
          Configuration config = new Configuration(context.getResources().getConfiguration());
          config.setLocale(locale);
          return context.createConfigurationContext(config).getResources();
        });
    PackageManager pm = getPackageManager();
    Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    // The PackageManager call itself is synchronous. Once it returns, do not spend
    // resources localizing and sorting a result already superseded by a newer scan.
    if (!appScans.visit(generation, pm.queryIntentActivities(query, 0),
        activity -> collectLauncherEntry(activity, pm, localeResources, found, gamePackages))) return null;
    if (!gamePackages.isEmpty()) {
      Map<String, String> gameIcons = GameKanjiIcons.assign(gamePackages);
      for (AppEntry app : found) {
        String marker = gameIcons.get(app.pkg);
        if (marker == null) continue;
        app.gameGlyph = marker;
        if (app.iconOverride.isEmpty()) app.glyph = marker;
      }
    }
    found.sort(Comparator.comparing(app -> app.label, java.text.Collator.getInstance(Locale.JAPANESE)));
    return found;
  }

  private void collectLauncherEntry(ResolveInfo ri, PackageManager pm,
      CatalogLocaleResources<Context, Resources, PackageManager.NameNotFoundException> localeResources,
      List<AppEntry> found, Set<String> gamePackages) {
    if (ri == null || ri.activityInfo == null || !ri.activityInfo.enabled) return;
    String p = ri.activityInfo.packageName, activity = ri.activityInfo.name;
    if (p == null || activity == null || p.equals(getPackageName())
        || p.equals("dev.kotoba.launcher") || p.equals("dev.kotoba.launcher.next")) return;
    ApplicationInfo info = ri.activityInfo.applicationInfo;
    if (info != null && (info.category == ApplicationInfo.CATEGORY_GAME
        || (info.flags & ApplicationInfo.FLAG_IS_GAME) != 0)) gamePackages.add(p);
    ComponentName component = new ComponentName(p, activity);
    String raw = p;
    try {
      CharSequence title = ri.loadLabel(pm);
      if (title != null && title.length() > 0) raw = title.toString();
    } catch (RuntimeException ignored) {}
    try {
      found.add(localizeApp(ri, p, component, safeAppLabel(raw), localeResources));
    } catch (RuntimeException | LinkageError invalidLabel) {
      // A bad third-party label must not hide other apps or prevent Home launching.
      String fallback = AppNames.safeLabel(raw);
      AppEntry safe = new AppEntry(fallback, fallback, "・", component);
      safe.customReading = safe.iconOverride = "";
      safe.katakanaGlyph = "・";
      found.add(safe);
      android.util.Log.w(LOG_TAG, "Used original label for a launcher entry", invalidLabel);
    }
  }

  private AppEntry localizeApp(ResolveInfo ri, String p, ComponentName component, String raw,
      CatalogLocaleResources<Context, Resources, PackageManager.NameNotFoundException> localeResources) {
      String name = "", glyph = AppNames.knownKanjiIcon(p);
      String english = localizedAppLabel(ri, Locale.US, appEn, raw, localeResources);
      String japanese = localizedAppLabel(ri, Locale.JAPAN, appJa, name, localeResources);
      switch (p) {
        case "com.ichi2.anki":
          name = "アンキ";
          glyph = "暗";
          break;
        case "com.renshuu.renshuu_org":
          name = "れんしゅう";
          glyph = "学";
          break;
        case "com.spotify.music":
          name = "スポティファイ";
          glyph = "音";
          break;
        case "com.google.android.youtube":
          name = "ユーチューブ";
          glyph = "映";
          break;
        case "com.android.chrome":
          name = "クローム";
          glyph = "網";
          break;
        case "com.android.settings":
          name = "設定";
          glyph = "設";
          break;
        case "com.sec.android.app.sbrowser":
          name = "ブラウザ";
          glyph = "網";
          break;
        case "com.sec.android.app.clockpackage":
          name = "時計";
          glyph = "時";
          break;
        case "com.sec.android.app.camera":
        case "com.android.camera2":
        case "com.google.android.GoogleCamera":
          name = "カメラ";
          glyph = "写";
          break;
        case "com.sec.android.app.gallery3d":
        case "com.google.android.apps.photos":
          name = "写真";
          glyph = "写";
          break;
        case "com.samsung.android.app.notes":
          name = "ノート";
          glyph = "記";
          break;
        case "com.android.dialer":
        case "com.google.android.dialer":
        case "com.samsung.android.dialer":
          name = "電話";
          glyph = "話";
          break;
        case "com.android.contacts":
        case "com.samsung.android.app.contacts":
        case "com.google.android.contacts":
          name = "連絡先";
          glyph = "連";
          break;
        case "com.google.android.apps.messaging":
        case "com.samsung.android.messaging":
        case "com.android.messaging":
          name = "メッセージ";
          glyph = "信";
          break;
        case "com.sec.android.app.myfiles":
        case "com.google.android.documentsui":
        case "com.android.documentsui":
          name = "ファイル";
          break;
        case "com.samsung.android.calendar":
        case "com.google.android.calendar":
        case "com.android.calendar":
          name = "予定";
          glyph = "暦";
          break;
        case "com.google.android.apps.maps":
          name = "マップ";
          glyph = "地";
          break;
        default:
          break;
      }
      String id = component.flattenToString();
      String nativeName = AppNames.nativeJapaneseLabel(japanese, raw);
      if (!nativeName.isEmpty()) name = nativeName;
      if (name.isEmpty()) name = japaneseDrawerLabel(english);
      String originalName = japaneseDrawerLabel(name);
      String nameOverride = get("name:" + id, "");
      name = nameOverride.isEmpty() ? originalName : japaneseDrawerLabel(nameOverride);
      AppEntry app = new AppEntry(name, english, glyph.isEmpty() ? AppInitial.of(name, "") : glyph, component);
      app.originalName = originalName;
      app.customReading = get("reading:" + id, "");
      app.iconOverride = get("glyph:" + id, "");
      app.displayReading = AppNames.appReading(name, app.customReading);
      app.searchableReading = AppSearchOrder.readingKey(AppSearchOrder.labelKey(app.displayReading));
      app.katakanaGlyph = AppNames.indexInitial(name, app.displayReading);
      if (!app.iconOverride.isEmpty()) app.glyph = app.iconOverride;
      return app;
  }

  private String safeAppLabel(String label) {
    return AppNames.safeLabel(label);
  }

  private String localizedAppLabel(ResolveInfo info, Locale locale,
      Map<String, String> cache, String fallback,
      CatalogLocaleResources<Context, Resources, PackageManager.NameNotFoundException> localeResources) {
    String packageName = info.activityInfo.packageName;
    String cacheKey = packageName + "/" + info.activityInfo.name;
    String saved = cache.get(cacheKey);
    if (saved != null) return saved;
    String label = fallback;
    if (info.nonLocalizedLabel != null) label = info.nonLocalizedLabel.toString().trim();
    else if (info.labelRes == 0 && info.activityInfo.nonLocalizedLabel != null)
      label = info.activityInfo.nonLocalizedLabel.toString().trim();
    else {
      try {
        Resources resources = localeResources.forLocale(packageName, locale);
        int[] ids = {info.labelRes, info.activityInfo.labelRes, info.activityInfo.applicationInfo.labelRes};
        for (int id : ids) {
          if (id == 0) continue;
          try {
            String candidate = resources.getText(id).toString().trim();
            if (!candidate.isEmpty()) {
              label = candidate;
              break;
            }
          } catch (android.content.res.Resources.NotFoundException ignored) {}
        }
      } catch (PackageManager.NameNotFoundException | RuntimeException unavailable) {
        // A just-removed app can disappear between discovery and resource lookup.
      }
    }
    label = safeAppLabel(label);
    cache.put(cacheKey, label);
    return label;
  }

  private String japaneseDrawerLabel(String label) {
    // Generate a Japanese name locally, without asking for network access.
    label = safeAppLabel(label);
    if (!AppNames.hasJapanese(label) && AppNames.hasNonLatinLetters(label)) {
      try {
        if (latinize == null) latinize = android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII");
        label = latinize.transliterate(label);
      } catch (RuntimeException | LinkageError unavailable) {
        // Older Android builds may not provide all ICU transforms.
      }
    }
    return AppNames.japanese(label);
  }

  private void appTitleHelp(View anchor, AppEntry app) {
    sound("open");
    definition(anchor, app.label, appReading(app), app.kana, null);
  }

  private int appColor(AppEntry app) {
    return AppIconPalette.accent(app.pkg);
  }

  private AppIconPalette.Face appKeyColors(int color) {
    AppIconPalette.Face colors = appKeyPalette.get(color);
    if (colors == null) {
      colors = lightNavigation || oledBlack ? AppIconPalette.face(color, edge, oledBlack)
          : AppIconPalette.darkFace(color, hi, lo, edge, false);
      appKeyPalette.put(color, colors);
      appKeyHalos.put(color, AppIconPalette.neonHalo(colors, color, lightNavigation));
    }
    return colors;
  }

  private Drawable createDrawerIconFace(int color) {
    AppIconPalette.Face colors = appKeyColors(color);
    Drawable face = iconShell(dp(8), dp(1.5f),
        colors, appKeyHalos.get(color), lightNavigation);
    face.setBounds(0, 0, dp(39), dp(39));
    return face;
  }

  private void colorAppKey(View key, int color, int radius) {
    AppIconPalette.Face colors = appKeyColors(color);
    key.setBackground(iconShell(dp(radius), dp(1.5f),
        colors, appKeyHalos.get(color), lightNavigation));
    setAppKeyInk(key, colors.ink);
  }

  private static void setAppKeyInk(View key, int ink) {
    if (key instanceof TextView)
      ((TextView) key).setTextColor(ink);
    else if (key instanceof GlyphKey)
      ((GlyphKey) key).paint.setColor(ink);
  }

  private Set<String> favorites() {
    Set<String> fs = stringSet("favorites", null);
    if (fs != null) return new HashSet<>(fs);
    Set<String> out = new HashSet<>();
    for (AppEntry a : apps)
      if (HomePinPolicy.isDefaultPackage(a.pkg)) out.add(a.component.flattenToString());
    return out;
  }

  private List<AppEntry> orderedFavorites() {
    LinkedHashMap<String, AppEntry> remaining = new LinkedHashMap<>();
    Set<String> ids = favorites();
    for (AppEntry app : apps) {
      String key = app.component.flattenToString();
      if (ids.contains(key)) remaining.put(key, app);
    }
    List<AppEntry> out = new ArrayList<>();
    for (String id : get("favoriteOrder", "").split("\n")) {
      AppEntry app = remaining.remove(id);
      if (app != null) out.add(app);
    }
    out.addAll(remaining.values());
    return out;
  }

  private boolean moveFavorite(AppEntry app, int step) {
    if (!active || !page.equals("home") || expanding) return false;
    List<AppEntry> list = orderedFavorites();
    FavoriteInlineOrder order = favoriteInlineOrder;
    if (order != null && order.grid) {
      Set<String> launchable = new HashSet<>();
      for (AppEntry entry : list) launchable.add(entry.component.flattenToString());
      List<String> cells = FavoriteGridSlots.gridPositions(get("favoriteOrder", ""), shortcutUndoIds());
      int target = FavoriteGridSlots.stepOccupied(cells, app.component.flattenToString(), step, launchable);
      return target >= 0 && snapHomeFavorite(app, target, FavoriteGridLayout.MAX_CELLS, order.slots, true);
    }
    int i = favoriteIndex(list, app);
    int destination = i + step;
    if (i < 0 || destination < 0 || destination >= list.size()
        || !active || !page.equals("home") || expanding) return false;
    Collections.swap(list, i, destination);
    saveFavoriteOrder(list, app, destination, true);
    return true;
  }

  private void insertFavorite(AppEntry source, AppEntry target) {
    List<AppEntry> list = orderedFavorites();
    int sourceIndex = favoriteIndex(list, source), targetIndex = favoriteIndex(list, target);
    int destination = FavoriteReorder.dropIndex(list.size(), sourceIndex, targetIndex);
    if (destination < 0) return;
    list.add(destination, list.remove(sourceIndex));
    saveFavoriteOrder(list, source, destination, false);
  }

  private boolean snapHomeFavorite(AppEntry app, int target, int renderedEnd, int slotsPerPage,
      boolean restoreFocus) {
    String from = app.component.flattenToString();
    Set<String> available = new HashSet<>();
    for (AppEntry entry : orderedFavorites()) available.add(entry.component.flattenToString());
    List<String> cells = FavoriteGridSlots.gridPositions(get("favoriteOrder", ""), shortcutUndoIds());
    List<String> moved = FavoriteGridSlots.snap(cells, from, target, renderedEnd, available);
    if (moved == null) return false;
    put("favoriteOrder", FavoriteGridSlots.encode(moved));
    sound("complete");
    favoritePage = target / slotsPerPage;
    fillFavorites(0);
    if (restoreFocus) restoreFavoriteFocus(app,
        app.label + " · Grid cell " + (target % slotsPerPage + 1));
    return true;
  }

  private int favoriteIndex(List<AppEntry> list, AppEntry app) {
    for (int i = 0; i < list.size(); i++)
      if (list.get(i).component.equals(app.component)) return i;
    return -1;
  }

  private void saveFavoriteOrder(List<AppEntry> list, AppEntry moved, int position, boolean restoreFocus) {
    List<String> visible = new ArrayList<>();
    for (AppEntry app : list) visible.add(app.component.flattenToString());
    String stored = get("favoriteOrder", "");
    List<String> sparse = FavoriteGridSlots.sparse(stored) ? FavoriteGridSlots.reorderVisible(
        FavoriteGridSlots.positions(stored, shortcutUndoIds()), visible) : null;
    put("favoriteOrder", sparse == null
        ? String.join("\n", FavoriteSlots.replaceVisible(savedFavoriteSlots(), visible))
        : FavoriteGridSlots.encode(sparse));
    sound("complete");
    if (favoriteInlineOrder == null || !favoriteInlineOrder.focusedTray()) {
      render();
      return;
    }
    int gridPosition = sparse != null && favoriteInlineOrder.grid
        ? sparse.indexOf(moved.component.flattenToString()) : position;
    favoritePage = Math.max(0, gridPosition) / favoriteInlineOrder.slots;
    fillFavorites(0);
    if (restoreFocus) restoreFavoriteFocus(moved,
        moved.label + " · Shortcut " + (position + 1) + " of " + list.size());
  }

  private void restoreFavoriteFocus(AppEntry moved, String announcement) {
    if (favoriteInlineOrder == null) return;
    for (FavoriteDragTile tile : favoriteInlineOrder.tiles) {
      if (tile.app == null || !tile.app.component.equals(moved.component)) continue;
      tile.action.postOnAnimation(() -> {
        if (!tile.action.isAttachedToWindow()) return;
        tile.action.requestFocus();
        android.view.accessibility.AccessibilityManager accessibility =
            getSystemService(android.view.accessibility.AccessibilityManager.class);
        if (accessibility != null && accessibility.isTouchExplorationEnabled())
          tile.action.performAccessibilityAction(
              android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        tile.action.announceForAccessibility(announcement);
      });
      break;
    }
  }

  private void rememberLoadedShortcutState() {
    Set<String> pinned = favorites();
    SharedPreferences.Editor change = prefs.edit();
    boolean dirty = false;
    for (AppEntry app : apps) {
      String id = app.component.flattenToString();
      if (!pinned.contains(id)) continue;
      String key = "homePinLabel:" + id;
      String name = AppNames.safeLabel(app.label);
      if (!name.equals(get(key, ""))) {
        change.putString(key, name);
        dirty = true;
      }
    }
    String stored = get("favoriteOrder", "");
    List<String> ids = shortcutUndoIds();
    String order;
    if (FavoriteGridSlots.sparse(stored)) {
      if (pendingShortcutUndo != null && !ids.contains(pendingShortcutUndo.key))
        ids.add(pendingShortcutUndo.key);
      order = FavoriteGridSlots.encode(FavoriteGridSlots.positions(stored, ids));
    } else order = String.join("\n", FavoriteSlots.replaceVisible(savedFavoriteSlots(), ids));
    if (!order.equals(get("favoriteOrder", ""))) {
      change.putString("favoriteOrder", order);
      dirty = true;
    }
    if (dirty) change.apply();
  }

  private boolean launch(AppEntry a) {
    return launch(a, null);
  }

  private boolean launch(AppEntry a, View origin) {
    try {
      startAppWithReveal(
          new Intent(Intent.ACTION_MAIN)
              .addCategory(Intent.CATEGORY_LAUNCHER)
              .setComponent(a.component)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
          origin);
      return true;
    } catch (ActivityNotFoundException unavailable) {
      showAppLaunchFailure(a, false);
    } catch (SecurityException denied) {
      showAppLaunchFailure(a, true);
    }
    return false;
  }

  /**
   * A small CRT-like window reveal, anchored to the pressed key, not a fake splash.
   * Android runs it with its task compositor and can substitute its own transition.
   */
  private ActivityOptions appRevealOptions(View origin) {
    if (!motion()) return null;
    View source = origin;
    Rect visible = new Rect();
    if (source == null || !source.isAttachedToWindow() || !source.getLocalVisibleRect(visible)
        || visible.isEmpty()) {
      source = root;
      if (source == null || !source.isAttachedToWindow() || !source.getLocalVisibleRect(visible)
          || visible.isEmpty()) return null;
    }
    int width = Math.max(1, Math.min(visible.width(), dp(54)));
    int height = Math.max(1, Math.min(visible.height(), dp(38)));
    return ActivityOptions.makeClipRevealAnimation(source,
        visible.left + (visible.width() - width) / 2,
        visible.top + (visible.height() - height) / 2, width, height);
  }

  private void startAppWithReveal(Intent intent, View origin) {
    ActivityOptions options = appRevealOptions(origin);
    if (!motion()) intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
    // Never post or wait on a launcher animation before handing off to Android.
    startActivity(intent, options == null ? null : options.toBundle());
  }

  private void showAppLaunchFailure(AppEntry app, boolean denied) {
    sound("unavailable");
    String japaneseName = app.label;
    String englishName = TextUtils.isEmpty(app.kana) ? japaneseName : app.kana;
    String title = denied ? "起動が制限されています" : "アプリを開けません";
    String reading = denied ? "きどうがせいげんされています" : "アプリをひらけません";
    String heading = denied ? "Android did not allow Hikoboshi to open this app."
        : "Hikoboshi could not find this app’s launch shortcut.";
    LinearLayout details = col();
    details.setPadding(dp(12), dp(6), dp(12), dp(10));
    LinearLayout name = explainLabel(label(japaneseName, appReading(app), 19),
        japaneseName, appReading(app), englishName);
    name.setContentDescription(japaneseName.equals(englishName) ? japaneseName
        : japaneseName + " · " + englishName);
    details.addView(name, lp(-1, -2));
    gap(details, 8);
    String hint = denied ? "端末の利用制限を確認してください。仕事用のアプリなら、仕事用プロファイルも確認してください。"
        : "アプリ一覧で確認してください。見つからない場合は、インストールや無効化の状態を確認してください。";
    String hintReading = denied ? "たんまつのりようせいげんをかくにんしてください。しごとようのアプリなら、しごとようプロファイルもかくにんしてください。"
        : "アプリいちらんでかくにんしてください。みつからないばあいは、インストールやむこうかのじょうたいをかくにんしてください。";
    String hintEnglish = denied
        ? "Check for device or administrator restrictions. If it’s a work app, check that your work profile is enabled."
        : "Check the app drawer. If the app is missing, check that it’s still installed and enabled.";
    TextView nextStep = glossText(hint, hintReading, hintEnglish, 14, muted);
    nextStep.setContentDescription(hint + " · " + hintEnglish);
    details.addView(nextStep, lp(-1, -2));
    LauncherDialog.Builder dialog = dialogBuilder().allowNested().setView(details)
        .inspectHeading((view, ignored) -> {
          view.setContentDescription(title + " · " + heading);
          explainLabel(view, title, reading, heading);
        })
        .inspectActions((view, action) -> {
          if ("アプリ一覧を開く".contentEquals(action)) {
            view.setContentDescription("アプリ一覧を開く · Open app drawer");
            explainLabel(view, "アプリ一覧を開く", "アプリいちらんをひらく", "Open the app drawer.");
          } else {
            view.setContentDescription("閉じる · Close");
            inspectMenuAction(view, action);
          }
        })
        .setNegativeButton("閉じる", null);
    if (!denied && !page.equals("apps") && !page.equals("search"))
      dialog.setPositiveButton("アプリ一覧を開く", (d, which) -> go("apps", ""));
    showConsole(dialog, title);
  }

  private String appReading(AppEntry a) {
    return a.displayReading;
  }

  private View appTile(AppEntry a) {
    boolean drawer = page.equals("apps");
    View v =
        tile(
            drawer ? a.drawerGlyph : a.glyph,
            a.label,
            appReading(a),
            drawer ? appColor(a) : accent,
            () -> {
              if (editing) editApp(a);
              else launch(a);
            });
    if (drawer) colorAppKey(((LinearLayout) v).getChildAt(0), appColor(a), 11);
    setExamine(v, x -> {
      if (drawer) appTitleHelp(v, a);
      else {
        sound("open");
        editApp(a);
      }
      return true;
    });
    return v;
  }

  private void appSearchRow(LinearLayout l, AppEntry a, boolean readingOnly) {
    String reading = appReading(a);
    LinearLayout caption;
    if (readingOnly && !show(a.label, reading).equals(reading)) {
      // Replace the usual ruby with a subtitle on phonetic-only hits, including kanji mode.
      caption = col();
      caption.addView(text(a.label, 17, fg), lp(-1, -2));
      TextView guide = readingGuide(reading, 10, muted);
      guide.setSingleLine();
      guide.setEllipsize(TextUtils.TruncateAt.END);
      caption.addView(guide, lp(-1, -2));
      caption.setContentDescription(a.label + " · " + reading);
    } else caption = label(a.label, reading, 17);
    View key = iconKey(a.drawerGlyph, accent, 23);
    LinearLayout app = actionRow(l, key, a.label, reading, a.kana, () -> {
      if (editing) editApp(a);
      else launch(a, key);
    }, caption);
    colorAppKey(key, appColor(a), 9);
    setExamine(app, v -> {
      appTitleHelp(app, a);
      return true;
    });
  }

  private boolean festivalLandscapeDrawer(Configuration config) {
    return !expanding && page.equals("apps") && festivalDrawerWindow(config);
  }

  private boolean festivalDrawerWindow(Configuration config) {
    return config.orientation == Configuration.ORIENTATION_LANDSCAPE
        && config.screenWidthDp >= 560 && config.screenWidthDp > config.screenHeightDp;
  }

  private void addDrawerEditButton(LinearLayout header) {
    // Reserve a 48dp target, with breathing room before the rail in either handedness.
    LinearLayout.LayoutParams target = lp(64, 48);
    target.setMarginStart(dp(8));
    target.setMarginEnd(dp(8));
    header.addView(drawerEditButton(), target);
  }

  private TextView drawerEditButton() {
    String title = editing ? "完了" : "編集";
    String reading = editing ? "かんりょう" : "へんしゅう";
    String description = editing ? "完了 · Finish editing apps" : "編集 · Edit app names and readings";
    TextView button = miniButton(title, reading, description, () -> {
      editing = !editing;
      render();
    });
    button.setSelected(editing);
    // Match Kotoba's tinted edge treatment without crowding the label with a bead.
    int ink = readableSecondary(fg, well, bg);
    button.setTextColor(ink);
    button.setText(englishGuides() ? englishGuideText(title, editing ? "Done" : "Edit", ink)
        : show(title, reading));
    styleKotobaChoiceAccent(button, editing ? KOTOBA_READER : KOTOBA_SORT, 0, 0);
    // Draw only the 60×36dp face; the full button remains focusable and touchable.
    button.setBackground(new android.graphics.drawable.InsetDrawable(
        button.getBackground(), dp(2), dp(6), dp(2), dp(6)));
    button.setPadding(dp(5), dp(6), dp(5), dp(6));
    return button;
  }

  private static final int DRAWER_VERMILION = 0xffd24b36;
  private static final int DRAWER_TEAL = 0xff006978;
  private static final int DRAWER_GOLD = 0xfff3b34f;

  private Drawable festivalDrawerPlate(int fill, int rim, int radius) {
    if (pixelStyle()) return ConsoleShellDrawable.roundedGradient(
        dp(radius), dp(1), fill, fill, rim).pixelEdges(true);
    GradientDrawable face = new GradientDrawable();
    face.setColor(fill);
    face.setCornerRadius(dp(radius));
    face.setStroke(dp(1), rim);
    return face;
  }

  private int festivalDrawerTint(String group) {
    if ("★".equals(group)) return DRAWER_VERMILION;
    return group.codePointAt(0) % 2 == 0 ? DRAWER_TEAL : DRAWER_GOLD;
  }

  private TextView festivalDrawerSeal() {
    TextView seal = text("選", 18, Color.WHITE);
    seal.setGravity(Gravity.CENTER);
    seal.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    seal.setBackground(kotobaDrumFace(0xffb4432c));
    return seal;
  }

  private void addFestivalDrawerBanner() {
    // Keep the warm drum, but leave the header open so the edit control stands on its own.
    int ink = readableSecondary(fg, bg, bg);
    int soft = readableSecondary(muted, bg, bg);
    LinearLayout bar = row();
    bar.setPaddingRelative(dp(8), dp(3), 0, dp(3));
    bar.addView(festivalDrawerSeal(), lp(34, 34));
    gap(bar, 9);

    LinearLayout words = col();
    LinearLayout title = label("アプリを選ぶ", "アプリをえらぶ", 18, ink, soft, "Choose an app");
    title.setAccessibilityHeading(true);
    explainLabel(title, "アプリを選ぶ", "アプリをえらぶ", "Choose an app");
    words.addView(title, lp(-1, -2));
    if (editing) {
      TextView help = glossText("タップで編集、長押しで英語名", "タップでへんしゅう、ながおしでえいごめい",
          "Tap to edit. Hold for the English name.", 12, soft);
      words.addView(help, lp(-1, -2));
    } else if (appsLoaded && !apps.isEmpty()) {
      String count = Integer.toString(apps.size());
      words.addView(label(count + "件 · かな索引", count + "けん・かなさくいん",
          12, soft, soft, count + " apps · Kana index"), lp(-1, -2));
    }
    bar.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
    addDrawerEditButton(bar);
    body.addView(bar, lp(-1, -2));
    gap(body, 6);
  }

  private static final String HORIZONTAL_DRAWER_PREF = "horizontalLandscapeDrawer";
  private ComponentName horizontalDrawerApp;
  private HorizontalAppSelector horizontalAppSelector;

  private void showHorizontalDrawer() {
    if (!appsLoaded || apps.isEmpty()) {
      showIndexedApps(false);
      return;
    }
    HorizontalAppSelector selector = new HorizontalAppSelector();
    horizontalAppSelector = selector;
    // Reuse the established rail, including its empty-group disabled states and Examine.
    for (int bucket = 0; bucket < AppDrawerIndex.SECTION_ORDER.size(); bucket++)
      if (drawerApps.start(bucket) < drawerApps.end(bucket))
        kanaAnchors.put(AppDrawerIndex.SECTION_ORDER.get(bucket), selector);
    body.addView(selector, lp(-1, -2));
    if (kanaRail != null) kanaRail.populate();
    selector.showApp(selector.current);
  }

  private final class HorizontalAppSelector extends LinearLayout {
    private final LinearLayout cards;
    private final int previewDepth;
    private final TextView section, back, forward;
    private final String language = get("language", "ruby");
    private final DrawerRowStyle names = new DrawerRowStyle(language, false);
    private final int threshold = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop() * 2;
    private int current;
    private float startX, startY;
    private boolean dragging, releaseArmed;
    private View center;

    HorizontalAppSelector() {
      super(MainActivity.this);
      setOrientation(VERTICAL);
      setPadding(dp(5), dp(4), dp(5), dp(5));
      setBackground(menuSurface(12));
      if (horizontalDrawerApp != null) for (int i = 0; i < apps.size(); i++) {
        if (!horizontalDrawerApp.equals(appAt(i).component)) continue;
        current = i;
        break;
      }
      section = text("", 13, fg);
      section.setGravity(Gravity.CENTER);
      section.setAccessibilityHeading(true);
      if (Build.VERSION.SDK_INT >= 19)
        section.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
      addView(section, lp(-1, -2));
      gap(this, 4);
      LinearLayout strip = row();
      strip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
      strip.setGravity(Gravity.CENTER);
      strip.setBaselineAligned(false);
      int safeWidth = getResources().getConfiguration().screenWidthDp - drawerHorizontalInsetsDp();
      previewDepth = HorizontalDrawerSelection.previewDepth(safeWidth - 184);
      back = selectorArrow(false);
      forward = selectorArrow(true);
      strip.addView(back, lp(48, 48));
      cards = viewportColumn(HorizontalDrawerSelection.reelWidth(previewDepth));
      cards.setOrientation(HORIZONTAL);
      cards.setGravity(Gravity.CENTER_VERTICAL);
      cards.setBaselineAligned(false);
      cards.setPadding(dp(4), 0, dp(4), 0);
      strip.addView(cards, new LinearLayout.LayoutParams(0, -2, 1f));
      strip.addView(forward, lp(48, 48));
      addView(strip, lp(-1, -2));
    }

    private TextView selectorArrow(boolean next) {
      TextView arrow = fitText(next ? "›" : "‹", 24, 18, 1, readableSecondary(fg, well, bg));
      arrow.setGravity(Gravity.CENTER);
      styleKotobaChoiceAccent(arrow, KOTOBA_SORT, 0, 0);
      arrow.setContentDescription(next ? "次のアプリ · Next app" : "前のアプリ · Previous app");
      pressDrawerRow(arrow, () -> move(next ? 1 : -1, false), "navigate", false);
      return arrow;
    }

    private AppEntry appAt(int offset) {
      return apps.get(drawerApps.catalogIndex(offset));
    }

    void selectSection(String key) {
      int bucket = AppDrawerIndex.SECTION_ORDER.indexOf(key);
      if (bucket >= 0 && drawerApps.start(bucket) < drawerApps.end(bucket))
        showApp(drawerApps.start(bucket));
    }

    private void move(int direction, boolean restoreFocus) {
      int next = HorizontalDrawerSelection.step(current, direction, apps.size());
      if (next < 0 || next == current) return;
      showApp(next);
      if (restoreFocus) center.requestFocus();
    }

    void showApp(int offset) {
      if (center != null && current == offset) return;
      int bucket = HorizontalDrawerSelection.section(drawerApps, offset);
      if (bucket < 0) return;
      int direction = center == null ? 0 : Integer.compare(offset, current);
      current = offset;
      AppEntry selected = appAt(offset);
      horizontalDrawerApp = selected.component;
      String key = AppDrawerIndex.SECTION_ORDER.get(bucket);
      if (kanaRail != null) kanaRail.highlight(key);
      String group = key.equals("★") ? "★ システム" : key;
      String position = (offset - drawerApps.start(bucket) + 1) + " / "
          + (drawerApps.end(bucket) - drawerApps.start(bucket));
      section.setText(group + "   " + position);
      section.setContentDescription((key.equals("★") ? "★ システム · System apps" : key + " · Kana group")
          + ", " + position);
      back.setEnabled(offset > 0);
      forward.setEnabled(offset + 1 < apps.size());
      back.setAlpha(back.isEnabled() ? 1f : .40f);
      forward.setAlpha(forward.isEnabled() ? 1f : .40f);
      cards.removeAllViews();
      for (int slot = -previewDepth; slot <= previewDepth; slot++) {
        if (slot > -previewDepth) gap(cards, 5);
        addCard(slot == 0 ? offset : HorizontalDrawerSelection.neighbor(drawerApps, offset, slot),
            slot == 0);
      }
      cards.animate().cancel();
      cards.setTranslationX(0f);
      if (direction != 0 && motion()) {
        cards.setTranslationX(dp(12) * direction);
        cards.animate().translationX(0f).setDuration(110).setInterpolator(PAGE_SLIDE).start();
      }
    }

    private void addCard(int offset, boolean selected) {
      LinearLayout.LayoutParams weight = new LinearLayout.LayoutParams(0, -2, selected ? 1.25f : 1f);
      if (offset < 0) {
        cards.addView(new Space(MainActivity.this), weight);
        return;
      }
      AppEntry app = appAt(offset);
      LinearLayout card = col();
      card.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
      card.setMinimumHeight(dp(selected ? 144 : 127));
      card.setPadding(dp(5), dp(5), dp(5), dp(5));
      int tone = appColor(app);
      card.setBackground(controlSurface(selected
          ? bowedShell(dp(11), dp(2), hi, lo, blend(accent, tone, .40f))
          : utilityPlate(false)));
      View icon = iconKey(app.drawerGlyph, tone, selected ? 24 : 19);
      colorAppKey(icon, tone, 8);
      icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      card.addView(icon, lp(selected ? 38 : 30, selected ? 38 : 30));
      gap(card, 3);
      String reading = appReading(app);
      String guide = EnglishGuide.MODE.equals(language) ? app.drawerEnglishGuide
          : names.showReading(app.label, reading) ? reading : "";
      // Keep the full label on the reachable card. Only the visible sign has a line limit.
      LinearLayout lettering = row();
      lettering.setBaselineAligned(false);
      lettering.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
      TextView title = verticalDrawerLettering(names.label(app.label, reading), selected ? 17 : 15, fg);
      if (!guide.isEmpty()) {
        TextView support = verticalDrawerLettering(guide, 10, muted);
        lettering.addView(support, new LinearLayout.LayoutParams(0, -1, 1f));
      }
      lettering.addView(title, new LinearLayout.LayoutParams(0, -1, 1.35f));
      card.addView(lettering, lp(-1, selected ? 92 : 83));
      card.setContentDescription(app.label + (guide.isEmpty() ? "" : " · " + guide)
          + (selected ? editing ? " · Edit app" : " · Open app" : " · Focus app"));
      card.setSelected(selected);
      pressDrawerRow(card, () -> {
        if (!selected) showApp(offset);
        else if (editing) editApp(app);
        else launch(app, icon);
      }, selected ? "select" : "navigate", false);
      setExamine(card, v -> { appTitleHelp(card, app); return true; });
      card.setAccessibilityDelegate(ENGLISH_APP_NAME_ACTION);
      if (selected) {
        center = card;
        card.setOnKeyListener((view, key, event) -> {
          if (key != android.view.KeyEvent.KEYCODE_DPAD_LEFT
              && key != android.view.KeyEvent.KEYCODE_DPAD_RIGHT) return false;
          int direction = key == android.view.KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
          if (HorizontalDrawerSelection.step(current, direction, apps.size()) == current) return false;
          if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            sound("navigate");
            move(direction, true);
          }
          return true;
        });
      }
      cards.addView(card, weight);
    }

    private TextView verticalDrawerLettering(String label, int size, int ink) {
      TextView column = fitText(HorizontalDrawerSelection.verticalLabel(label, 7), size, 8, 7, ink);
      column.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
      column.setIncludeFontPadding(false);
      column.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      return column;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
      int action = e.getActionMasked();
      if (action != MotionEvent.ACTION_DOWN && (releaseArmed || dragging)
          && LauncherDialog.isShowing(MainActivity.this)) {
        // Examine opens above the card without starting a new touch stream.
        // Discard the old card's stream rather than moving the drawer behind it.
        releaseArmed = false;
        MotionEvent cancel = MotionEvent.obtain(e);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        try { super.dispatchTouchEvent(cancel); } finally { cancel.recycle(); }
        return true;
      }
      if (action == MotionEvent.ACTION_DOWN) {
        releaseArmed = true;
      } else if (e.getPointerCount() != 1 || action == MotionEvent.ACTION_POINTER_DOWN
          || action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_CANCEL) {
        releaseArmed = false;
      } else if (action == MotionEvent.ACTION_UP) {
        boolean armed = releaseArmed;
        releaseArmed = false;
        float dx = e.getX() - startX, dy = e.getY() - startY;
        if (armed && !dragging && isAttachedToWindow() && horizontalAppSelector == this
            && page.equals("apps") && !editing && !expanding
            && !LauncherDialog.isShowing(MainActivity.this)
            && HorizontalDrawerSelection.horizontalDrag(dx, dy, threshold)) {
          android.view.accessibility.AccessibilityManager manager =
              getSystemService(android.view.accessibility.AccessibilityManager.class);
          if (manager == null || !manager.isTouchExplorationEnabled()) {
            // The finger can cross slop on release. Cancel the card before it can click.
            MotionEvent cancel = MotionEvent.obtain(e);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            try { super.dispatchTouchEvent(cancel); } finally { cancel.recycle(); }
            settleHorizontalDrag(dx);
            return true;
          }
        }
      }
      return super.dispatchTouchEvent(e);
    }

    private void settleHorizontalDrag(float dx) {
      int direction = dx < 0f ? 1 : -1;
      if (HorizontalDrawerSelection.step(current, direction, apps.size()) != current) {
        sound("navigate");
        move(direction, false);
      }
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
      int action = e.getActionMasked();
      if (action == MotionEvent.ACTION_DOWN) {
        startX = e.getX();
        startY = e.getY();
        dragging = false;
      } else if (action == MotionEvent.ACTION_MOVE && releaseArmed && e.getPointerCount() == 1
          && HorizontalDrawerSelection.horizontalDrag(e.getX() - startX, e.getY() - startY, threshold)) {
        android.view.accessibility.AccessibilityManager manager =
            getSystemService(android.view.accessibility.AccessibilityManager.class);
        if (manager != null && manager.isTouchExplorationEnabled()) return false;
        dragging = true;
        getParent().requestDisallowInterceptTouchEvent(true);
        return true;
      }
      return super.onInterceptTouchEvent(e);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
      if (!dragging) return super.onTouchEvent(e);
      int action = e.getActionMasked();
      if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP
          || action == MotionEvent.ACTION_POINTER_DOWN) {
        float dx = e.getX() - startX, dy = e.getY() - startY;
        if (action == MotionEvent.ACTION_UP && HorizontalDrawerSelection.horizontalDrag(dx, dy, threshold))
          settleHorizontalDrag(dx);
        dragging = false;
        getParent().requestDisallowInterceptTouchEvent(false);
      }
      return true;
    }
  }

  private void appsPage() {
    if (festivalLandscapeDrawer(getResources().getConfiguration())) {
      addFestivalDrawerBanner();
      if (flag(HORIZONTAL_DRAWER_PREF, false)) showHorizontalDrawer();
      else showIndexedApps(false);
      return;
    }
    LinearLayout top = row();
    boolean portrait = getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
    if (portrait) {
      top.setPaddingRelative(dp(7), 0, 0, 0);
      if (contentWidth() >= 250) {
        top.addView(festivalDrawerSeal(), lp(34, 34));
        gap(top, 8);
      }
    }
    int ink = portrait ? readableSecondary(fg, bg, bg) : fg;
    int soft = portrait ? readableSecondary(muted, bg, bg) : muted;
    LinearLayout title = explainLabel(label("アプリ", "", 25, ink, soft, "Apps"), "アプリ", "", "Apps");
    title.setAccessibilityHeading(true);
    top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
    addDrawerEditButton(top);
    body.addView(top, lp(-1, -2));
    gap(body, 6);
    if (editing) {
      body.addView(glossText("タップで編集、長押しで英語名", "タップでへんしゅう、ながおしでえいごめい", "Tap to edit. Hold to see the English name.", 13, muted));
    } else if (appsLoaded && !apps.isEmpty()) {
      // Count the actual catalog, including pinned System apps only once.
      String count = Integer.toString(apps.size());
      body.addView(glossText(count + "件 · かな索引で移動", count + "けん・かなさくいんでいどう",
          count + " apps · Use the kana index to jump.", 13, muted), lp(-1, -2));
    }
    gap(body, 10);
    showIndexedApps(false);
  }

  private int drawerInteraction;

  private DrawerViewport<ComponentName> captureDrawerViewport() {
    if (!renderedPage.equals("apps") || renderedPlayer || scroll == null || body == null
        || scroll.getScrollY() <= 0 || scroll.getHeight() <= 0) return null;
    int y = scroll.getScrollY(), height = scroll.getHeight();
    String selectedSection = kanaRail != null && kanaRail.requestedScrollY == y ? kanaRail.selected : null;
    DrawerViewport<ComponentName> viewport = new DrawerViewport<>(y, height, selectedSection);
    // In the landscape track list, keep the top surviving component even if a name
    // change moved it to a different kana track. Portrait keeps its prior policy.
    boolean followComponent = festivalDrawerWindow(getResources().getConfiguration());
    Map<ComponentName, AppEntry> updated = new HashMap<>();
    if (!followComponent) for (AppEntry app : apps) updated.put(app.component, app);
    visitDrawerTiles(body, y, y + height, (old, top, bottom) -> {
      AppEntry replacement = updated.get(old.component);
      if (followComponent || replacement != null && old.label.equals(replacement.label)
          && old.customReading.equals(replacement.customReading)
          && old.displayReading.equals(replacement.displayReading)
          && old.katakanaGlyph.equals(replacement.katakanaGlyph))
        viewport.addUnchangedRow(old.component, top, bottom);
      return true;
    });
    return viewport;
  }

  private void restoreDrawerViewport(ScrollView current, LinearLayout drawer,
      DrawerViewport<ComponentName> viewport) {
    int interaction = drawerInteraction;
    ViewTreeObserver observer = current.getViewTreeObserver();
    observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override public boolean onPreDraw() {
        ViewTreeObserver registered = observer.isAlive() ? observer : current.getViewTreeObserver();
        registered.removeOnPreDrawListener(this);
        if (scroll == current && body == drawer && active && page.equals("apps") && !expanding
            && drawerInteraction == interaction && current.getScrollY() == 0) {
          current.scrollTo(0, viewport.restoredScrollY(component -> drawerRowTop(drawer, component)));
          View heading = kanaAnchors.get(viewport.railSelection);
          int y = current.getScrollY();
          if (kanaRail != null && heading != null && heading.getBottom() > y
              && heading.getTop() < y + current.getHeight()) {
            kanaRail.requestedScrollY = y;
            kanaRail.highlight(viewport.railSelection);
          }
        }
        return true;
      }
    });
  }

  private int drawerRowTop(LinearLayout drawer, ComponentName component) {
    int[] matched = {-1};
    visitDrawerTiles(drawer, Integer.MIN_VALUE, Integer.MAX_VALUE, (app, top, bottom) -> {
      if (!component.equals(app.component)) return true;
      matched[0] = top;
      return false;
    });
    return matched[0];
  }

  private interface DrawerTileVisitor {
    boolean visit(AppEntry app, int top, int bottom);
  }

  private void visitDrawerTiles(LinearLayout drawer, int start, int end, DrawerTileVisitor visitor) {
    for (int i = 0; i < drawer.getChildCount(); i++) {
      View group = drawer.getChildAt(i);
      if (!(group instanceof DrawerRows) || group.getBottom() <= start || group.getTop() >= end)
        continue;
      DrawerRows rows = (DrawerRows) group;
      int top = group.getTop();
      for (int j = 0; j < rows.getChildCount(); j++) {
        View row = rows.getChildAt(j);
        if (top + row.getBottom() <= start || top + row.getTop() >= end) continue;
        if (!visitDrawerTile(row, top, visitor)) return;
      }
    }
  }

  private boolean visitDrawerTile(View tile, int parentTop, DrawerTileVisitor visitor) {
    int top = parentTop + tile.getTop();
    if (tile instanceof DrawerPair) {
      DrawerPair pair = (DrawerPair) tile;
      for (int j = 0; j < pair.getChildCount(); j++)
        if (!visitDrawerTile(pair.getChildAt(j), top, visitor)) return false;
      return true;
    }
    Object tag = tile.getTag();
    return !(tag instanceof AppEntry)
        || visitor.visit((AppEntry) tag, top, parentTop + tile.getBottom());
  }

  private final class DrawerPair extends LinearLayout {
    DrawerPair() {
      super(MainActivity.this);
      setOrientation(HORIZONTAL);
      setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
      setGravity(Gravity.CENTER_VERTICAL);
      setBaselineAligned(false);
    }

    LinearLayout.LayoutParams cellBounds() {
      LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(0, dp(52), 1f);
      if (getChildCount() != 0) bounds.setMarginStart(dp(10));
      return bounds;
    }
  }

  private int drawerHorizontalInsetsDp() {
    WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
    if (insets == null) return 0;
    int left = insets.getStableInsetLeft(), right = insets.getStableInsetRight();
    if (Build.VERSION.SDK_INT >= 30) {
      android.graphics.Insets navigation = insets.getInsets(WindowInsets.Type.navigationBars());
      left = Math.max(left, navigation.left);
      right = Math.max(right, navigation.right);
    }
    DisplayCutout cutout = insets.getDisplayCutout();
    if (cutout != null) {
      left = Math.max(left, cutout.getSafeInsetLeft());
      right = Math.max(right, cutout.getSafeInsetRight());
    }
    return (int) Math.ceil((left + right) / getResources().getDisplayMetrics().density);
  }

  private final class DrawerRows extends LinearLayout {
    DrawerRows() {
      super(MainActivity.this);
      setOrientation(VERTICAL);
    }
  }

  private void showIndexedApps(boolean pickingShortcuts) {
    if (!appsLoaded) {
      body.addView(glossText("アプリを読み込んでいます…", "アプリをよみこんでいます", "Loading apps…", 15, muted), lp(-1, 48));
      if (kanaRail != null) kanaRail.populate();
      return;
    }
    if (apps.isEmpty()) {
      body.addView(glossText("アプリが見つかりません。", "アプリがみつかりません",
          "No apps were found.", 16, muted), lp(-1, 56));
      if (kanaRail != null) kanaRail.populate();
      return;
    }

    Set<String> pinned = pickingShortcuts ? favorites() : null;
    Configuration config = getResources().getConfiguration();
    boolean compactFestival = !pickingShortcuts && festivalLandscapeDrawer(config);
    boolean festival = compactFestival || (!pickingShortcuts
        && config.orientation == Configuration.ORIENTATION_PORTRAIT);
    boolean paired = compactFestival && DrawerRowStyle.canPairInLandscape(
        config.screenWidthDp, drawerHorizontalInsetsDp(), config.fontScale);
    String language = get("language", "ruby");
    DrawerRowStyle style = new DrawerRowStyle(language, motion(), config.fontScale);
    boolean english = EnglishGuide.MODE.equals(language);
    DrawerFacePool<Drawable> iconFaces = new DrawerFacePool<>(this::createDrawerIconFace);
    int dividerColor = oledBlack ? NightPalette.oledDivider(edge) : blend(edge, bg, .55f);
    int dividerHeight = dp(1);
    for (int bucket = 0; bucket < AppDrawerIndex.SECTION_ORDER.size(); bucket++) {
      String key = AppDrawerIndex.SECTION_ORDER.get(bucket);
      int start = drawerApps.start(bucket), end = drawerApps.end(bucket);
      if (start == end && !key.equals("★")) continue;
      View section = kanaHeading(key, false, festival, compactFestival);
      kanaAnchors.put(key, section);
      if (start == end) {
        TextView empty = glossText("システムアプリが見つかりません", "システムアプリがみつかりません", "No system apps found.", 13, muted);
        empty.setPadding(dp(8), 0, dp(2), 0);
        body.addView(empty, lp(-1, 38));
      } else {
        LinearLayout rows = new DrawerRows();
        // Keep the same trailing rule and row heights without a decorative View for every app.
        // The section headings remain direct children of the scroll body for the kana rail.
        int rule = festival ? blend(dividerColor, festivalDrawerTint(key), .22f) : dividerColor;
        rows.setDividerDrawable(new android.graphics.drawable.ColorDrawable(rule) {
          @Override public int getIntrinsicHeight() { return dividerHeight; }
        });
        rows.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE | LinearLayout.SHOW_DIVIDER_END);
        if (paired) {
          for (int i = start; i < end;) {
            DrawerPair pair = new DrawerPair();
            AppEntry left = apps.get(drawerApps.catalogIndex(i++));
            drawerEntry(pair, left, pinned, style, english, iconFaces);
            if (i < end) {
              AppEntry right = apps.get(drawerApps.catalogIndex(i++));
              drawerEntry(pair, right, pinned, style, english, iconFaces);
            } else {
              Space spacer = new Space(this);
              spacer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
              pair.addView(spacer, pair.cellBounds());
            }
            rows.addView(pair, lp(-1, -2));
          }
        } else for (int i = start; i < end; i++) {
          AppEntry app = apps.get(drawerApps.catalogIndex(i));
          drawerEntry(rows, app, pinned, style, english, iconFaces);
        }
        body.addView(rows, lp(-1, -2));
      }
      gap(body, compactFestival ? 7 : 11);
    }
    bindKanaRail();
  }

  private void bindKanaRail() {
    KanaRail rail = kanaRail;
    if (rail == null || scroll == null) return;
    rail.populate();
    scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
      if (v != scroll || kanaRail != rail || rail.dragging || kanaAnchors.isEmpty()) return;
      if (rail.requestedScrollY >= 0) {
        if (KanaJump.isApproachingOrAt(y, oldY, rail.requestedScrollY)) return;
        rail.requestedScrollY = -1; // Free scrolling moved away from the rail's destination.
      }
      String visible = kanaAnchors.keySet().iterator().next();
      for (Map.Entry<String, View> anchor : kanaAnchors.entrySet()) {
        if (anchor.getValue().getTop() > y + dp(31)) break;
        visible = anchor.getKey();
      }
      rail.highlight(visible);
    });
  }

  private View kanaHeading(String key, boolean words) {
    return kanaHeading(key, words, false, false);
  }

  private View kanaHeading(String key, boolean words, boolean festival, boolean compact) {
    boolean isSystem = key.equals("★");
    LinearLayout line = row();
    int ink = accent;
    if (festival) {
      int tone = festivalDrawerTint(key);
      int fill = oledBlack ? Color.BLACK : lightNavigation
          ? blend(0xfffff0da, tone, .13f) : blend(0xff1d2829, tone, .22f);
      ink = lightNavigation ? 0xff252422 : 0xfff9efdc;
      line.setBackground(festivalDrawerPlate(fill, tone, 5));
      View marker = new View(this);
      marker.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      marker.setBackgroundColor(tone);
      line.addView(marker, lp(4, 13));
      gap(line, 7);
    } else if (!oledBlack) {
      line.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
          new int[] {blend(well, accent, .09f), 0x00000000}));
    }
    line.setPadding(dp(10), 0, dp(8), 0);
    TextView title = text(isSystem ? "★  システム" : key, isSystem ? 15 : 17, ink);
    if (uiTypeface == null)
      title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    title.setAccessibilityHeading(true);
    setExamine(title, v -> { explainKanaIndex(title, key, words); return true; });
    boolean grow = festival && getResources().getConfiguration().fontScale >= 1.25f;
    line.addView(title, new LinearLayout.LayoutParams(0, grow ? -2 : -1, 1f));
    int height = compact ? 29 : 35;
    if (grow) line.setMinimumHeight(dp(height));
    body.addView(line, lp(-1, grow ? -2 : height));
    return line;
  }

  private void explainKanaIndex(View anchor, String key, boolean words) {
    sound("open");
    if (key.equals("★")) definition(anchor, "システム", "", "System apps", null);
    else if (key.equals("その他"))
      definition(anchor, "その他", "そのほか", words ? "Other saved words" : "Other apps", null);
    else definition(anchor, key + "行", key + "ぎょう",
        (words ? "Saved words" : "Apps") + " indexed in the “" + key + "” kana group.", null);
  }

  // ScrollView eagerly builds every row. Install one shared listener instead of allocating
  // full Animator graphs for all installed apps, and leave native click/hold handling intact.
  private final View.OnTouchListener drawerPressMotion = (view, event) -> {
    int action = event.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN && motion()) {
      view.animate().cancel();
      view.animate().scaleX(.98f).scaleY(.95f).translationY(dp(1)).setDuration(65).start();
    } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
      view.animate().cancel();
      if (motion()) {
        view.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(145).start();
      } else {
        view.setScaleX(1f);
        view.setScaleY(1f);
        view.setTranslationY(0f);
      }
    }
    return false;
  };

  private final View.OnTouchListener drawerExamineTouch =
      (view, event) -> examineTouch.onTouch(view, event, drawerPressMotion);

  private void pressDrawerRow(View view, Runnable action, String cue, boolean animate) {
    view.setFocusable(true);
    view.setSoundEffectsEnabled(false);
    view.setHapticFeedbackEnabled(false);
    view.setOnClickListener(v -> performWithFeedback(cue, action));
    if (animate) {
      view.setTag(R.id.examine_touch_custom, true);
      view.setOnTouchListener(drawerExamineTouch);
    }
  }

  private void drawerEntry(LinearLayout rows, AppEntry app, Set<String> pinned,
      DrawerRowStyle style, boolean english, DrawerFacePool<Drawable> iconFaces) {
    String reading = appReading(app);
    LinearLayout line = row();
    line.setPadding(dp(6), 0, dp(7), 0);
    int color = appColor(app);
    View glyph = iconKey(app.drawerGlyph, color, 25);
    glyph.setBackground(new SharedDrawerIconFace(iconFaces.get(color)));
    setAppKeyInk(glyph, appKeyColors(color).ink);
    glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    line.addView(glyph, lp(39, 39));
    TextView display = text(style.label(app.label, reading), 16, fg);
    display.setSingleLine();
    display.setEllipsize(TextUtils.TruncateAt.END);
    View title = display;
    String englishName = english ? app.drawerEnglishGuide : "";
    if (!englishName.isEmpty() || style.showReading(app.label, reading)) {
      LinearLayout name = col();
      name.setGravity(Gravity.CENTER_VERTICAL);
      TextView phonetic = englishName.isEmpty() ? readingGuide(reading, 10, muted)
          : fitText(englishName, 10, 9, 1, muted);
      phonetic.setSingleLine();
      phonetic.setEllipsize(TextUtils.TruncateAt.END);
      if (style.growForText) phonetic.setMinHeight(dp(15));
      name.addView(phonetic, lp(-1, style.growForText ? -2 : 15));
      name.addView(display, lp(-1, -2));
      title = name;
    }
    LinearLayout.LayoutParams nameBounds = new LinearLayout.LayoutParams(0,
        style.growForText ? -2 : -1, 1f);
    nameBounds.setMarginStart(dp(11));
    line.addView(title, nameBounds);
    if (pinned != null) {
      LinearLayout.LayoutParams pinBounds = lp(71, 48);
      pinBounds.setMarginStart(dp(6));
      line.addView(drawerPinButton(app, pinned, style.animate), pinBounds);
    } else if (editing) {
      TextView mark = text("›", 20, accent);
      mark.setGravity(Gravity.CENTER);
      line.addView(mark, lp(20, -1));
    }
    String spokenGuide = english ? englishName : reading;
    line.setContentDescription(spokenGuide.isEmpty() || spokenGuide.equals(app.label)
        ? app.label : app.label + " · " + spokenGuide);
    if (pinned == null) {
      pressDrawerRow(line, () -> {
        if (editing) editApp(app);
        else launch(app, glyph);
      }, "select", style.animate);
    }
    setExamine(line, v -> { appTitleHelp(line, app); return true; });
    line.setAccessibilityDelegate(ENGLISH_APP_NAME_ACTION);
    line.setTag(app);
    if (style.growForText) line.setMinimumHeight(dp(52));
    rows.addView(line, rows instanceof DrawerPair ? ((DrawerPair) rows).cellBounds()
        : lp(-1, style.growForText ? -2 : 52));
  }

  private TextView drawerPinButton(AppEntry app, Set<String> pinned, boolean animate) {
    String id = app.component.flattenToString();
    TextView button = fitText("", 14, 10, 1, fg);
    button.setGravity(Gravity.CENTER);
    button.setPadding(dp(5), 0, dp(5), 0);
    pressDrawerRow(button, () -> {
      boolean adding = !pinned.contains(id);
      if (!setPinned(app, adding)) return;
      if (adding) pinned.add(id);
      else pinned.remove(id);
      updateDrawerPinButton(button, app, adding);
    }, "", animate);
    updateDrawerPinButton(button, app, pinned.contains(id));
    return button;
  }

  private void updateDrawerPinButton(TextView button, AppEntry app, boolean pinned) {
    String title = pinned ? "外す" : "追加";
    String reading = pinned ? "はずす" : "ついか";
    button.setText((pinned ? "− " : "+ ") + show(title, reading));
    button.setBackground(utilityPlate(!pinned));
    button.setSelected(pinned);
    button.setContentDescription(app.label + (pinned ? " · Remove from Home" : " · Add to Home"));
    explainLabel(button, title, reading, pinned
        ? "Remove the shortcut from Home. The app stays installed."
        : "Add a shortcut to this app on Home.");
    button.setAccessibilityDelegate(ENGLISH_MEANING_ACTION);
  }

  private void jumpKanaSection(String key, boolean smooth) {
    if (horizontalAppSelector != null) {
      horizontalAppSelector.selectSection(key);
      return;
    }
    View anchor = kanaAnchors.get(key);
    if (anchor == null || kanaRail == null || scroll == null) return;
    kanaRail.highlight(key);
    int viewport = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
    int content = scroll.getChildCount() == 0 ? 0 : scroll.getChildAt(0).getHeight();
    int target = KanaJump.clamp(key.equals("★") ? 0 : anchor.getTop() - dp(4), content, viewport);
    kanaRail.requestedScrollY = target;
    if (smooth && motion()) scroll.smoothScrollTo(0, target);
    else scroll.scrollTo(0, target);
  }

  private final class KanaRail extends LinearLayout {
    final Map<String, TextView> letters = new LinkedHashMap<>();
    final boolean words;
    private final AppRailSelection<TextView> appSelection;
    private Drawable appSelectionPlate;
    String selected = "", dragKey = "", holdKey = "";
    int requestedScrollY = -1;
    boolean dragging, moved, held;
    private boolean previewBlocked, previewScrubbed;
    private ViewGroup previewHost;
    private KanaScrubBubble preview;
    float startX, startY;
    final int touchSlop = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
    final Runnable hold;
    final boolean shapedPortraitDrawer;

    KanaRail(boolean words) {
      super(MainActivity.this);
      this.words = words;
      shapedPortraitDrawer = !words && page.equals("apps")
          && getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
      appSelection = words ? null : new AppRailSelection<>(this::paintAppSelection);
      hold = () -> {
        TextView anchor = letters.get(holdKey);
        if (dragging && !moved && anchor != null && isAttachedToWindow()) {
          held = true;
          explainKanaIndex(anchor, holdKey, words);
        }
      };
      setOrientation(LinearLayout.VERTICAL);
      setPadding(dp(3), dp(5), dp(3), dp(5));
      // Only the portrait Apps index gets the softly shaped Niagara-style track.
      // Its hit box and row centers remain the same for kana scrubbing.
      setBackground(menuOutline(shapedPortraitDrawer
          ? recessShell(dp(15), dp(1), well, bg, insetRim())
          : menuShell(dp(5), dp(1), well, bg, insetRim()), false));
    }

    void populate() {
      hidePreview();
      removeAllViews();
      letters.clear();
      if (appSelection != null) {
        appSelection.clearDetached();
        appSelectionPlate = null;
      }
      selected = "";
      requestedScrollY = -1;
      boolean festival = !words && festivalLandscapeDrawer(getResources().getConfiguration());
      for (String key : words ? SavedWordIndex.SECTIONS : AppDrawerIndex.SECTION_ORDER) {
        if (key.equals("その他") && !kanaAnchors.containsKey(key)) continue;
        boolean available = kanaAnchors.containsKey(key);
        String mark = key.equals("その他") ? "他" : key;
        TextView label = festival ? fitText(mark, key.equals("★") ? 19 : 14, 8, 1, muted)
            : text(mark, key.equals("★") ? 19 : 14, muted);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine();
        label.setEnabled(available);
        label.setTag(key);
        if (appSelection != null) label.setTextColor(inactiveAppRailInk(label));
        label.setContentDescription(key.equals("★") ? "★ システム · System apps index" :
            key + (words ? " · Saved Words kana index" : " · Kana index"));
        label.setSoundEffectsEnabled(false);
        label.setOnClickListener(v -> {
          sound("navigate");
          jumpKanaSection(key, true);
        });
        label.setOnLongClickListener(v -> { explainKanaIndex(label, key, words); return true; });
        letters.put(key, label);
        addView(label, new LinearLayout.LayoutParams(-1, 0, 1));
      }
      if (!kanaAnchors.isEmpty()) highlight(kanaAnchors.keySet().iterator().next());
    }

    private int inactiveAppRailInk(TextView label) {
      if (!label.isEnabled()) return blend(muted, bg, .48f);
      return "★".equals(label.getTag()) ? accent : fg;
    }

    private ConsoleShellDrawable kanaCellPlate() {
      if (oledBlack) return kanaCellFace(dp(1.65f), bg, bg, accent);
      if (!lightNavigation)
        return kanaCellFace(dp(1.25f), blend(hi, accent, .12f), lo, blend(edge, accent, .65f));
      return kanaCellFace(dp(1), well, bg, blend(edge, accent, .2f));
    }

    private ConsoleShellDrawable kanaCellFace(float bevel, int top, int bottom, int rim) {
      return shapedPortraitDrawer ? bowedShell(dp(7), bevel, top, bottom, rim)
          : menuShell(dp(4), bevel, top, bottom, rim);
    }

    private void paintAppSelection(TextView label, boolean current) {
      label.setSelected(current);
      label.setTextColor(current ? accent : inactiveAppRailInk(label));
      if (current && appSelectionPlate == null) appSelectionPlate = kanaCellPlate();
      // The previous cell is cleared before the next is selected, so this drawable has one host.
      label.setBackground(current ? appSelectionPlate : null);
    }

    void highlight(String key) {
      if (key.equals(selected)) return;
      selected = key;
      if (appSelection != null) {
        TextView label = letters.get(key);
        appSelection.select(label != null && label.isEnabled() ? label : null);
        return;
      }
      for (Map.Entry<String, TextView> item : letters.entrySet()) {
        TextView label = item.getValue();
        boolean current = item.getKey().equals(key) && label.isEnabled();
        label.setSelected(current);
        label.setTextColor(!label.isEnabled() ? blend(muted, bg, .48f) :
            current || item.getKey().equals("★") ? accent : fg);
        label.setBackground(current ? kanaCellPlate() : null);
      }
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
      android.view.accessibility.AccessibilityManager manager =
          getSystemService(android.view.accessibility.AccessibilityManager.class);
      return manager == null || !manager.isTouchExplorationEnabled();
    }

    private String nearest(float y, boolean availableOnly) {
      String key = "";
      float distance = Float.MAX_VALUE;
      for (Map.Entry<String, TextView> item : letters.entrySet()) {
        TextView label = item.getValue();
        if (availableOnly && !label.isEnabled()) continue;
        float delta = Math.abs(y - (label.getTop() + label.getBottom()) / 2f);
        if (delta < distance) {
          distance = delta;
          key = item.getKey();
        }
      }
      return key;
    }

    private void selectRail(float y) {
      String match = nearest(y, true);
      if (!match.isEmpty() && !match.equals(dragKey)) {
        if (dragKey.isEmpty()) sound("navigate");
        dragKey = match;
        jumpKanaSection(match, false);
      }
    }

    private void showPreview(float y) {
      if (previewBlocked || !isAttachedToWindow() || !(getParent() instanceof ViewGroup)) return;
      TextView letter = letters.get(dragKey);
      if (letter == null) return;
      ViewGroup host = (ViewGroup) getParent();
      int width = dp(46), height = dp(44);
      if (host.getWidth() < width || host.getHeight() < height) return;
      if (preview == null || host != previewHost) {
        hidePreview();
        previewHost = host;
        Drawable face = menuOutline(
            menuShell(dp(6), dp(1), oledBlack ? well : hi, oledBlack ? bg : lo, accent), true);
        preview = new KanaScrubBubble(face, fg, uiTypeface, width, height,
            Math.min(dp(30), letter.getTextSize() * 1.55f));
        previewHost.getOverlay().add(preview);
      }
      int left = KanaPreviewPosition.left(getLeft(), getRight(), host.getWidth(), width, dp(8), dp(4));
      int top = KanaPreviewPosition.top(getTop() + Math.round(y), host.getHeight(), height, dp(8), dp(4));
      preview.place(letter.getText().toString(), left, top);
    }

    private void hidePreview() {
      if (previewHost != null && preview != null) previewHost.getOverlay().remove(preview);
      previewHost = null;
      preview = null;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
      int action = event.getActionMasked();
      if (action == MotionEvent.ACTION_DOWN) {
        removeCallbacks(hold);
        hidePreview();
        previewBlocked = previewScrubbed = false;
        dragging = true;
        moved = held = false;
        dragKey = "";
        startX = event.getX();
        startY = event.getY();
        holdKey = nearest(startY, false);
        getParent().requestDisallowInterceptTouchEvent(true);
        postDelayed(hold, ExamineHoldTiming.delay(ViewConfiguration.getLongPressTimeout()));
      } else if (action == MotionEvent.ACTION_MOVE && !held && !previewBlocked) {
        float dx = event.getX() - startX, dy = event.getY() - startY;
        if (moved || dx * dx + dy * dy > touchSlop * touchSlop) {
          moved = true;
          removeCallbacks(hold);
          selectRail(event.getY());
          previewScrubbed |= Math.abs(dy) > touchSlop;
          if (previewScrubbed && event.getPointerCount() == 1) showPreview(event.getY());
        }
      } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
        removeCallbacks(hold);
        moved = true;
        previewBlocked = true;
        hidePreview();
      } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
        removeCallbacks(hold);
        hidePreview();
        // A drag can reach a different group in its final touch sample.
        if (action == MotionEvent.ACTION_UP && dragging && !held && !previewBlocked
            && event.getPointerCount() == 1) selectRail(event.getY());
        dragging = false;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
      }
      return true;
    }

    @Override protected void onDetachedFromWindow() {
      removeCallbacks(hold);
      hidePreview();
      super.onDetachedFromWindow();
    }
  }

  /** Drawn on the sheet overlay, with no touch handling, layout, or accessibility node. */
  private static final class KanaScrubBubble extends Drawable {
    private final Drawable face;
    private final android.graphics.Paint ink = new android.graphics.Paint(
        android.graphics.Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Rect glyphBounds = new android.graphics.Rect();
    private final int width, height;
    private float baseline;
    private String glyph = "";

    KanaScrubBubble(Drawable face, int color, Typeface typeface, int width, int height, float textPx) {
      this.face = face;
      this.width = width;
      this.height = height;
      face.setBounds(0, 0, width, height);
      ink.setColor(color);
      ink.setTypeface(typeface != null ? typeface : Typeface.DEFAULT_BOLD);
      ink.setTextLocale(Locale.JAPANESE);
      ink.setTextSize(textPx);
      ink.setTextAlign(android.graphics.Paint.Align.CENTER);
    }

    void place(String next, int x, int y) {
      boolean changed = !glyph.equals(next);
      if (changed) {
        glyph = next;
        ink.getTextBounds(glyph, 0, glyph.length(), glyphBounds);
        baseline = (height - glyphBounds.top - glyphBounds.bottom) / 2f;
      }
      android.graphics.Rect old = getBounds();
      if (changed || old.left != x || old.top != y || old.isEmpty()) {
        setBounds(x, y, x + width, y + height);
        invalidateSelf();
      }
    }

    @Override public void draw(android.graphics.Canvas canvas) {
      int save = canvas.save();
      canvas.translate(getBounds().left, getBounds().top);
      face.draw(canvas);
      canvas.drawText(glyph, width / 2f, baseline, ink);
      canvas.restoreToCount(save);
    }

    @Override public void setAlpha(int alpha) { face.setAlpha(alpha); ink.setAlpha(alpha); }
    @Override public void setColorFilter(android.graphics.ColorFilter filter) {
      face.setColorFilter(filter);
      ink.setColorFilter(filter);
    }
    @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
  }

  private void editApp(AppEntry a) {
    LinearLayout form = col();
    form.setPadding(dp(16), dp(8), dp(16), dp(8));
    EditText name = new EditText(this), glyph = new EditText(this), reading = new EditText(this);
    String originalReading = AppEditDefaults.reading(a.originalName);
    boolean[] resetName = {false};
    boolean[] resetReading = {false};
    AppReadingEdit[] validatedReading = new AppReadingEdit[1];
    name.setText(a.label);
    name.setSingleLine();
    glyph.setText(a.iconOverride);
    glyph.setHint(a.glyph);
    reading.setSingleLine();
    reading.setText(a.customReading);
    glyph.setSingleLine();
    form.addView(glossText("名前", "なまえ", "App name", 14, fg));
    form.addView(name);
    addOriginalAppField(form, "元の名前", "もとのなまえ", "Original launcher name",
        a.originalName, a.kana.equals(a.originalName) ? "" : a.kana,
        "名前を戻す", "なまえをもどす", "Reset only the name when you save.", () -> {
          resetName[0] = true;
          name.setText(a.originalName);
        });
    gap(form, 8);
    form.addView(glossText("読み方（カタカナ）", "よみかた（カタカナ）", "Reading in katakana", 14, fg));
    form.addView(reading);
    TextView readingError = text("", 13, fg);
    readingError.setVisibility(View.GONE);
    readingError.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    readingError.setAccessibilityDelegate(ENGLISH_MEANING_ACTION);
    form.addView(readingError, lp(-1, -2));
    reading.addTextChangedListener(new TextWatcher() {
      @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
      @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
        readingError.setVisibility(View.GONE);
      }
      @Override public void afterTextChanged(Editable e) {}
    });
    addOriginalAppField(form, "元の読み方", "もとのよみかた", "Original launcher reading",
        originalReading.isEmpty() ? "登録なし" : originalReading,
        originalReading.isEmpty() ? "No established reading." : "",
        "読み方を戻す", "よみかたをもどす", "Clear only the custom reading when you save.",
        () -> {
          resetReading[0] = true;
          reading.setText("");
          readingError.setVisibility(View.GONE);
        });
    gap(form, 8);
    form.addView(glossText("ホームのアイコン（空欄なら自動）", "ホームのアイコン（くうらんならじどう）", "Home icon. Leave blank to choose automatically.", 14, fg));
    form.addView(glyph);
    String id = a.component.flattenToString();
    boolean initiallyPinned = favorites().contains(id);
    CheckBox favorite = new CheckBox(this);
    favorite.setText("ホームに表示");
    explainLabel(favorite, "ホームに表示", "ホームにひょうじ", "Show on Home");
    favorite.setChecked(initiallyPinned);
    form.addView(favorite);
    ScrollView editor = new ScrollView(this);
    editor.addView(form);
    editor.setFocusableInTouchMode(true);
    editor.requestFocus();
    showConsole(dialogBuilder()
        .setView(editor)
        .setNegativeButton("戻る", null)
        .validatePositiveButton(() -> {
          AppReadingEdit result = AppReadingEdit.evaluate(
              a.customReading, reading.getText().toString(), resetReading[0]);
          if (result.decision == AppReadingEdit.Decision.INVALID) {
            showAppReadingError(reading, readingError, "読み方はかなで入力してください。",
                "よみかたはかなでにゅうりょくしてください。",
                "Use kana for the entire reading. Letters, digits, and misplaced marks are not allowed.");
            return false;
          }
          if (result.decision == AppReadingEdit.Decision.RESET_REQUIRED) {
            showAppReadingError(reading, readingError, "空にするには「読み方を戻す」を押してください。",
                "からにするには「よみかたをもどす」をおしてください。",
                "To clear the saved reading, tap Reset reading and then Save.");
            return false;
          }
          validatedReading[0] = result;
          return true;
        })
        .setPositiveButton(
            "保存",
            (d, w) -> {
              String n = name.getText().toString().trim(), g = glyph.getText().toString().trim();
              SharedPreferences.Editor edits = prefs.edit();
              if (AppEditDefaults.shouldWriteName(a.label, n, resetName[0])) {
                String override = AppEditDefaults.nameOverride(a.originalName, n);
                if (override == null) edits.remove("name:" + id);
                else edits.putString("name:" + id, override);
              }
              if (g.isEmpty()) edits.remove("glyph:" + id);
              else edits.putString("glyph:" + id, g.substring(0, g.offsetByCodePoints(0, 1)));
              AppReadingEdit result = validatedReading[0];
              if (result.decision == AppReadingEdit.Decision.CLEAR) edits.remove("reading:" + id);
              else if (result.decision == AppReadingEdit.Decision.SET)
                edits.putString("reading:" + id, result.reading);
              boolean requestedPin = favorite.isChecked();
              if (requestedPin != initiallyPinned) {
                Set<String> fs = favorites();
                boolean currentlyPinned = fs.contains(id);
                if (HomePinPolicy.shouldWriteEdit(initiallyPinned, requestedPin, currentlyPinned)) {
                  String title = n.isEmpty() ? a.label : n;
                  handleShortcutPinChange(id, title, currentlyPinned, requestedPin);
                  saveCurrentShortcutSlots(edits, id, title);
                  if (requestedPin) fs.add(id);
                  else fs.remove(id);
                  edits.putStringSet("favorites", fs);
                }
              }
              edits.apply();
              reloadApps(false);
              if (!page.equals("apps") || expanding) render();
              sound("complete");
            }), "編集");
  }

  private void showAppReadingError(EditText field, TextView error, String japanese,
      String reading, String english) {
    error.setText(show(japanese, reading));
    explainLabel(error, japanese, reading, english);
    error.setVisibility(View.VISIBLE);
    field.requestFocus();
    error.post(() -> {
      if (error.isShown())
        error.requestRectangleOnScreen(new android.graphics.Rect(0, 0, error.getWidth(), error.getHeight()));
    });
  }

  private void addOriginalAppField(LinearLayout form, String title, String titleReading,
      String meaning, String value, String valueMeaning, String reset, String resetReading,
      String resetMeaning, Runnable action) {
    LinearLayout controls = row();
    LinearLayout reference = col();
    reference.setGravity(Gravity.CENTER_VERTICAL);
    reference.addView(glossText(title, titleReading, meaning, 12, muted), lp(-1, -2));
    TextView current = valueMeaning.isEmpty() ? text(value, 14, fg)
        : glossText(value, value.equals("登録なし") ? "とうろくなし" : "", valueMeaning, 14, fg);
    if (!valueMeaning.isEmpty()) current.setAccessibilityDelegate(ENGLISH_MEANING_ACTION);
    reference.addView(current, lp(-1, -2));
    controls.addView(reference, new LinearLayout.LayoutParams(0, -2, 1));
    gap(controls, 8);
    controls.addView(inspectableMenuButton(reset, resetReading, resetMeaning, action), lp(-2, -2));
    form.addView(controls, lp(-1, -2));
  }

  private boolean drawsFullWidthDock() {
    return !expanding && MainPageSwipe.isMainPage(page) && landscapeSectionNavigation();
  }

  private LinearLayout mainRoot() {
    if (!drawsFullWidthDock()) return col();
    LinearLayout full = new LinearLayout(this) {
      final Drawable dockSkin = dockSkin();

      @Override protected void dispatchDraw(android.graphics.Canvas canvas) {
        LinearLayout panel = dock;
        if (panel != null && panel.getParent() == this && panel.getVisibility() == View.VISIBLE
            && panel.getHeight() > 0) {
          // Paint through the side notch strip; only the children obey the safe insets.
          dockSkin.setBounds(0, panel.getTop(), getWidth(), getHeight());
          dockSkin.draw(canvas);
        }
        super.dispatchDraw(canvas);
      }
    };
    full.setOrientation(LinearLayout.VERTICAL);
    return full;
  }

  private Drawable dockSkin() {
    if (oledBlack) {
      android.graphics.drawable.LayerDrawable divider = new android.graphics.drawable.LayerDrawable(
          new Drawable[] {new android.graphics.drawable.ColorDrawable(Color.BLACK),
              new android.graphics.drawable.ColorDrawable(NightPalette.oledDivider(edge))});
      divider.setLayerGravity(1, Gravity.TOP | Gravity.FILL_HORIZONTAL);
      divider.setLayerHeight(1, dp(1));
      return divider;
    }
    return surface(true, 0);
  }

  private void buildDock() {
    dock = col();
    if (!drawsFullWidthDock()) dock.setBackground(dockSkin());
    final boolean centeredLandscapeMedia = !expanding && landscapeSectionNavigation()
        && getResources().getConfiguration().screenWidthDp >= 560;
    final boolean wideDock = shortWideWindow() || centeredLandscapeMedia;
    // Preserve 48dp controls while giving short landscape viewports more rows.
    boolean portraitDock = !landscapeSectionNavigation();
    dock.setPadding(dp(12), dp(centeredLandscapeMedia ? 2 : portraitDock ? 4 : 6),
        dp(12), dp(centeredLandscapeMedia ? 2 : portraitDock ? 5 : 8));
    root.addView(dock, lp(-1, -2));
    LinearLayout playbackStack = dock;
    LinearLayout dockColumns = null;
    if (wideDock) {
      dockColumns = row();
      dockColumns.setGravity(Gravity.CENTER_VERTICAL);
      dockColumns.setBaselineAligned(false);
      dock.addView(dockColumns, lp(-1, -2));
      playbackStack = col();
      dockColumns.addView(playbackStack,
          new LinearLayout.LayoutParams(0, -2, centeredLandscapeMedia ? 1.55f : 1.25f));
      gap(dockColumns, 8);
    }
    LinearLayout media = mediaBar = row();
    if (centeredLandscapeMedia) media.setMinimumHeight(dp(54));
    media.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    media.setOnClickListener(v -> openPlayingApp());
    media.setSoundEffectsEnabled(false);
    FrameLayout album = mediaAlbum = new FrameLayout(this);
    album.setBackground(bowedShell(dp(11), dp(1), well, bg, edge));
    album.setClipToOutline(true);
    mediaGlyph = text("音", 24, accent);
    mediaGlyph.setGravity(Gravity.CENTER);
    album.addView(mediaGlyph, new FrameLayout.LayoutParams(-1, -1));
    mediaArt = new ImageView(this);
    mediaArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
    album.addView(mediaArt, new FrameLayout.LayoutParams(-1, -1));
    int artworkSize = contentWidth() < 345 ? 38 : 44;
    media.addView(album, lp(artworkSize, 48));
    press(album, this::openPlayingApp, "", null, null, null);
    gap(media, 9);
    mediaText = col();
    mediaTitle = text(MediaDockStatus.CHECKING.japanese, 13, fg);
    mediaTitle.setSingleLine();
    mediaTitle.setEllipsize(TextUtils.TruncateAt.END);
    mediaSub = text("音楽・ポッドキャスト", 11, readableSecondary(muted, hi, lo));
    mediaSub.setSingleLine();
    mediaSub.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout titleRow = row();
    titleRow.addView(mediaTitle, new LinearLayout.LayoutParams(0, -2, 1f));
    mediaEqualizer = new MiniEqualizer(this, accent, pixelStyle());
    LinearLayout.LayoutParams meterSize = lp(14, 12);
    meterSize.setMarginStart(dp(4));
    titleRow.addView(mediaEqualizer, meterSize);
    mediaText.addView(titleRow, lp(-1, -2));
    gap(mediaText, centeredLandscapeMedia ? 1 : 4);
    mediaText.addView(mediaSub, lp(-1, -2));
    // In landscape keep the progress track under the title/artist instead of
    // making the whole artwork and transport row sit above the centerline.
    LinearLayout mediaDetails = centeredLandscapeMedia ? col() : null;
    if (mediaDetails != null) {
      mediaDetails.addView(mediaText, lp(-1, -2));
      media.addView(mediaDetails, new LinearLayout.LayoutParams(0, -2, 1));
    } else media.addView(mediaText, new LinearLayout.LayoutParams(0, -2, 1));
    press(mediaText, this::openPlayingApp, "", null, null, null);
    prevButton = transport(R.drawable.ic_media_previous, () -> command(0));
    prevButton.setContentDescription("前へ · Previous track");
    explainLabel(prevButton, "前へ", "まえへ", "Previous track");
    media.addView(prevButton, lp(48, 48));
    playButton = transport(R.drawable.ic_media_play, () -> command(1));
    playButton.setBackground(transportSurface(true));
    media.addView(playButton, lp(48, 48));
    nextButton = transport(R.drawable.ic_media_next, () -> command(2));
    nextButton.setContentDescription("次へ · Next track");
    explainLabel(nextButton, "次へ", "つぎへ", "Next track");
    media.addView(nextButton, lp(48, 48));
    playbackStack.addView(media, lp(-1, -2));
    seek = new WaveSeekBar(this, accent, pixelStyle());
    seek.setPadding(dp(3), 0, dp(3), 0);
    seek.setMax(MediaTimeline.SCALE);
    seek.setKeyProgressIncrement(MediaTimeline.SCALE / 20);
    seek.setFocusable(true);
    seek.setHapticFeedbackEnabled(false);
    seek.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
    seek.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
    seek.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          private MediaController dragController;
          private MediaMetadata dragMetadata;

          public void onStartTrackingTouch(SeekBar s) {
            dragController = controller;
            dragMetadata = mediaMetadata;
            seeking = true;
            ((WaveSeekBar) s).setInteractionActive(true);
          }

          public void onProgressChanged(SeekBar s, int p, boolean user) {
            // D-pad and accessibility range changes do not start or stop touch tracking.
            if (user && !seeking && s == seek) sendMediaSeek(p);
          }

          public void onStopTrackingTouch(SeekBar s) {
            WaveSeekBar wave = (WaveSeekBar) s;
            wave.setInteractionActive(false);
            if (s == seek) {
              boolean valid = seeking && !wave.cancelledTouch()
                  && controller == dragController && mediaMetadata == dragMetadata;
              seeking = false;
              if (!valid || !sendMediaSeek(s.getProgress())) updateProgress();
            }
            dragController = null;
            dragMetadata = null;
          }
        });
    seek.setContentDescription("再生位置なし · Playback position unavailable");
    boolean compact = getResources().getConfiguration().screenHeightDp < 635;
    if (mediaDetails != null) mediaDetails.addView(seek, lp(-1, 24));
    else playbackStack.addView(seek, lp(-1, compact ? 24 : 32));
    navigation = row();
    navigation.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    Drawable tabTrack = recessShell(dp(10), dp(1), well, well, insetRim());
    navigation.setBackground(portraitDock ? new android.graphics.drawable.InsetDrawable(
        tabTrack, 0, dp(3), 0, dp(3)) : tabTrack);
    navigation.setPadding(0, 0, 0, 0);
    String[] pages = MainPageSwipe.orderedPages(),
        names = {"ことば", "ホーム", "アプリ"},
        readings = {"ことば", "ほーむ", "あぷり"},
        meanings = {"Saved words", "Home", "Apps"};
    for (int i = 0; i < pages.length; i++) {
      final String p = pages[i];
      String name = names[i];
      String guide = englishGuides() ? meanings[i] : "";
      TextView n = text(guide.isEmpty() ? name : englishGuideText(name, guide, muted), 14, fg);
      n.setContentDescription(names[i] + " · " + meanings[i]);
      n.setSingleLine();
      n.setAutoSizeTextTypeUniformWithConfiguration(
          10, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
      n.setGravity(Gravity.CENTER);
      styleSectionTab(n, page.equals(p) && !expanding);
      press(
          n,
          () -> {
            if (!page.equals(p) || expanding) {
              go(p, "navigate");
            }
          },
          "",
          name,
          readings[i],
          meanings[i]);
      LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, dp(48), 1);
      a.setMargins(dp(2), 0, dp(2), 0);
      navigation.addView(n, a);
    }
    if (dockColumns != null)
      dockColumns.addView(navigation, new LinearLayout.LayoutParams(0, -2, 1));
    else dock.addView(navigation, lp(-1, -2));
  }

  private void styleSectionTab(TextView label, boolean selected) {
    label.setSelected(selected);
    label.setTextColor(selected ? fg : readableSecondary(muted, well, well));
    Drawable face = selected
        ? bowedShell(dp(8), dp(1), hi, lo, blend(edge, accent, .70f))
        : recessShell(dp(8), dp(1), well, well, well);
    int inset = dp(landscapeSectionNavigation() ? 4 : 7);
    label.setBackground(new android.graphics.drawable.InsetDrawable(
        controlSurface(face), 0, inset, 0, inset));
    label.setPadding(0, 0, 0, 0);
  }

  private void updateDockSelection() {
    int selected = expanding ? -1 : MainPageSwipe.orderOf(page);
    for (int i = 0; i < navigation.getChildCount(); i++) {
      TextView label = (TextView) navigation.getChildAt(i);
      boolean current = i == selected;
      if (label.isSelected() != current) styleSectionTab(label, current);
    }
  }

  private boolean landscapeSectionNavigation() {
    return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
  }

  private ImageButton transport(int icon, Runnable r) {
    // Fixed vector artwork is centered independently of text baselines, fallback fonts or
    // OEM emoji metrics; the 48 dp targets and the surrounding layout are unchanged.
    ImageButton v = new ImageButton(this, null, 0);
    v.setPadding(0, 0, 0, 0);
    v.setScaleType(ImageView.ScaleType.CENTER);
    v.setBackground(transportSurface(false));
    setTransportIcon(v, icon);
    v.setImageTintList(android.content.res.ColorStateList.valueOf(fg));
    press(v, r, "", null, null, null);
    return v;
  }

  private Drawable transportSurface(boolean primary) {
    // A visible gutter between plates without making the actual 48dp targets smaller.
    return new android.graphics.drawable.InsetDrawable(
        controlSurface(utilityPlate(primary)), dp(2), dp(3), dp(2), dp(3));
  }

  private void updateTransportAvailability(ImageButton button, boolean enabled, boolean primary) {
    if (button.isEnabled() == enabled) return;
    button.setEnabled(enabled);
    if (enabled) {
      button.setBackground(transportSurface(primary));
      button.setImageTintList(android.content.res.ColorStateList.valueOf(fg));
    } else {
      // Recede via the plate and ink colors, not whole-button alpha which washes out the icon.
      Drawable recessed = recessShell(dp(10), dp(1), well, bg, insetRim());
      button.setBackground(new android.graphics.drawable.InsetDrawable(
          recessed, dp(2), dp(3), dp(2), dp(3)));
      button.setImageTintList(android.content.res.ColorStateList.valueOf(
          readableSecondary(muted, well, bg)));
    }
  }

  private void setTransportIcon(ImageButton button, int icon) {
    if (pixelStyle()) {
      if (icon == R.drawable.ic_media_previous) icon = R.drawable.ic_media_previous_pixel;
      else if (icon == R.drawable.ic_media_play) icon = R.drawable.ic_media_play_pixel;
      else if (icon == R.drawable.ic_media_pause) icon = R.drawable.ic_media_pause_pixel;
      else if (icon == R.drawable.ic_media_next) icon = R.drawable.ic_media_next_pixel;
    }
    if (Integer.valueOf(icon).equals(button.getTag())) return;
    button.setImageResource(icon);
    button.setTag(icon);
  }

  private ComponentName mediaComponent() {
    return new ComponentName(this, MediaAccess.class);
  }

  private void refreshMediaConnection() {
    if (!active || isFinishing() || isDestroyed() || degraded) return;
    if (!screenInteractive) {
      if (!mediaProbeDeferred) queueMediaConnectionProbe(180L);
      return;
    }
    try {
      mediaAccessGranted = null;
      mediaAccessGranted = notificationAccess();
      if (!mediaAccessGranted) {
        cancelMediaConnectionRetry();
        stopMediaListening();
        betaExternal = null;
        changeController(betaLocalController());
        updateMedia();
        return;
      }
      mediaManager = getSystemService(MediaSessionManager.class);
      startMediaListening();
      connectMedia();
    } catch (RuntimeException unavailable) {
      mediaConnectionUnavailable(unavailable);
    }
  }

  private void queueMediaConnectionProbe(long delayMs) {
    // Keep one owed probe and its delay, not a running retry loop while locked.
    mediaProbeDelayMs = delayMs;
    mediaProbeDeferred = !screenInteractive;
    if (screenInteractive) handler.postDelayed(refreshMediaSession, delayMs);
  }

  private void cancelMediaConnectionRetry() {
    handler.removeCallbacks(refreshMediaSession);
    mediaProbeDeferred = false;
    mediaRetryAttempt = 0;
  }

  private void scheduleMediaConnectionRetry() {
    if (!active || isFinishing() || isDestroyed() || degraded
        || !Boolean.TRUE.equals(mediaAccessGranted)
        || mediaProbeDeferred || handler.hasCallbacks(refreshMediaSession)
        || mediaRetryAttempt >= MEDIA_RETRY_DELAYS_MS.length) return;
    queueMediaConnectionProbe(MEDIA_RETRY_DELAYS_MS[mediaRetryAttempt++]);
  }

  private void mediaConnectionUnavailable(RuntimeException failure) {
    if (failure != null) android.util.Log.d(LOG_TAG, "Playback status unavailable", failure);
    betaExternal = null;
    changeController(betaLocalController());
    mediaSessionSnapshot = false;
    mediaSessionUnavailable = true;
    updateMedia();
    scheduleMediaConnectionRetry();
  }

  private void startMediaListening() {
    if (mediaManager == null || listeningToMedia) return;
    try {
      mediaManager.addOnActiveSessionsChangedListener(sessionsListener, mediaComponent(), handler);
      listeningToMedia = true;
    } catch (SecurityException stillBinding) {
      // The grant can be visible before Android lets the listener register. Still try a
      // snapshot; selectMediaSession keeps a retry pending if registration did not succeed.
      android.util.Log.d(LOG_TAG, "Playback listener not registered yet", stillBinding);
    }
  }

  private void stopMediaListening() {
    if (listeningToMedia && mediaManager != null)
      optionalStartup("Stop media listener",
          () -> mediaManager.removeOnActiveSessionsChangedListener(sessionsListener));
    listeningToMedia = false;
  }

  private void connectMedia() {
    if (mediaManager == null) {
      mediaConnectionUnavailable(null);
      return;
    }
    try {
      useSessions(mediaManager.getActiveSessions(mediaComponent()));
    } catch (SecurityException denied) {
      // A granted listener may still be binding; only say access is off if Android says so.
      try {
        mediaAccessGranted = notificationAccess();
      } catch (RuntimeException unknown) {
        mediaAccessGranted = null;
      }
      mediaConnectionUnavailable(denied);
    } catch (RuntimeException unavailable) {
      mediaConnectionUnavailable(unavailable);
    }
  }

  private void useSessions(List<MediaController> sessions) {
    if (!active || !Boolean.TRUE.equals(mediaAccessGranted)) return;
    try {
      selectMediaSession(sessions);
    } catch (RuntimeException unavailable) {
      mediaConnectionUnavailable(unavailable);
    }
  }

  private void selectMediaSession(List<MediaController> sessions) {
    // Framework sessions may outlive our in-process local token briefly during opt-out.
    // Keep the external list external, even while a retired service is closing.
    List<MediaController> external = new ArrayList<>();
    if (sessions != null) for (MediaController session : sessions)
      if (session != null && !getPackageName().equals(session.getPackageName())) external.add(session);
    MediaController selected = MediaDockStatus.selectSession(external,
        c -> observedMediaStatus(c.getPlaybackState()));
    if (betaEnabled()) betaExternal = selected;
    MediaController local = betaLocalController();
    changeController(local != null ? local : selected);
    mediaSessionSnapshot = true;
    mediaSessionUnavailable = false;
    if (listeningToMedia) cancelMediaConnectionRetry();
    else scheduleMediaConnectionRetry();
    updateMedia();
  }

  private void changeController(MediaController next) {
    if (controller == next
        || (controller != null
            && next != null
            && controller.getSessionToken().equals(next.getSessionToken()))) return;
    if (controller != null && mediaCallback != null)
      optionalStartup("Unregister player callback", () -> controller.unregisterCallback(mediaCallback));
    controller = next;
    mediaCallback = null;
    mediaMetadata = null;
    playbackState = null;
    if (next == null) return;

    // Fetch an initial snapshot once. Navigation and progress ticks use callback state instead
    // of issuing repeated synchronous calls to the remote media session while drawing.
    mediaCallback = new MediaController.Callback() {
      @Override public void onMetadataChanged(MediaMetadata metadata) {
        if (!active || mediaCallback != this) return;
        mediaMetadata = metadata;
        queueMediaDockUpdate();
      }

      @Override public void onPlaybackStateChanged(PlaybackState state) {
        if (!active || mediaCallback != this) return;
        PlaybackState prior = playbackState;
        playbackState = state;
        if (MediaDockStatus.redrawControls(prior != null,
            prior == null ? 0 : prior.getState(), prior == null ? 0L : prior.getActions(),
            state != null, state == null ? 0 : state.getState(), state == null ? 0L : state.getActions())) {
          queueMediaDockUpdate();
        } else if (prior != null && state != null
            && MediaTimeline.positionChanged(
                prior.getPosition(), prior.getLastPositionUpdateTime(), prior.getPlaybackSpeed(),
                state.getPosition(), state.getLastPositionUpdateTime(), state.getPlaybackSpeed(),
                playing(state))) {
          queueMediaPositionUpdate();
        }
      }

      @Override public void onSessionDestroyed() {
        if (!active || mediaCallback != this) return;
        changeController(null);
        connectMedia();
      }
    };
    next.registerCallback(mediaCallback, handler);
    mediaMetadata = next.getMetadata();
    playbackState = next.getPlaybackState();
  }

  private static boolean playing(PlaybackState state) {
    return state != null && state.getState() == PlaybackState.STATE_PLAYING;
  }

  private static boolean paused(PlaybackState state) {
    return state != null && state.getState() == PlaybackState.STATE_PAUSED;
  }

  private boolean allows(long action) {
    return playbackState != null && (playbackState.getActions() & action) != 0;
  }

  private long duration() {
    return mediaMetadata == null ? 0 : mediaMetadata.getLong(MediaMetadata.METADATA_KEY_DURATION);
  }

  private boolean sendMediaSeek(int progress) {
    long length = duration();
    if (!active || controller == null || length <= 0 || !allows(PlaybackState.ACTION_SEEK_TO))
      return false;
    try {
      controller.getTransportControls().seekTo(MediaTimeline.target(length, progress));
      queueHaptic("seek");
      return true;
    } catch (RuntimeException unavailable) {
      android.util.Log.d(LOG_TAG, "Seek unavailable for the media session", unavailable);
      return false;
    }
  }

  private void art(ImageView art, TextView placeholder, Bitmap bitmap, boolean pixelated) {
    if (art == null) return;
    if (bitmap == null) {
      if (art.getDrawable() != null) art.setImageDrawable(null);
    } else {
      Drawable current = art.getDrawable();
      if (!(current instanceof BitmapDrawable)
          || ((BitmapDrawable) current).getBitmap() != bitmap
          || ((BitmapDrawable) current).isFilterBitmap() != !pixelated) {
        BitmapDrawable cover = new BitmapDrawable(getResources(), bitmap);
        cover.setFilterBitmap(!pixelated);
        art.setImageDrawable(cover);
      }
    }
    art.setVisibility(bitmap == null ? View.GONE : View.VISIBLE);
    placeholder.setVisibility(bitmap == null ? View.VISIBLE : View.GONE);
  }

  private boolean pixelCoversEnabled() {
    return pixelStyle() && flag(MEDIA_PIXEL_ART, false);
  }

  private int resetPixelCover(Bitmap source) {
    if (coverJob != null) {
      coverJob.cancel(false);
      if (coverJob instanceof Runnable) coverIo.remove((Runnable) coverJob);
    }
    coverJob = null;
    pixelSource = source;
    pixelCover = null;
    return ++coverGeneration;
  }

  private void releaseMediaArtwork() {
    resetPixelCover(null);
    clearPlayerCover();
    art(mediaArt, mediaGlyph, null, false);
    art(expandedArt, expandedGlyph, null, false);
    if (betaPlayerView != null) betaPlayerView.setArtwork(null);
  }

  private Bitmap originalMediaCover() {
    MediaMetadata metadata = mediaMetadata;
    Bitmap original = metadata == null ? null : metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
    return original == null && metadata != null ? metadata.getBitmap(MediaMetadata.METADATA_KEY_ART) : original;
  }

  private void clearPlayerCover() {
    if (playerCoverJob != null) {
      playerCoverJob.cancel(false);
      if (playerCoverJob instanceof Runnable) coverIo.remove((Runnable) playerCoverJob);
    }
    playerCoverJob = null;
    playerCoverSource = playerPixelCover = null;
    ++playerCoverGeneration;
  }

  private void updatePlayerCover(Bitmap original) {
    if (betaPlayerView == null) return;
    if (betaQueueArmed) original = null;
    Bitmap target = original != null && pixelCoversEnabled() ? original : null;
    if (target != playerCoverSource) {
      clearPlayerCover();
      playerCoverSource = target;
      int generation = playerCoverGeneration;
      if (target != null && !coverIo.isShutdown()) {
        playerCoverJob = coverIo.submit(() -> {
          Bitmap resized = null;
          try {
            int w = target.getWidth(), h = target.getHeight();
            resized = Bitmap.createScaledBitmap(target, PixelCoverSize.playerWidth(w, h),
                PixelCoverSize.playerHeight(w, h), true);
            if (resized.getConfig() == Bitmap.Config.HARDWARE)
              resized = resized.copy(Bitmap.Config.ARGB_8888, false);
          } catch (RuntimeException unavailable) {
            android.util.Log.d(LOG_TAG, "Cannot pixelate the player cover", unavailable);
          }
          Bitmap result = resized;
          handler.post(() -> {
            if (isDestroyed() || generation != playerCoverGeneration || betaPlayerView == null
                || !pixelCoversEnabled() || betaQueueArmed) return;
            playerCoverJob = null;
            playerPixelCover = result;
            betaPlayerView.setArtwork(result != null ? result : target, result != null);
          });
        });
      }
    }
    boolean ready = target != null && playerPixelCover != null;
    betaPlayerView.setArtwork(ready ? playerPixelCover : original, ready);
  }

  private void updateMediaArtwork() {
    Bitmap original = originalMediaCover();
    boolean pixelate = original != null && pixelCoversEnabled();
    Bitmap target = pixelate ? original : null;
    if (target != pixelSource) {
      int generation = resetPixelCover(target);
      if (target != null && !coverIo.isShutdown()) {
        coverJob = coverIo.submit(() -> {
          Bitmap scaled = null;
          try {
            int w = target.getWidth(), h = target.getHeight();
            scaled = Bitmap.createScaledBitmap(target,
                PixelCoverSize.width(w, h), PixelCoverSize.height(w, h), true);
            if (scaled.getConfig() == Bitmap.Config.HARDWARE)
              scaled = scaled.copy(Bitmap.Config.ARGB_8888, false);
          } catch (RuntimeException failure) {
            android.util.Log.d(LOG_TAG, "Cannot pixelate this cover; retaining original", failure);
          }
          Bitmap result = scaled;
          handler.post(() -> {
            if (isDestroyed() || generation != coverGeneration || !pixelCoversEnabled()) return;
            coverJob = null;
            pixelCover = result;
            updateMediaArtwork();
          });
        });
      }
    }
    boolean ready = pixelate && pixelCover != null;
    Bitmap shown = ready ? pixelCover : original;
    art(mediaArt, mediaGlyph, shown, ready);
    art(expandedArt, expandedGlyph, shown, ready);
    updatePlayerCover(original);
  }

  private void updateMedia() {
    if (mediaTitle == null) return;
    handler.removeCallbacks(refreshMediaDock);
    MediaMetadata m = mediaMetadata;
    PlaybackState state = playbackState;
    boolean playing = playing(state);
    boolean local = isBetaLocal();
    MediaDockStatus status = MediaDockStatus.resolve(local ? Boolean.TRUE : mediaAccessGranted,
        local || mediaSessionSnapshot, !local && mediaSessionUnavailable,
        controller != null, observedMediaStatus(state));
    updateMediaVisualizer();
    String livePlayer = mediaPackage(controller);
    syncLiveWave(livePlayer, playing);
    syncLocalWaveform(local);
    if (!livePlayer.isEmpty() && mediaState(state) && !livePlayer.equals(get(LAST_MEDIA_PACKAGE, "")))
      put(LAST_MEDIA_PACKAGE, livePlayer);
    String target = mediaTarget();
    boolean canOpenPlayer = !target.isEmpty();
    boolean canSwipePlayer = betaEnabled();
    int artworkInk = controller == null && !canOpenPlayer
        ? readableSecondary(muted, well, bg) : accent;
    if (mediaGlyph != null && mediaGlyph.getCurrentTextColor() != artworkInk)
      mediaGlyph.setTextColor(artworkInk);
    String title = m == null ? "" : MediaTimeline.firstLabel(
        m.getString(MediaMetadata.METADATA_KEY_TITLE), m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
    String artist = m == null ? "" : MediaTimeline.firstLabel(
        m.getString(MediaMetadata.METADATA_KEY_ARTIST), m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE));
    boolean hasTitle = !TextUtils.isEmpty(title);
    boolean hasArtist = !TextUtils.isEmpty(artist);
    String statusText = show(status.japanese, status.reading);
    String titleText = hasTitle ? title : statusText;
    String statusDescription = status.japanese + " · " + status.english;
    MediaDockStatus.Hint hint = status.hint(canOpenPlayer);
    String detail;
    if (hasTitle) detail = statusText + (hasArtist ? " · " + artist : "");
    else if (hasArtist) detail = artist;
    else detail = show(hint.japanese, hint.reading);
    mediaTitle.setText(titleText);
    mediaSub.setText(detail);
    setMediaLink(mediaBar, canOpenPlayer);
    setMediaLink(mediaAlbum, canOpenPlayer);
    setMediaLink(mediaText, canOpenPlayer);
    String appAction = target.equals(livePlayer) ? "プレーヤーを開く · Open player app"
        : "最後のプレーヤーを開く · Open last player app";
    String swipeAction = "ホーム中央から上にスワイプ · Swipe up from the middle of Home for Now Playing";
    mediaAlbum.setContentDescription(canOpenPlayer ? appAction : null);
    mediaAlbum.setImportantForAccessibility(canOpenPlayer
        ? View.IMPORTANT_FOR_ACCESSIBILITY_YES : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    mediaText.setContentDescription((hasTitle ? title + " · " : "") + statusDescription
        + (hasArtist ? " · " + artist : "")
        + (canOpenPlayer ? " · " + appAction : "")
        + (canSwipePlayer ? " · " + swipeAction : ""));
    mediaGloss(mediaTitle, !hasTitle, canOpenPlayer, status.japanese, status.reading, status.english);
    String hintJapanese = hasTitle ? status.japanese : hint.japanese;
    String hintReading = hasTitle ? status.reading : hint.reading;
    String hintEnglish = hasTitle ? status.english : hint.english;
    mediaGloss(mediaSub, hasTitle || !hasArtist, canOpenPlayer, hintJapanese, hintReading, hintEnglish);
    if (expandedTitle != null) {
      expandedTitle.setText(titleText);
      mediaGloss(expandedTitle, !hasTitle, false, status.japanese, status.reading, status.english);
    }
    if (expandedArtist != null) {
      expandedArtist.setText(detail);
      mediaGloss(expandedArtist, hasTitle || !hasArtist, false, hintJapanese, hintReading, hintEnglish);
    }
    updateMediaArtwork();
    setTransportIcon(playButton, playing ? R.drawable.ic_media_pause : R.drawable.ic_media_play);
    explainLabel(playButton, playing ? "一時停止" : "再生",
        playing ? "いちじていし" : "さいせい", playing ? "Pause playback." : "Resume playback.");
    playButton.setContentDescription(
        playing ? "一時停止 · Pause"
            : controller == null ? "再生する項目なし · Nothing to play" : "再生 · Play");
    boolean prev = local ? adjacentBetaTrack(-1) >= 0 : allows(PlaybackState.ACTION_SKIP_TO_PREVIOUS),
        next = local ? adjacentBetaTrack(1) >= 0
            : allows(PlaybackState.ACTION_SKIP_TO_NEXT);
    updateTransportAvailability(prevButton, prev, false);
    updateTransportAvailability(nextButton, next, false);
    long playAction = playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY;
    boolean canPlay = allows(playAction | PlaybackState.ACTION_PLAY_PAUSE);
    updateTransportAvailability(playButton, canPlay, true);
    boolean canSeek = duration() > 0 && allows(PlaybackState.ACTION_SEEK_TO);
    seek.setEnabled(canSeek);
    seek.setContentDescription(canSeek ? "再生位置 · Playback position"
        : duration() > 0 ? "位置を変更できません · Seeking unavailable"
        : "再生位置なし · Playback position unavailable");
    updateMediaWave();
    updateProgress();
    syncDisplayRefresh();
  }

  private static MediaDockStatus observedMediaStatus(PlaybackState state) {
    if (state == null) return MediaDockStatus.UNKNOWN;
    switch (state.getState()) {
      case PlaybackState.STATE_PLAYING: return MediaDockStatus.PLAYING;
      case PlaybackState.STATE_PAUSED: return MediaDockStatus.PAUSED;
      case PlaybackState.STATE_BUFFERING: return MediaDockStatus.BUFFERING;
      case PlaybackState.STATE_CONNECTING: return MediaDockStatus.CONNECTING;
      case PlaybackState.STATE_STOPPED: return MediaDockStatus.STOPPED;
      case PlaybackState.STATE_FAST_FORWARDING:
      case PlaybackState.STATE_REWINDING:
      case PlaybackState.STATE_SKIPPING_TO_PREVIOUS:
      case PlaybackState.STATE_SKIPPING_TO_NEXT:
      case PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM:
        return MediaDockStatus.SEEKING;
      case PlaybackState.STATE_ERROR: return MediaDockStatus.ERROR;
      default: return MediaDockStatus.UNKNOWN;
    }
  }

  private void updateMediaVisualizer() {
    if (mediaEqualizer == null) return;
    boolean playing = playing(playbackState);
    boolean show = flag(MEDIA_VISUALIZER, true) && (playing || paused(playbackState));
    mediaEqualizer.setPlayback(show, playing,
        show && active && screenInteractive && !betaSheetCoversDock() && !betaSheetInFlight() && motion());
  }

  private boolean betaSheetCoversDock() {
    FrameLayout sheet = betaLayer;
    return sheet != null && Color.alpha(bg) == 255
        && BetaPlayerSheetMotion.coversDock(betaClosing, betaTransition != null,
            sheet.getAlpha(), sheet.getTranslationY());
  }

  private boolean betaSheetInFlight() {
    return betaLayer != null && (betaEntering || betaClosing || betaTransition != null);
  }

  private void syncPlayerSheetMotion() {
    if (notchBatteryIcon != null) notchBatteryIcon.syncChargePulse();
    syncHomeDecoration();
    syncPlayerTrainMotion();
    updateMediaVisualizer();
    syncDockDecorativeWave();
    if (!betaSheetInFlight()) renderWaveformSamples();
  }

  private void syncDockDecorativeWave() {
    if (seek == null) return;
    boolean showingTrack = playing(playbackState) || paused(playbackState);
    boolean enabled = flag(MEDIA_WAVE, false) && duration() > 0 && (seek.isEnabled() || showingTrack);
    // Keep the wave enabled and its phase intact while the opaque sheet covers it.
    // A paused track still animates when visible; native seek and PCM are separate.
    seek.setWaveState(enabled, enabled && active && screenInteractive && showingTrack
        && !betaSheetCoversDock() && !betaSheetInFlight() && motion());
  }

  private void updateMediaWave() {
    if (seek == null) return;
    syncDockDecorativeWave();
    syncDockWaveformSamples();
    seek.setInteractionActive(seeking);
  }

  private void setMediaLink(View view, boolean playing) {
    view.setEnabled(playing);
    view.setClickable(playing);
    view.setFocusable(playing);
  }

  private void mediaGloss(TextView label, boolean builtIn, boolean canOpenPlayer,
      String japanese, String reading, String english) {
    if (builtIn) {
      label.setOnClickListener(canOpenPlayer ? v -> openPlayingApp() : null);
      setExamine(label, v -> {
        sound("open");
        definition(v, japanese, reading, english, null);
        return true;
      });
    } else {
      label.setOnClickListener(null);
      label.setOnLongClickListener(null);
      label.setLongClickable(false);
    }
    label.setSoundEffectsEnabled(false);
    label.setClickable(builtIn && canOpenPlayer);
  }

  private static boolean mediaState(PlaybackState state) {
    if (state == null) return false;
    return playing(state) || state.getState() == PlaybackState.STATE_PAUSED
        || state.getState() == PlaybackState.STATE_BUFFERING;
  }

  private boolean validMediaPackage(String pkg) {
    return !TextUtils.isEmpty(pkg) && !getPackageName().equals(pkg)
        && !"com.android.settings".equals(pkg) && !"com.android.systemui".equals(pkg);
  }

  private String mediaPackage(MediaController current) {
    if (current == null) return "";
    try {
      String pkg = current.getPackageName();
      return validMediaPackage(pkg) ? pkg : "";
    } catch (RuntimeException deadSession) {
      return "";
    }
  }

  private String mediaTarget() {
    // This launcher is not an external player. Do not reopen an old app over a local MP3.
    if (isBetaLocal()) return "";
    String current = mediaPackage(controller);
    String last = get(LAST_MEDIA_PACKAGE, "");
    if (!current.isEmpty() && (mediaState(playbackState) || !validMediaPackage(last)))
      return current;
    return validMediaPackage(last) ? last : "";
  }

  private void openPlayingApp() {
    openPlayingApp(mediaAlbum);
  }

  private void openPlayingApp(View origin) {
    MediaController current = controller;
    String livePackage = mediaPackage(current);
    String pkg = mediaTarget();
    if (pkg.isEmpty()) return; // Never guess a player or open settings from an idle dock.
    try {
      Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
      if (launch == null) launch = new Intent(Intent.ACTION_MAIN)
          .addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
      launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
      startAppWithReveal(launch, origin);
      sound("open");
      return;
    } catch (RuntimeException noLauncher) {
      android.util.Log.d(LOG_TAG, "No normal launch entry for observed media app", noLauncher);
    }
    if (pkg.equals(livePackage) && current != null) {
      try {
        PendingIntent activity = current.getSessionActivity();
        if (activity != null && pkg.equals(activity.getCreatorPackage())
            && (Build.VERSION.SDK_INT < 31 || activity.isActivity())) {
          ActivityOptions options = appRevealOptions(origin);
          if (Build.VERSION.SDK_INT >= 34) {
            if (options == null) options = ActivityOptions.makeBasic();
            options.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
          }
          if (options != null) activity.send(this, 0, null, null, null, null, options.toBundle());
          else activity.send();
          sound("open");
          return;
        }
      } catch (PendingIntent.CanceledException | RuntimeException unavailable) {
        android.util.Log.d(LOG_TAG, "Media session screen unavailable", unavailable);
      }
    } else {
      prefs.edit().remove(LAST_MEDIA_PACKAGE).apply();
      updateMedia();
    }
    toast("プレーヤーを開けません");
  }

  private void updateProgress() {
    cancelMediaProgressWork();
    if (seek == null) return;
    PlaybackState state = playbackState;
    long len = duration();
    boolean playing = playing(state);
    int progress = state == null ? 0 : MediaTimeline.progress(len, state.getPosition(),
        playing ? state.getLastPositionUpdateTime() : 0, state.getPlaybackSpeed(),
        SystemClock.elapsedRealtime());
    if (!seeking && seek.getProgress() != progress) seek.setProgress(progress);
    updateBetaTrack(progress, len);
    if (active && screenInteractive && playing && MediaTimeline.progressCanAdvance(
        len, state.getPosition(), state.getLastPositionUpdateTime(), state.getPlaybackSpeed(), progress))
      handler.postDelayed(mediaProgress, 1000);
  }

  private void command(int type) {
    if (isBetaLocal() && type != 1) {
      int next = adjacentBetaTrack(type == 0 ? -1 : 1);
      if (next >= 0) playBetaTrack(next);
      return;
    }
    if (controller == null) return;
    MediaController.TransportControls controls = controller.getTransportControls();
    boolean playing = playing(playbackState);
    if (type == 0 && allows(PlaybackState.ACTION_SKIP_TO_PREVIOUS)) controls.skipToPrevious();
    else if (type == 2 && allows(PlaybackState.ACTION_SKIP_TO_NEXT)) controls.skipToNext();
    else if (type == 1
        && allows(
            (playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY)
                | PlaybackState.ACTION_PLAY_PAUSE)) {
      if (playing) controls.pause();
      else controls.play();
    }
    sound("select");
  }

  private void expanded() {
    heading("再生", "さいせい", "Playback");
    FrameLayout artwork = new FrameLayout(this);
    artwork.setBackground(surface(false, 17));
    artwork.setClipToOutline(true);
    expandedGlyph = text("音", 76, accent);
    expandedGlyph.setGravity(Gravity.CENTER);
    artwork.addView(expandedGlyph, new FrameLayout.LayoutParams(-1, -1));
    expandedArt = new ImageView(this);
    expandedArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
    artwork.addView(expandedArt, new FrameLayout.LayoutParams(-1, -1));
    body.addView(
        artwork, lp(-1, getResources().getConfiguration().screenHeightDp < 480 ? 112 : 175));
    gap(body, 14);
    expandedTitle = text("", 23, fg);
    body.addView(expandedTitle, lp(-1, -2));
    expandedArtist = text("", 15, muted);
    body.addView(expandedArtist, lp(-1, -2));
    gap(body, 10);
    actionRow(
        body,
        "音",
        "アプリを開く",
        "アプリをひらく",
        "Open the currently playing app",
        this::openPlayingApp);
    actionRow(
        body,
        "戻",
        "戻る",
        "もどる",
        "Close player",
        () -> {
          expanding = false;
          render();
        });
  }

  private void mediaSettings() {
    try {
      startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    } catch (ActivityNotFoundException | SecurityException unsupported) {
      toast("通知へのアクセス設定を開けません · Cannot open notification access");
    }
  }

  private void showLiveWaveConsent() {
    if (!flag(MEDIA_LIVE_WAVE, false) || !active || !screenInteractive) return;
    if (isBetaLocal()) {
      showLocalWaveConsent();
      return;
    }
    if (!waveConsentPackage.isEmpty()) return;
    if (!waveSessionPackage.isEmpty()) {
      stopLiveWave();
      return;
    }
    String player = mediaPackage(controller);
    if (player.isEmpty() || !playing(playbackState)) {
      toast("曲を再生してください。 · Start music in an external player first.");
      return;
    }
    showConsole(dialogBuilder().setTitle("実波形 · Song waveform")
        .setMessage("Show a live waveform from the current player. Android asks for audio and "
            + "screen sharing permission, but Hikoboshi reads playback audio only, never the "
            + "microphone or screen. Nothing is saved. Capture ends when you leave Hikoboshi.")
        .setNegativeButton("戻る", null)
        .setPositiveButton("接続 · Connect", (dialog, which) -> {
          if (!flag(MEDIA_LIVE_WAVE, false) || !player.equals(mediaPackage(controller))
              || !playing(playbackState)) return;
          waveConsentPackage = player;
          try {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
              requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, REQUEST_WAVE_AUDIO);
            else requestWaveProjection();
          } catch (RuntimeException unavailable) {
            discardWaveConsent();
            toast("音源に接続できません。 · Could not request playback access.");
          }
        }), "実波形 · Song waveform");
  }

  private void showLocalWaveConsent() {
    if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
      syncLocalWaveform(true);
      updateWaveStatusLine();
      return;
    }
    showConsole(dialogBuilder().setMessage("Show a waveform from the MP3 playing inside Hikoboshi. "
            + "Android requires audio permission to show it. No microphone, screen sharing or recordings.")
        .setNegativeButton("戻る", null)
        .setPositiveButton("許可する · Allow", (dialog, which) -> {
          if (flag(MEDIA_LIVE_WAVE, false) && isBetaLocal())
            requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, REQUEST_LOCAL_WAVE_AUDIO);
        }), "実波形 · Local MP3 waveform");
  }

  private void requestWaveProjection() {
    if (waveConsentPackage.isEmpty() || !flag(MEDIA_LIVE_WAVE, false) || isFinishing()) {
      discardWaveConsent();
      return;
    }
    try {
      android.media.projection.MediaProjectionManager projection =
          getSystemService(android.media.projection.MediaProjectionManager.class);
      if (projection == null) throw new IllegalStateException("No audio playback capture");
      // On Android 14+ don't ask the user to switch to the other app's window;
      // projection is only used for audio filtered to one UID, never a display.
      Intent prompt = Build.VERSION.SDK_INT >= 34
          ? projection.createScreenCaptureIntent(
              android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay())
          : projection.createScreenCaptureIntent();
      startActivityForResult(prompt, REQUEST_WAVE_PROJECTION);
    } catch (RuntimeException unavailable) {
      discardWaveConsent();
      toast("音源に接続できません。 · Could not request playback access.");
    }
  }

  private void discardWaveConsent() {
    handler.removeCallbacks(expireWaveApproval);
    waveConsentPackage = "";
    waveApprovedConsent = null;
  }

  private void syncLiveWave(String player, boolean playing) {
    if (!active || !screenInteractive || !flag(MEDIA_LIVE_WAVE, false)) return;
    if (!waveSessionPackage.isEmpty()) {
      if (!waveSessionPackage.equals(player)) stopLiveWave();
      else if (waveSamplingEnabled != playing) {
        waveSamplingEnabled = playing;
        if (!playing) onLiveWaveFrame(LiveWaveformCapture.WAITING, null);
        LiveWaveformCapture.setSamplingEnabled(playing);
      }
    }
    if (waveApprovedConsent == null || player.isEmpty()) return;
    if (!waveConsentPackage.equals(player)) {
      discardWaveConsent(); // Don't attach permission to a different app.
      return;
    }
    if (!playing || !waveSessionPackage.isEmpty()) return;
    Intent consent = waveApprovedConsent;
    discardWaveConsent(); // Android projection grants are single-use.
    try {
      int uid = getPackageManager().getApplicationInfo(player, 0).uid;
      waveSessionPackage = player;
      waveSamplingEnabled = true;
      liveWaveState = LiveWaveformCapture.WAITING;
      LiveWaveformCapture.setListener(this::onLiveWaveFrame);
      LiveWaveformCapture.start(this, RESULT_OK, consent, uid);
      updateWaveStatusLine();
    } catch (PackageManager.NameNotFoundException | RuntimeException unavailable) {
      stopLiveWave();
      liveWaveState = LiveWaveformCapture.UNAVAILABLE;
      updateWaveStatusLine();
    }
  }

  private void onLiveWaveFrame(int state, float[] samples) {
    if (!active || !screenInteractive || waveSessionPackage.isEmpty() || !flag(MEDIA_LIVE_WAVE, false))
      return;
    if (state == LiveWaveformCapture.IDLE || state == LiveWaveformCapture.UNAVAILABLE) {
      // A stop from the system or an incompatible source requires fresh permission.
      waveSessionPackage = "";
      waveSamplingEnabled = false;
      LiveWaveformCapture.setListener(null);
    }
    liveWaveSamples = state == LiveWaveformCapture.LIVE && waveSamplingEnabled ? samples : null;
    renderWaveformSamples();
    if (liveWaveState != state) {
      liveWaveState = state;
      updateWaveStatusLine();
    }
  }

  private void stopLiveWave() {
    boolean wasRunning = !waveSessionPackage.isEmpty();
    waveSessionPackage = "";
    waveSamplingEnabled = false;
    liveWaveSamples = null;
    liveWaveState = LiveWaveformCapture.IDLE;
    if (wasRunning) {
      LiveWaveformCapture.setListener(null);
      LiveWaveformCapture.stop(this);
    }
    renderWaveformSamples();
    updateWaveStatusLine();
  }

  private boolean localWaveEligible(boolean local) {
    return local && !betaQueueArmed && active && screenInteractive && flag(MEDIA_LIVE_WAVE, false)
        && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
  }

  private void syncLocalWaveform(boolean local) {
    boolean allowed = localWaveEligible(local);
    BetaMp3PlaybackService.setWaveformEnabled(allowed);
    if (!allowed) {
      localWaveSamples = null;
      localWaveState = LiveWaveformCapture.IDLE;
    } else if (!playing(playbackState)) {
      localWaveSamples = null;
      localWaveState = LiveWaveformCapture.WAITING;
    }
    updateWaveStatusLine();
  }

  private void clearLocalWaveform() {
    BetaMp3PlaybackService.setWaveformEnabled(false);
    localWaveSamples = null;
    localWaveState = LiveWaveformCapture.IDLE;
    renderWaveformSamples();
  }

  private void onLocalWaveFrame(int state, float[] samples) {
    if (!localWaveEligible(isBetaLocal())) return;
    localWaveSamples = state == LiveWaveformCapture.LIVE && playing(playbackState) ? samples : null;
    renderWaveformSamples();
    if (localWaveState != state) {
      localWaveState = state;
      updateWaveStatusLine();
    }
  }

  private float[] currentWaveform() {
    if (!active || !screenInteractive || !playing(playbackState)) return null;
    return isBetaLocal() ? localWaveSamples : liveWaveSamples;
  }

  private void syncDockWaveformSamples() {
    if (seek != null) seek.setLiveWaveform(flag(MEDIA_LIVE_WAVE, false), currentWaveform());
  }

  private void renderWaveformSamples() {
    // A fully covered dock need not copy every PCM frame. Keep the latest
    // upstream frame for the visible player and for the first frame on dismissal.
    if (betaSheetInFlight()) return;
    if (!betaSheetCoversDock()) syncDockWaveformSamples();
    updateBetaWaveform();
  }

  private void updateBetaWaveform() {
    if (betaPlayerView == null) return;
    boolean real = flag(MEDIA_LIVE_WAVE, false);
    boolean showingTrack = !betaQueueArmed && (playing(playbackState) || paused(playbackState));
    boolean decorative = flag(MEDIA_WAVE, false) && showingTrack && duration() > 0;
    betaPlayerView.setWaveform(decorative, decorative && active && screenInteractive && !betaSheetInFlight() && motion(),
        real, betaQueueArmed ? null : currentWaveform());
  }

  private void updateWaveStatusLine() {
    if (waveStatusLine == null) return;
    String japanese, reading, english;
    boolean local = isBetaLocal();
    int state = local ? localWaveState : liveWaveState;
    if (local && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
      japanese = "MP3 の波形には許可が必要です"; reading = "MP3 のはけいにはきょかがひつようです";
      english = "Use Connect to allow waveform access for local MP3s.";
    } else if (state == LiveWaveformCapture.LIVE) {
      japanese = "再生音から表示中"; reading = "さいせいおとからひょうじちゅう"; english = "Showing live playback audio.";
    } else if (state == LiveWaveformCapture.WAITING) {
      japanese = "再生音を待っています"; reading = "さいせいおとをまっています"; english = "Waiting for playback audio.";
    } else if (state == LiveWaveformCapture.UNAVAILABLE) {
      japanese = "音源を取得できません"; reading = "おんげんをしゅとくできません";
      english = local ? "This audio output doesn’t provide MP3 waveform samples."
          : "No playback audio is available. This player or track may block capture.";
    } else {
      japanese = "音源に未接続"; reading = "おんげんにみせつぞく"; english = "Not connected to playback audio.";
    }
    waveStatusLine.setText(englishGuides() ? englishGuideText(japanese, english, muted) : show(japanese, reading));
    waveStatusLine.setContentDescription(japanese + " · " + english);
  }

  private void playbackSettings() {
    if (page.equals("settings")) lastHomePermissionState = permissionState();
    if (settingsTopic != 5) section("再生", "さいせい");
    LinearLayout card = settingsActionGroup();
    permissionRow(card, "通", "通知へのアクセス", "つうちへのアクセス",
        "Optional notification access for the playback dock. Open Android settings to change it.",
        notificationAccess() ? "許可済み" : "未許可・任意", this::mediaSettings)
        .setTag(SettingsSearchTarget.PLAYBACK_ACCESS.tag());
    card.removeViewAt(card.getChildCount() - 1); // A lone row has nothing to divide.
    body.addView(card, lp(-1, -2));
    gap(body, 12);
    toggle(body, "再生プレーヤー（ベータ）", "さいせいプレーヤー（ベータ）",
        "Now Playing (Beta): swipe up from the middle of Home for your current player or local MP3s.",
        PLAYER_BETA, false, this::betaToggleChanged);
    if (betaEnabled())
      body.addView(settingsButton("再生プレーヤーを開く", "さいせいプレーヤーをひらく",
          "Open Now Playing (Beta)", this::summonBetaPlayer), lp(-1, 48));
    toggle(body, "波打つ再生バー", "なみうつさいせいバー",
        "Show a glowing wave on the played portion, including while paused if animations are enabled.",
        MEDIA_WAVE, false, this::updateAmbientMotion);
    toggle(body, "曲の実波形", "きょくのじつはけい",
        "Show real audio instead of the decorative wave. Use Connect for Android permission; no recordings are saved.",
        MEDIA_LIVE_WAVE, false, () -> {
          if (!flag(MEDIA_LIVE_WAVE, false)) {
            discardWaveConsent();
            stopLiveWave();
            clearLocalWaveform();
          } else {
            syncLocalWaveform(isBetaLocal());
          }
          render();
        });
    if (flag(MEDIA_LIVE_WAVE, false)) {
      waveStatusLine = text("", 13, muted);
      updateWaveStatusLine();
      body.addView(waveStatusLine, lp(-1, -2));
      body.addView(settingsButton("実波形を接続／停止", "じつはけいをせつぞく／ていし",
          "Connect or stop the live waveform for this player", this::showLiveWaveConsent), lp(-1, 48));
      gap(body, 8);
    }
    toggle(body, "ミニビジュアライザー", "",
        "Show the tiny animated bars beside the track title. This does not affect the progress wave.",
        MEDIA_VISUALIZER, true, this::updateAmbientMotion);
    if (pixelStyle()) {
      toggle(body, "ジャケットをドット絵に", "ジャケットをドットえに",
          "Show album covers in pixel art while using the 16 × 16 typeface.",
          MEDIA_PIXEL_ART, false, this::updateMediaArtwork);
    } else {
      gap(body, 10);
      settingsLabel("ドットの書体で使えます", "ドットのしょたいでつかえます",
          "The album-cover pixel effect is available with the 16 × 16 typeface.");
    }
  }

  private void dispatchUiAudio(Runnable task) {
    if (soundIo.isShutdown()) return;
    try {
      soundIo.execute(task);
    } catch (java.util.concurrent.RejectedExecutionException stopped) {
      // Android can deliver a final playback completion as the activity shuts down.
    }
  }

  private void releaseUiSounds() {
    handler.removeCallbacks(releaseIdleSounds);
    uiAudio.release();
  }

  private void cancelLauncherHaptics() {
    handler.removeCallbacks(flushHaptic);
    pendingHaptic = null;
    if (launcherHaptics != null) launcherHaptics.cancel();
  }

  // Some commits run inside a generic button action. Keep the strongest cue in that turn.
  private void queueHaptic(String cue) {
    if (pressFeedback.captureHaptic(cue)) return;
    int priority = LauncherHaptics.priority(cue);
    if (!active || degraded || priority == 0 || !flag(LAUNCHER_HAPTICS, false)) return;
    if (pendingHaptic == null) handler.post(flushHaptic);
    else if (priority < LauncherHaptics.priority(pendingHaptic)) return;
    pendingHaptic = cue;
  }

  private void sound(String name) {
    if (pressFeedback.captureSound(name)) return;
    queueHaptic(name); // Independent preference; a muted sound does not mute the matching haptic.
    playUiSound(name);
  }

  private void performWithFeedback(String fallback, Runnable action) {
    pressFeedback.begin(fallback);
    try {
      action.run();
    } finally {
      ActionFeedback.Cues cues = pressFeedback.finish();
      if (cues != null) {
        queueHaptic(cues.haptic);
        playUiSound(cues.sound);
      }
    }
  }

  private boolean betaEnabled() { return prefs != null && flag(PLAYER_BETA, false); }

  private MediaController betaLocalController() {
    if (!betaEnabled()) return null;
    MediaSession.Token token = BetaMp3PlaybackService.token();
    if (token == null) return null;
    if (controller != null && token.equals(controller.getSessionToken())) return controller;
    return BetaMp3PlaybackService.controller(this);
  }

  private boolean isBetaLocal() {
    if (!betaEnabled() || controller == null) return false;
    MediaSession.Token token = BetaMp3PlaybackService.token();
    return token != null && token.equals(controller.getSessionToken());
  }

  private void betaMediaChanged() {
    MediaController local = betaLocalController();
    if (local != null) {
      changeController(local);
      updateMedia();
    } else {
      changeController(betaExternal);
      updateMedia();
      if (active && betaExternal == null && mediaManager != null
          && Boolean.TRUE.equals(mediaAccessGranted)) connectMedia();
    }
  }

  private void betaToggleChanged() {
    if (betaEnabled()) {
      BetaMp3PlaybackService.setListener(betaSessionListener);
      betaMediaChanged();
    } else {
      closeBetaPlayer(false);
      cancelBetaPicker();
      betaQueueArmed = false;
      betaTracks.clear();
      betaCatalogReady = false;
      betaPlaylists = null;
      betaPlaybackOrder = null;
      betaPlaybackPlaylist = betaSelectedPlaylist = null;
      betaLibraryProjection = Collections.emptyList();
      betaQueueRevision++;
      betaSelected = betaPlayingIndex = -1;
      BetaMp3PlaybackService.setListener(null);
      BetaMp3PlaybackService.stop(this);
      changeController(null);
      refreshMediaConnection();
    }
    render();
  }

  private void summonBetaPlayer() {
    if (betaLayer != null) return;
    showBetaPlayer(true);
    // A committed entrance gets one cue; restore after rotation stays quiet.
    if (betaLayer != null) sound("open");
  }

  private void showBetaPlayer(boolean animate) {
    if (!betaEnabled() || isFinishing() || isDestroyed() || betaLayer != null) return;
    FrameLayout content = findViewById(android.R.id.content);
    if (content == null || content.getChildCount() == 0) return;
    betaOpenWanted = true;
    betaClosing = false;
    betaEntering = animate && motion();
    if (betaEntering) noteInteractiveInput();
    betaUnderlay = content.getChildAt(0);
    betaUnderlayAccessibility = betaUnderlay.getImportantForAccessibility();
    betaUnderlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    betaTracksViewRevision = -1;
    betaLibraryViewRevision = -1;
    betaLayer = new FrameLayout(this);
    FrameLayout overlay = betaLayer;
    overlay.setClickable(true);
    overlay.setBackgroundColor(bg);
    if (root != null)
      overlay.setPadding(root.getPaddingLeft(), root.getPaddingTop(),
          root.getPaddingRight(), root.getPaddingBottom());
    betaPlayerView = new BetaPlayerView(this, !lightNavigation, isDrawerRailOnRight(), new BetaPlayerView.Listener() {
      @Override public void onAction(BetaPlayerView.Action action) {
        if (!active || !screenInteractive || betaClosing) return;
        String fallback = action == BetaPlayerView.Action.CLOSE ? "back"
            : action == BetaPlayerView.Action.PICK_MP3 ? "open" : "select";
        // If the transport already emits select, consume it inside this press and
        // play just one app-controlled cue. Local and no-session controls get a cue too.
        performWithFeedback(fallback, () -> {
          switch (action) {
            case PREVIOUS_TRACK: command(0); break;
            case PLAY_PAUSE:
              if ((betaQueueArmed || controller == null) && betaSelected >= 0) {
                betaPlaybackPlaylist = betaSelectedPlaylist;
                refreshBetaPlaybackOrder(betaSelected);
                playBetaTrack(betaSelected);
              } else command(1);
              break;
            case NEXT_TRACK: command(2); break;
            case PICK_MP3: pickBetaTracks(); break;
            case SCAN_DEVICE: requestBetaAudioScan(); break;
            case PICK_FOLDER: pickBetaFolder(); break;
            case MANAGE_PLAYLISTS: showBetaPlaylistTools(); break;
            case USE_EXTERNAL:
              betaQueueArmed = false;
              betaPlayingIndex = -1;
              BetaMp3PlaybackService.stop(MainActivity.this);
              betaMediaChanged();
              break;
            case CLOSE: closeBetaPlayer(true); break;
          }
        });
      }
      @Override public void onFeedback(BetaPlayerView.Feedback feedback) {
        if (!active || !screenInteractive || betaClosing) return;
        switch (feedback) {
          case DETENT: performWithFeedback("navigate", () -> queueHaptic("tap")); break;
          case OPEN: sound("open"); break;
          case BACK: sound("back"); break;
        }
      }
      @Override public void onSeekBy(long deltaMs) {
        seekBetaPlayerBy(deltaMs);
      }
      @Override public boolean onExamine(View anchor, String japanese, String reading, String meaning) {
        if (betaLayer != overlay || !active || !screenInteractive || betaSheetInFlight()
            || !anchor.isAttachedToWindow()) return false;
        sound("open");
        definition(anchor, japanese, reading, meaning, null);
        return true;
      }
      @Override public void onTrackSelected(int index, String playlist) {
        if (!active || !screenInteractive || betaClosing || index < 0 || index >= betaTracks.size()) return;
        betaSelectedPlaylist = betaPlaybackPlaylist = playlist;
        betaSelected = index;
        refreshBetaPlaybackOrder(index);
        if (betaPlayingIndex == index && isBetaLocal()) {
          betaQueueArmed = false;
          updateBetaTrack(seek == null ? 0 : seek.getProgress(), duration());
        } else playBetaTrack(index);
        sound("select");
      }
      @Override public void onLibraryArtworkNeeded(int index) { requestBetaArtwork(index); }
    });
    betaPlayerView.setExtendedImport(true);
    if (!betaCatalogReady && betaPickerSignal == null) loadBetaLibrary(null, false);
    betaPlayerView.setPixelStyle(pixelStyle());
    betaPlayerView.setPalette(bg, well, fg, muted, accent);
    betaPlayerView.setTypeface(uiTypeface);
    ShinkansenView scenery = new ShinkansenView(this, oledBlack, lightNavigation);
    boolean tokyo = flag("tokyo", false);
    scenery.setScene(tokyo, DayPart.at(now(tokyo).getHour()) == DayPart.NIGHT);
    scenery.setTrainModel(TrainRoster.read(get(TrainRoster.PREF, "")).model);
    betaPlayerView.setScenicTrain(scenery);
    overlay.addView(betaPlayerView, new FrameLayout.LayoutParams(-1, -1));
    // Keep the first frame hidden until its bottom-sheet travel distance is measured.
    if (betaEntering) overlay.setAlpha(0f);
    content.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
    updateBetaTrack(seek == null ? 0 : seek.getProgress(), duration());
    syncPlayerSheetMotion();
    if (!betaEntering) return;
    ViewTreeObserver observer = overlay.getViewTreeObserver();
    observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override public boolean onPreDraw() {
        if (observer.isAlive()) observer.removeOnPreDrawListener(this);
        else if (overlay.getViewTreeObserver().isAlive())
          overlay.getViewTreeObserver().removeOnPreDrawListener(this);
        if (overlay == betaLayer && !betaClosing) animateBetaPlayer(false);
        return true;
      }
    });
  }

  private void animateBetaPlayer(boolean closing) {
    FrameLayout layer = betaLayer;
    if (layer == null) return;
    if (betaTransition != null && betaTransition.isRunning()) {
      betaTransition.reverse();
      return;
    }
    int travel = layer.getHeight();
    if (!motion() || travel <= 0) {
      if (closing) removeBetaLayer();
      else {
        layer.setTranslationY(0f);
        layer.setAlpha(1f);
        betaEntering = false;
        syncPlayerSheetMotion();
      }
      return;
    }
    // The whole player moves as one surface. Its controls never scale or fly separately.
    layer.setTranslationY(BetaPlayerSheetMotion.translationY(travel, closing ? 1f : 0f));
    layer.setAlpha(1f);
    android.animation.ValueAnimator animator = android.animation.ValueAnimator.ofFloat(0f, 1f);
    betaTransition = animator;
    animator.setDuration(BetaPlayerSheetMotion.durationMs(phoneLandscape(getResources().getConfiguration())));
    animator.setInterpolator(PAGE_SLIDE);
    animator.addUpdateListener(a -> layer.setTranslationY(BetaPlayerSheetMotion.translationY(
        travel, (float) a.getAnimatedValue())));
    animator.addListener(new android.animation.AnimatorListenerAdapter() {
      @Override public void onAnimationEnd(android.animation.Animator ignored) {
        if (betaLayer != layer || betaTransition != animator) return;
        betaTransition = null;
        if (betaClosing) removeBetaLayer();
        else {
          layer.setTranslationY(0f);
          betaEntering = false;
          syncPlayerSheetMotion();
        }
      }
    });
    if (closing) animator.reverse();
    else animator.start();
  }

  private void closeBetaPlayer(boolean animate) {
    betaOpenWanted = false;
    invalidateBetaDeviceScan();
    if (betaLayer == null || betaClosing) return;
    betaClosing = true;
    hidePlayerVolume();
    if (animate && (betaTransition != null || betaLayer.getAlpha() > 0f)) {
      if (motion()) noteInteractiveInput();
      // Paint one current sample before moving the sheet; resume decorative ticks after it leaves.
      syncPlayerSheetMotion();
      updateBetaWaveform();
      syncDockWaveformSamples();
      animateBetaPlayer(true);
    } else removeBetaLayer();
  }

  private void removeBetaLayer() {
    invalidateBetaDeviceScan();
    cancelBetaArtwork();
    boolean hadPlayerLayer = betaLayer != null;
    betaEntering = false;
    android.animation.ValueAnimator animator = betaTransition;
    betaTransition = null;
    if (animator != null) animator.cancel();
    if (betaUnderlay != null) betaUnderlay.setImportantForAccessibility(betaUnderlayAccessibility);
    betaUnderlay = null;
    if (betaLayer != null && betaLayer.getParent() instanceof ViewGroup)
      ((ViewGroup) betaLayer.getParent()).removeView(betaLayer);
    clearPlayerCover();
    betaPlayerView = null;
    betaLayer = null;
    playerVolumeMeter = null;
    playerVolumeOwner = null;
    betaClosing = false;
    if (hadPlayerLayer) syncPlayerSheetMotion();
  }

  private void seekBetaPlayerBy(long deltaMs) {
    MediaController session = controller;
    PlaybackState state = playbackState;
    if (!active || !screenInteractive || betaLayer == null || betaClosing || betaQueueArmed
        || session == null || state == null || deltaMs == 0) return;
    long target = MediaTimeline.relativeTarget(duration(), state.getPosition(),
        playing(state) ? state.getLastPositionUpdateTime() : 0, state.getPlaybackSpeed(),
        SystemClock.elapsedRealtime(), deltaMs);
    try {
      MediaController.TransportControls transport = session.getTransportControls();
      if (target >= 0 && allows(PlaybackState.ACTION_SEEK_TO)) transport.seekTo(target);
      else if (deltaMs > 0 && allows(PlaybackState.ACTION_FAST_FORWARD)) transport.fastForward();
      else if (deltaMs < 0 && allows(PlaybackState.ACTION_REWIND)) transport.rewind();
      else return;
      queueHaptic("seek");
    } catch (RuntimeException unavailable) {
      android.util.Log.d(LOG_TAG, "Wheel seek unavailable for this media session", unavailable);
    }
  }

  private void updateBetaTrack(int progress, long len) {
    if (betaPlayerView == null) return;
    boolean local = isBetaLocal();
    BetaTrack selected = betaSelected >= 0 && betaSelected < betaTracks.size()
        ? betaTracks.get(betaSelected) : null;
    CharSequence title = mediaTitle == null ? "再生 · Playback" : mediaTitle.getText();
    CharSequence artist = mediaSub == null ? "" : mediaSub.getText();
    boolean ready = playing(playbackState);
    MediaMetadata metadata = controller == null ? null : mediaMetadata;
    String actualTitle = metadata == null ? "" : MediaTimeline.firstLabel(
        metadata.getString(MediaMetadata.METADATA_KEY_TITLE),
        metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
    String actualArtist = metadata == null ? "" : MediaTimeline.firstLabel(
        metadata.getString(MediaMetadata.METADATA_KEY_ARTIST),
        metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE));
    boolean trackPresent = controller != null
        && (mediaState(playbackState) || !actualTitle.isEmpty() || !actualArtist.isEmpty());
    int current = local ? betaPlayingIndex : betaSelected;
    if (betaQueueArmed && selected != null) {
      title = actualTitle = selected.name;
      actualArtist = "";
      trackPresent = true;
      artist = "ローカル MP3 · Press Play";
      local = true;
      ready = false;
      len = 0;
      progress = 0;
      current = betaSelected;
    } else if (local && selected != null && mediaMetadata == null) {
      title = actualTitle = selected.name;
      actualArtist = "";
      trackPresent = true;
      artist = "ローカル MP3 · Local MP3";
    }
    betaPlayerView.setTrack(title, artist, ready,
        MediaTimeline.target(len, progress), len, local,
        trackPresent ? actualTitle : null, trackPresent ? actualArtist : null);
    updateBetaWaveform();
    updatePlayerCover(originalMediaCover());
    if (betaTracksViewRevision != betaQueueRevision || betaTracksViewIndex != current) {
      if (betaLibraryProjectionRevision != betaQueueRevision) {
        cancelBetaArtwork();
        ArrayList<BetaPlayerView.LibraryTrack> songs = new ArrayList<>(betaTracks.size());
        for (BetaTrack entry : betaTracks) songs.add(entry.view);
        betaLibraryProjection = Collections.unmodifiableList(songs);
        betaLibraryProjectionRevision = betaQueueRevision;
      }
      betaPlayerView.setLibraryTracks(betaLibraryProjection, current);
      betaTracksViewRevision = betaQueueRevision;
      betaTracksViewIndex = current;
    }
    if (betaLibraryViewRevision != betaQueueRevision) {
      projectBetaPlaylists();
      betaLibraryViewRevision = betaQueueRevision;
    }
  }

  private int betaQueueRevision, betaTracksViewRevision = -1, betaTracksViewIndex = -2;

  private void cancelBetaArtwork() {
    for (CancellationSignal stop : betaArtPending.values()) {
      try { stop.cancel(); } catch (RuntimeException ignored) {}
    }
    betaArtPending.clear();
  }

  private void requestBetaArtwork(int index) {
    BetaPlayerView owner = betaPlayerView;
    if (owner == null || index < 0 || index >= betaTracks.size()
        || betaArtworkIo.isShutdown() || betaArtPending.containsKey(index)) return;
    if (betaArtPending.size() >= 12) {
      owner.resetLibraryArtworkRequest(index);
      return;
    }
    CancellationSignal stop = new CancellationSignal();
    betaArtPending.put(index, stop);
    Uri uri = betaTracks.get(index).uri;
    int generation = betaQueueRevision;
    betaArtworkIo.execute(() -> {
      Bitmap art = null;
      if (!stop.isCanceled()) {
        try { art = getContentResolver().loadThumbnail(uri, new android.util.Size(64, 64), stop); }
        catch (java.io.IOException | RuntimeException ignored) {}
        if (art == null && !stop.isCanceled()) art = readBetaThumb(uri, stop);
      }
      final Bitmap bitmap = art;
      handler.post(() -> {
        if (betaArtPending.get(index) != stop) return;
        betaArtPending.remove(index);
        if (!stop.isCanceled() && betaPlayerView == owner && betaQueueRevision == generation)
          owner.setLibraryArtwork(index, bitmap);
      });
    });
  }

  private Bitmap readBetaThumb(Uri uri, CancellationSignal stop) {
    try (android.content.res.AssetFileDescriptor fd =
             getContentResolver().openAssetFileDescriptor(uri, "r", stop)) {
      if (fd == null || stop.isCanceled()) return null;
      EmbeddedMp3Cover.Image art;
      try (java.io.InputStream stream = fd.createInputStream()) {
        art = EmbeddedMp3Cover.read(stream);
      }
      if (art == null || stop.isCanceled()) return null;
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      BitmapFactory.decodeByteArray(art.data, art.offset, art.length, o);
      int longest = Math.max(o.outWidth, o.outHeight);
      if (o.outWidth <= 0 || o.outHeight <= 0 || longest > 16_384
          || (long)o.outWidth * o.outHeight > 64_000_000L || stop.isCanceled()) return null;
      o.inJustDecodeBounds = false;
      o.inSampleSize = 1;
      while (longest / o.inSampleSize > 96) o.inSampleSize <<= 1;
      return BitmapFactory.decodeByteArray(art.data, art.offset, art.length, o);
    } catch (java.io.IOException | RuntimeException unavailable) {
      return null;
    }
  }

  private void refreshBetaPlaybackOrder(int current) {
    betaPlaybackOrder = null;
    if (betaPlaybackPlaylist == null || betaPlaylists == null || current < 0 || current >= betaTracks.size())
      return;
    List<String> members = betaPlaylists.playbackMembers(
        betaPlaybackPlaylist, betaTracks.get(current).uri.toString());
    // If the current song or playlist was removed, keep its audio playing and detach transport
    // to All Songs. Other edits retain the playlist, but never select a removed member.
    if (members == null) {
      if (betaPlaybackPlaylist.equals(betaSelectedPlaylist)) betaSelectedPlaylist = null;
      betaPlaybackPlaylist = null;
      return;
    }
    java.util.HashMap<String, Integer> indices = new java.util.HashMap<>();
    for (int i = 0; i < betaTracks.size(); i++) indices.put(betaTracks.get(i).uri.toString(), i);
    ArrayList<Integer> ordered = new ArrayList<>(members.size());
    for (String member : members) {
      Integer index = indices.get(member);
      if (index != null) ordered.add(index);
    }
    betaPlaybackOrder = ordered;
  }

  private int adjacentBetaTrack(int step) {
    if (betaPlayingIndex < 0) return -1;
    int current = betaPlayingIndex;
    if (betaPlaybackOrder != null) {
      int from = betaPlaybackOrder.indexOf(current);
      int next = from + step;
      return from < 0 || next < 0 || next >= betaPlaybackOrder.size() ? -1 : betaPlaybackOrder.get(next);
    }
    int next = current + step;
    return next >= 0 && next < betaTracks.size() ? next : -1;
  }

  private void projectBetaPlaylists() {
    if (betaPlayerView == null) return;
    ArrayList<BetaPlayerView.LibraryPlaylist> projected = new ArrayList<>();
    if (betaPlaylists != null) {
      java.util.HashMap<String, Integer> indices = new java.util.HashMap<>();
      for (int i = 0; i < betaTracks.size(); i++) indices.put(betaTracks.get(i).uri.toString(), i);
      for (Mp3Playlists.Entry entry : betaPlaylists.entries()) {
        ArrayList<Integer> members = new ArrayList<>();
        for (String uri : entry.members) {
          Integer index = indices.get(uri);
          if (index != null) members.add(index);
        }
        projected.add(new BetaPlayerView.LibraryPlaylist(entry.id, entry.title, members));
      }
    }
    betaPlayerView.setLibraryPlaylists(projected, betaPlaylists != null);
  }

  private static String betaAudioPermission() {
    return Build.VERSION.SDK_INT >= 33
        ? "android.permission.READ_MEDIA_AUDIO" : android.Manifest.permission.READ_EXTERNAL_STORAGE;
  }

  private View betaDeviceScanOwner() {
    return betaEnabled() && betaLayer != null && betaOpenWanted && !betaClosing
        && !isFinishing() && !isDestroyed() && betaLayer.isAttachedToWindow() ? betaLayer : null;
  }

  private void requestBetaAudioScan() {
    String permission = betaAudioPermission();
    boolean allowed = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    if (!betaScanConsent.begin(betaDeviceScanOwner(), allowed)) return;
    if (allowed) maybeStartBetaDeviceScan();
    else try {
      requestPermissions(new String[] {permission}, REQUEST_BETA_SCAN);
    } catch (RuntimeException unavailable) {
      betaScanConsent.requestFailed();
      toast("音楽を選べます · You can still import from a folder");
    }
  }

  private void maybeStartBetaDeviceScan() {
    if (!betaScanConsent.pending()) return;
    boolean ready = active && screenInteractive && hasWindowFocus();
    if (betaScanConsent.consume(betaDeviceScanOwner(), ready,
        ready && checkSelfPermission(betaAudioPermission()) == PackageManager.PERMISSION_GRANTED))
      loadBetaLibrary(null, true);
  }

  private void invalidateBetaDeviceScan() {
    betaScanConsent.invalidate();
    if (betaDeviceScanRunning) cancelBetaPicker();
  }

  private void pickBetaFolder() {
    try {
      Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
          .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
              | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
          .putExtra(Intent.EXTRA_LOCAL_ONLY, true);
      startActivityForResult(picker, REQUEST_BETA_FOLDER);
    } catch (ActivityNotFoundException | SecurityException denied) {
      toast("フォルダを開けません · Can't open the folder picker");
    }
  }

  private BetaAudioStore betaAudioStore() {
    if (betaAudioStore == null) betaAudioStore = new BetaAudioStore(getApplicationContext());
    return betaAudioStore;
  }

  private Mp3PlaylistStore betaPlaylistStore() {
    return new Mp3PlaylistStore(getSharedPreferences("mp3_library", MODE_PRIVATE));
  }

  private void loadBetaLibrary(Uri folder, boolean scanDevice) {
    if (betaPickerIo.isShutdown()) return;
    cancelBetaPicker();
    betaDeviceScanRunning = scanDevice;
    int generation = betaPickerGeneration;
    CancellationSignal signal = new CancellationSignal();
    betaPickerSignal = signal;
    boolean importing = scanDevice || folder != null;
    if (importing) toast("音楽を検索中 · Scanning music");
    betaPickerJob = betaPickerIo.submit(() -> {
      List<BetaAudioScan.Track> all;
      Mp3Playlists playlists = null;
      int imported = 0;
      try {
        BetaAudioStore store = betaAudioStore();
        if (importing) {
          ArrayList<BetaAudioScan.Track> found = new ArrayList<>();
          java.util.function.Consumer<List<BetaAudioScan.Track>> collect = batch -> {
            if (found.size() + batch.size() > MAX_BETA_TRACKS)
              throw new IllegalStateException("Catalog limit reached");
            found.addAll(batch);
          };
          if (scanDevice) BetaAudioScan.mediaStore(getContentResolver(), signal, collect);
          else {
            getContentResolver().takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            BetaAudioScan.pickedTree(getContentResolver(), folder, signal, collect);
          }
          store.addAll(found, signal);
          imported = found.size();
        }
        all = store.tracks(signal);
        try { playlists = betaPlaylistStore().load(); }
        catch (IllegalStateException corrupt) {
          android.util.Log.w(LOG_TAG, "Saved playlists unavailable");
        }
      } catch (RuntimeException failure) {
        if (!signal.isCanceled()) handler.post(() -> {
          if (betaPickerGeneration != generation || isDestroyed()) return;
          betaPickerSignal = null;
          betaPickerJob = null;
          betaDeviceScanRunning = false;
          toast("音楽を読み込めません · Couldn't read music. Try choosing a folder.");
        });
        return;
      }
      final Mp3Playlists saved = playlists;
      final int total = imported;
      handler.post(() -> {
        if (isDestroyed() || !betaEnabled() || signal.isCanceled() || betaPickerGeneration != generation) return;
        betaPickerSignal = null;
        betaPickerJob = null;
        betaDeviceScanRunning = false;
        betaCatalogReady = true;
        betaPlaylists = saved;
        mergeBetaTracks(all, false);
        if (importing) toast(total == 0 ? "音楽が見つかりません · No audio found"
            : "検索完了 · " + total + (total == 1 ? " audio file found" : " audio files found"));
      });
    });
  }

  private void mergeBetaTracks(List<BetaAudioScan.Track> tracks, boolean selectFirst) {
    java.util.HashMap<Uri, Integer> positions = new java.util.HashMap<>();
    for (int i = 0; i < betaTracks.size(); i++) positions.put(betaTracks.get(i).uri, i);
    int first = -1;
    for (BetaAudioScan.Track track : tracks) {
      Integer index = positions.get(track.uri);
      if (index == null && betaTracks.size() < MAX_BETA_TRACKS) {
        index = betaTracks.size();
        positions.put(track.uri, index);
        betaTracks.add(new BetaTrack(track.uri, track.title, track.artist, track.album));
      }
      if (first < 0 && index != null) first = index;
    }
    if (selectFirst && first >= 0) {
      betaSelected = first;
      betaSelectedPlaylist = null;
      betaQueueArmed = true;
    }
    betaQueueRevision++;
    refreshBetaPlaybackOrder(betaPlayingIndex);
    updateBetaTrack(seek == null ? 0 : seek.getProgress(), duration());
  }

  private void showBetaPlaylistTools() {
    if (betaPlaylists == null || betaPlaylistWrite) return;
    List<Mp3Playlists.Entry> saved = betaPlaylists.entries();
    String[] options = new String[saved.size() + 1];
    options[0] = "新規 · New playlist";
    for (int i = 0; i < saved.size(); i++) options[i + 1] = saved.get(i).title;
    showConsole(dialogBuilder().setItems(options, (dialog, index) -> {
      if (index == 0) editBetaPlaylistTitle(null);
      else showBetaPlaylistActions(saved.get(index - 1));
    }).setNegativeButton("閉じる · Close", null), "プレイリスト · Playlists");
  }

  private void editBetaPlaylistTitle(Mp3Playlists.Entry item) {
    EditText title = styleInput(new EditText(this), "プレイリスト名 · Playlist name");
    title.setSingleLine(true);
    if (item != null) title.setText(item.title);
    showConsole(dialogBuilder().setView(title).setNegativeButton("戻る · Cancel", null)
        .validatePositiveButton(() -> {
          if (title.getText().toString().trim().isEmpty()) {
            title.setError("Enter a playlist name");
            return false;
          }
          return true;
        })
        .setPositiveButton("保存 · Save", (dialog, which) -> {
          String name = title.getText().toString();
          writeBetaPlaylist(model -> item == null
              ? model.create("p" + java.util.UUID.randomUUID().toString().replace("-", ""), name)
              : model.rename(item.id, name));
        }), item == null ? "新規 · New playlist" : "名前を変更 · Rename");
  }

  private void showBetaPlaylistActions(Mp3Playlists.Entry item) {
    int chosen = betaSelected >= 0 ? betaSelected : betaPlayingIndex;
    BetaTrack track = chosen >= 0 && chosen < betaTracks.size() ? betaTracks.get(chosen) : null;
    boolean hasTrack = track != null;
    boolean already = hasTrack && item.members.contains(track.uri.toString());
    String[] options = hasTrack
        ? new String[] {already ? "Remove “" + track.name + "”" : "Add “" + track.name + "”",
            "名前を変更 · Rename", "削除 · Delete playlist"}
        : new String[] {"名前を変更 · Rename", "削除 · Delete playlist"};
    showConsole(dialogBuilder().setItems(options, (dialog, index) -> {
      if (hasTrack && index == 0) {
        String uri = track.uri.toString();
        writeBetaPlaylist(model -> already ? model.withoutTrack(item.id, uri) : model.withTrack(item.id, uri));
      } else if (index == options.length - 2) editBetaPlaylistTitle(item);
      else showConsole(dialogBuilder().setMessage("This only removes the list. Audio files are kept.")
          .setNegativeButton("戻る · Cancel", null)
          .setPositiveButton("削除 · Delete", (d, which) -> writeBetaPlaylist(model -> model.delete(item.id))),
          item.title);
    }).setNegativeButton("戻る · Cancel", null), item.title);
  }

  private void writeBetaPlaylist(java.util.function.UnaryOperator<Mp3Playlists> change) {
    if (betaPlaylists == null || betaPlaylistWrite || betaPickerIo.isShutdown()) return;
    betaPlaylistWrite = true;
    betaPickerIo.execute(() -> {
      Mp3Playlists saved = null;
      try {
        Mp3PlaylistStore store = betaPlaylistStore();
        Mp3Playlists before = store.load();
        Mp3Playlists next = change.apply(before);
        if (next == before || store.save(next)) saved = next;
      } catch (IllegalArgumentException | IllegalStateException invalid) {
        android.util.Log.d(LOG_TAG, "Playlist change not saved");
      }
      final Mp3Playlists result = saved;
      handler.post(() -> {
        betaPlaylistWrite = false;
        if (!betaEnabled() || isDestroyed()) return;
        if (result == null) { toast("保存できません · Playlist wasn't saved"); return; }
        betaPlaylists = result;
        refreshBetaPlaybackOrder(betaPlayingIndex);
        projectBetaPlaylists();
      });
    });
  }

  private void pickBetaTracks() {
    try {
      Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT)
          .setType("audio/mpeg").addCategory(Intent.CATEGORY_OPENABLE)
          .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra(Intent.EXTRA_LOCAL_ONLY, true);
      startActivityForResult(pick, REQUEST_BETA_MP3);
    } catch (ActivityNotFoundException | SecurityException e) {
      toast("MP3 ファイルを選べません · Can't open the MP3 picker");
    }
  }

  private void cancelBetaPicker() {
    betaDeviceScanRunning = false;
    betaPickerGeneration++;
    CancellationSignal prior = betaPickerSignal;
    betaPickerSignal = null;
    if (prior != null) {
      try { prior.cancel(); } catch (RuntimeException unavailable) {
        android.util.Log.d(LOG_TAG, "Document provider cancellation unavailable", unavailable);
      }
    }
    if (betaPickerJob != null) {
      betaPickerJob.cancel(true);
      betaPickerJob = null;
      betaPickerIo.purge();
    }
  }

  private void receiveBetaTracks(Intent data) {
    cancelBetaPicker();
    final int generation = betaPickerGeneration;
    final LinkedHashSet<Uri> picked = new LinkedHashSet<>();
    ClipData clips = data.getClipData();
    if (clips != null) {
      for (int i = 0; i < Math.min(MAX_BETA_TRACKS, clips.getItemCount()); i++) {
        Uri uri = clips.getItemAt(i).getUri();
        if (uri != null && "content".equals(uri.getScheme())) picked.add(uri);
      }
    } else if (data.getData() != null && "content".equals(data.getData().getScheme())) {
      picked.add(data.getData());
    }
    if (picked.isEmpty() || betaPickerIo.isShutdown()) return;
    // An unresponsive document provider must never stall the word list or notes.
    CancellationSignal signal = new CancellationSignal();
    betaPickerSignal = signal;
    betaPickerJob = betaPickerIo.submit(() -> {
      ArrayList<BetaAudioScan.Track> found = new ArrayList<>();
      ArrayList<BetaAudioScan.Track> durable = new ArrayList<>();
      ContentResolver resolver = getContentResolver();
      for (Uri uri : picked) {
        if (signal.isCanceled()) return;
        try (android.database.Cursor cursor = resolver.query(uri,
            new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null, signal)) {
          String title = cursor != null && cursor.moveToFirst() ? cursor.getString(0) : null;
          // The picker requests MPEG audio and the service validates the actual audio stream. No
          // extra synchronous provider calls or filesystem guesses are necessary.
          if (title == null || title.trim().isEmpty()) title = "Local MP3";
          title = title.replaceAll("[\\p{Cntrl}\\p{Cf}]", " ").trim();
          if (title.length() > 100) title = title.substring(0, 100);
          if (title.isEmpty()) title = "Local MP3";
          BetaAudioScan.Track song = BetaAudioScan.documentMetadata(resolver, uri, title, signal);
          found.add(song);
          try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            durable.add(song);
          } catch (SecurityException cannotKeep) { /* Session-only provider. */ }
        } catch (RuntimeException inaccessible) {
          // Revoked or unavailable document. Don't try a path or a network fallback.
        }
      }
      boolean persisted = false;
      try { betaAudioStore().addAll(durable, signal); persisted = durable.size() == found.size(); }
      catch (RuntimeException unavailable) { if (signal.isCanceled()) return; }
      final boolean saved = persisted;
      handler.post(() -> {
        if (isDestroyed() || signal.isCanceled() || generation != betaPickerGeneration || !betaEnabled()) return;
        betaPickerSignal = null;
        betaPickerJob = null;
        if (found.isEmpty()) toast("MP3 ファイルを追加できません · No MP3s added");
        else {
          mergeBetaTracks(found, true);
          if (!saved) toast("Some files are available only this session");
        }
      });
    });
  }

  private void playBetaTrack(int index) {
    if (!active || !screenInteractive || !betaEnabled() || index < 0 || index >= betaTracks.size()) return;
    // The service asks for audio focus only after the selected track is ready.
    // A broken or revoked document must not prematurely pause external music.
    BetaTrack track = betaTracks.get(index);
    betaSelected = betaPlayingIndex = index;
    betaQueueArmed = false;
    try {
      BetaMp3PlaybackService.play(this, track.uri, track.name);
    } catch (RuntimeException unavailable) {
      betaQueueArmed = true;
      toast("再生できません · This MP3 couldn't be played");
    }
  }

  private void playUiSound(String name) {
    if (name == null || name.isEmpty() || !flag("sounds", true)) return;
    int volume = Math.max(0, Math.min(100, integer("volume", 65)));
    if (volume == 0) return;
    if (!isDestroyed()) uiAudio.play(name, volume / 100f, null);
  }

  private int dialogueTop() {
    return blend(well, hi, .25f);
  }

  private void scheduleReleaseNotes() {
    scheduleSearchGestureTip();
    if (!screenInteractive || !active || degraded || (!firstOpenPending && releaseNotesChecked)) return;
    handler.removeCallbacks(releaseNotesCheck);
    handler.post(releaseNotesCheck);
  }

  private void scheduleSearchGestureTip() {
    handler.removeCallbacks(searchGestureTipCheck);
    if (screenInteractive && active && !degraded && !firstOpenPending
        && page.equals("home") && !expanding && !flag(SearchGestureTip.HANDLED, false))
      handler.postDelayed(searchGestureTipCheck, SearchGestureTip.QUIET_MS);
  }

  private void markSearchGestureTipHandled() {
    handler.removeCallbacks(searchGestureTipCheck);
    if (!flag(SearchGestureTip.HANDLED, false)) put(SearchGestureTip.HANDLED, true);
  }

  private void showSearchGestureTip() {
    if (!screenInteractive) return;
    // Wait until patch notes and other prompts are finished, and never take over mid-interaction.
    boolean homeReady = active && !degraded && releaseNotesChecked && page.equals("home")
        && !editing && !expanding && !touchInProgress && !isFinishing() && !isDestroyed()
        && root != null && root.isAttachedToWindow() && hasWindowFocus()
        && !(getCurrentFocus() instanceof EditText) && !LauncherDialog.isShowing(this);
    android.view.accessibility.AccessibilityManager manager =
        getSystemService(android.view.accessibility.AccessibilityManager.class);
    if (!SearchGestureTip.shouldOffer(flag(SearchGestureTip.HANDLED, false),
        homeReady, manager != null && manager.isTouchExplorationEnabled())) return;
    optionalStartup("Search gesture tip", () -> {
      LauncherDialog tip = showConsole(dialogBuilder().setMessage(SearchGestureTip.GESTURES)
          .inspectActions(null).inspectHeading(null).setPositiveButton("Got it", null), "検索 · Search");
      if (tip.isPresented()) markSearchGestureTipHandled();
    });
  }

  private void showReleaseNotesIfNeeded() {
    if (!screenInteractive || !active || degraded || isFinishing() || isDestroyed() || root == null
        || !root.isAttachedToWindow() || !hasWindowFocus()) return;
    if (firstOpenPending && firstOpenDialog != null && firstOpenDialog.isPresented()) {
      optionalStartup("Refresh first-open permissions", refreshFirstOpenActions);
      return;
    }
    if (touchInProgress || getCurrentFocus() instanceof EditText || LauncherDialog.isShowing(this)) return;
    if (firstOpenPending) {
      if (page.equals("home") && !editing && !expanding)
        optionalStartup("Show first-open setup", this::showFirstOpenStep);
      return;
    }
    if (releaseNotesChecked) return;
    try {
      PackageInfo installed = getPackageManager().getPackageInfo(getPackageName(), 0);
      long versionCode = installed.getLongVersionCode();
      SharedPreferences local = getSharedPreferences(ReleaseNotes.PREFS, MODE_PRIVATE);
      long handledCode = local.getLong(ReleaseNotes.HANDLED_VERSION, 0L);
      if (!ReleaseNotes.shouldShow(versionCode, handledCode,
          local.getBoolean(ReleaseNotes.SHOW_AUTOMATICALLY, true))) {
        releaseNotesChecked = true;
        return;
      }
      String notes;
      try (java.io.Reader asset = new java.io.InputStreamReader(
          getAssets().open(ReleaseNotes.ASSET), java.nio.charset.StandardCharsets.UTF_8)) {
        notes = ReleaseNotes.read(asset, installed.versionName);
      }
      if (notes.isEmpty()) {
        releaseNotesChecked = true;
        return;
      }
      if (handledCode > 0 && versionCode - handledCode > 1) {
        try (java.io.Reader history = new java.io.InputStreamReader(
            getAssets().open(ReleaseNotes.HISTORY_ASSET), java.nio.charset.StandardCharsets.UTF_8)) {
          notes = ReleaseNotes.withSkipped(notes, history, versionCode, handledCode);
        } catch (java.io.IOException unavailable) {
          // The installed version's notes remain available without the archive.
        }
      }
      CheckBox hideFuture = new CheckBox(this);
      hideFuture.setText("Don't show patch notes after future updates");
      hideFuture.setMinHeight(dp(48));
      hideFuture.setOnCheckedChangeListener((view, checked) ->
          local.edit().putBoolean(ReleaseNotes.SHOW_AUTOMATICALLY, !checked).apply());
      // Give the notes their own bounded reader. Long notes can scroll without
      // pushing the dismissal button below the Android 10 window's visible area.
      LinearLayout releaseBody = col();
      releaseBody.addView(hideFuture, lp(-1, -2));
      ScrollView reader = new ScrollView(this);
      reader.setScrollbarFadingEnabled(false);
      TextView message = text(notes, 16, fg);
      message.setLineSpacing(dp(2), 1.05f);
      message.setPadding(dp(5), dp(9), dp(5), dp(8));
      reader.addView(message, new ScrollView.LayoutParams(-1, -2));
      int visible = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom();
      reader.setFillViewport(false);
      releaseBody.addView(reader, new LinearLayout.LayoutParams(-1,
          Math.max(dp(44), Math.min(dp(240), visible / 3))));
      LauncherDialog popup = showConsole(dialogBuilder().setView(releaseBody).pinActions()
          .inspectActions(null).inspectHeading(null).setPositiveButton("Got it", null),
          "What's New in Hikoboshi " + installed.versionName);
      if (popup.isPresented()) {
        releaseNotesChecked = true;
        local.edit().putLong(ReleaseNotes.HANDLED_VERSION, versionCode).apply();
      }
    } catch (java.io.IOException | PackageManager.NameNotFoundException | RuntimeException failure) {
      releaseNotesChecked = true;
      android.util.Log.w(LOG_TAG, "Release notes unavailable", failure);
    }
  }

  private void initializeFirstOpenSetup() {
    firstOpenPrefs = getSharedPreferences("first_open_setup", MODE_PRIVATE);
    int state = firstOpenPrefs.getInt("state", FirstOpenSetup.UNDECIDED);
    if (state == FirstOpenSetup.UNDECIDED) {
      try {
        PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
        SharedPreferences notes = getSharedPreferences(ReleaseNotes.PREFS, MODE_PRIVATE);
        long handled = notes.getLong(ReleaseNotes.HANDLED_VERSION, 0L);
        state = FirstOpenSetup.resolve(state, info.firstInstallTime, info.lastUpdateTime, handled);
        // This is onboarding, not an upgrade. Only suppress notes for the initial version.
        if (state == FirstOpenSetup.PENDING)
          notes.edit().putLong(ReleaseNotes.HANDLED_VERSION, info.getLongVersionCode()).apply();
        firstOpenPrefs.edit().putInt("state", state)
            .putBoolean("choose_home_city", state == FirstOpenSetup.PENDING).apply();
      } catch (PackageManager.NameNotFoundException unavailable) {
        return;
      }
    }
    firstOpenPending = state == FirstOpenSetup.PENDING;
  }

  private FirstOpenSetup.Step firstOpenStep() {
    return FirstOpenSetup.step(firstOpenPending,
        firstOpenPrefs != null && firstOpenPrefs.getBoolean("choose_home_city", false),
        savedHomeCity() != null, flag(FirstOpenSetup.READING_PRESET_SELECTED, false));
  }

  private boolean needsFirstCity() {
    return firstOpenStep() == FirstOpenSetup.Step.CITY;
  }

  private void showFirstOpenStep() {
    switch (firstOpenStep()) {
      case CITY: showHomeCityPicker(null, true); break;
      case READING: showFirstReadingPreset(); break;
      case PERMISSIONS: showFirstOpenSetup(); break;
      case NONE: break;
    }
  }

  private static final String REPLAY_SETUP_CONTROL = "replayFirstOpenSetup";

  private void showSetupReplay() {
    View opener = body == null ? null : body.findViewWithTag(REPLAY_SETUP_CONTROL);
    int openerViewportTop = opener == null || scroll == null ? 0 : opener.getTop() - scroll.getScrollY();
    boolean openerKeyboardFocus = opener != null && opener.isFocused();
    boolean openerSpokenFocus = opener != null && opener.isAccessibilityFocused();
    String[] titles = {"都市を選ぶ", "日本語のレベル", "権限と連携"};
    String[] readings = {"としをえらぶ", "にほんごのれべる", "けんげんとれんけい"};
    String[] guides = {"Choose your city", "Japanese reading level", "Permissions and integrations"};
    CharSequence[] choices = new CharSequence[titles.length];
    for (int i = 0; i < titles.length; i++) choices[i] = titles[i] + " · " + guides[i];
    showConsole(dialogBuilder().returnFocusTo(opener)
        .setMessage("設定した内容はそのままです。変更したい項目を選んでください。\n\n"
            + "Review the first-time setup. Nothing changes unless you select a new option.")
        .inspectListItems((row, index) ->
            explainLabel(row, titles[index], readings[index], guides[index]))
        .setItems(choices, (dialog, index) -> {
          if (index == 0) showHomeCityPicker(opener, savedHomeCity(), false,
              openerKeyboardFocus, () -> renderAfterSetupReplayChange(opener, openerViewportTop,
                  openerKeyboardFocus, openerSpokenFocus));
          else if (index == 1) showReplayReadingPreset(opener, openerViewportTop,
              openerKeyboardFocus, openerSpokenFocus);
          else if (index == 2) openSettingsTopic(4);
        })
        .setNegativeButton("閉じる · Close", null), "初回設定を見直す · Review first-time setup");
  }

  private void showReplayReadingPreset(View opener, int openerViewportTop,
      boolean openerKeyboardFocus, boolean openerSpokenFocus) {
    FirstOpenSetup.ReadingPreset[] presets = FirstOpenSetup.ReadingPreset.values();
    CharSequence[] choices = new CharSequence[presets.length + 1];
    String language = get("language", "ruby");
    boolean simpleGreeting = flag("simpleGreeting", false);
    for (int i = 0; i < presets.length; i++) {
      FirstOpenSetup.ReadingPreset preset = presets[i];
      boolean current = preset.language.equals(language) && preset.simpleGreeting == simpleGreeting;
      choices[i] = (current ? "✓ " : "") + preset.label;
    }
    choices[presets.length] = "現在の設定を使う · Keep current settings";
    showConsole(dialogBuilder().returnFocusTo(opener)
        .setMessage("Choose help for Japanese menus. Your reading content stays the same.")
        .setItems(choices, (dialog, index) -> {
          if (index >= presets.length) return;
          FirstOpenSetup.ReadingPreset preset = presets[index];
          if (preset.language.equals(language) && preset.simpleGreeting == simpleGreeting) return;
          prefs.edit().putString("language", preset.language)
              .putBoolean("simpleGreeting", preset.simpleGreeting).apply();
          renderAfterSetupReplayChange(opener, openerViewportTop,
              openerKeyboardFocus, openerSpokenFocus);
        })
        .setNegativeButton("閉じる · Close", null), "日本語のレベル · Japanese reading level");
  }

  private void renderAfterSetupReplayChange(View opener, int top,
      boolean keyboardFocus, boolean spokenFocus) {
    if (opener == null) {
      render();
      return;
    }
    // The old absolute offset is not meaningful when labels change height.
    // Let the opener anchor be this render's only viewport restoration.
    renderingSetupReplayReturn = true;
    try { render(); }
    finally { renderingSetupReplayReturn = false; }
    restoreSetupReplayOpener(top, keyboardFocus, spokenFocus);
  }

  private boolean renderingSetupReplayReturn;

  private void restoreSetupReplayOpener(int top, boolean keyboardFocus, boolean spokenFocus) {
    ScrollView viewport = scroll;
    LinearLayout overview = body;
    View opener = overview == null ? null : overview.findViewWithTag(REPLAY_SETUP_CONTROL);
    if (viewport == null || opener == null || !viewport.isAttachedToWindow()) return;
    View initialFocus = getCurrentFocus();
    long input = searchRestoreTouch;
    ViewTreeObserver observer = viewport.getViewTreeObserver();
    observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override public boolean onPreDraw() {
        if (observer.isAlive()) observer.removeOnPreDrawListener(this);
        if (viewport != scroll || overview != body || !opener.isAttachedToWindow()
            || !active || !hasWindowFocus() || !"settings".equals(page) || settingsTopic >= 0
            || expanding || LauncherDialog.isShowing(MainActivity.this)
            || searchRestoreTouch != input) return true;
        viewport.scrollTo(0, opener.getTop() - top);
        if (!opener.getLocalVisibleRect(new Rect())) return true;
        if (spokenFocus && LauncherDialog.touchExploration(MainActivity.this)) {
          if (LauncherDialog.focusedAccessibilityChild(root, new Rect()) == null)
            opener.performAccessibilityAction(
                android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        } else if (keyboardFocus && !viewport.isInTouchMode() && opener.isFocusable()
            && (getCurrentFocus() == null || getCurrentFocus() == initialFocus)) {
          opener.requestFocus();
          viewport.scrollTo(0, opener.getTop() - top);
        }
        return true;
      }
    });
  }

  private void showFirstReadingPreset() {
    FirstOpenSetup.ReadingPreset[] presets = FirstOpenSetup.ReadingPreset.values();
    CharSequence[] labels = new CharSequence[presets.length + 1];
    for (int i = 0; i < presets.length; i++) labels[i] = presets[i].label;
    // Keep the skip action in the same measured ScrollView so it never receives a zero-height
    // pinned footer on a small window or at large font sizes.
    labels[presets.length] = "Keep defaults";
    showConsole(dialogBuilder()
        .setMessage("Choose help for Japanese menus. Reading content stays the same. You can switch anytime in Settings.")
        .setItems(labels, (d, index) ->
            finishFirstReadingPreset(index == presets.length ? null : presets[index])),
        "日本語のレベル · Japanese reading level");
  }

  private void finishFirstReadingPreset(FirstOpenSetup.ReadingPreset preset) {
    SharedPreferences.Editor choice = prefs.edit()
        .putBoolean(FirstOpenSetup.READING_PRESET_SELECTED, true);
    if (preset != null) {
      choice.putString("language", preset.language)
          .putBoolean("simpleGreeting", preset.simpleGreeting);
    }
    choice.apply();
    render();
    scheduleReleaseNotes();
  }

  private void showHomeCityPicker(View opener, boolean firstRun) {
    showHomeCityPicker(opener, savedHomeCity(), firstRun, false, null);
  }

  private void showHomeCityPicker(View opener, HomeWeather.City selected, boolean firstRun,
      boolean replayKeyboardFocus, Runnable replayRender) {
    List<HomeWeather.City> cities = ClockCityOrder.ALL;
    String[] names = new String[cities.size()];
    for (int i = 0; i < cities.size(); i++) {
      HomeWeather.City city = cities.get(i);
      names[i] = (city == selected ? "✓ " : "") + city.japanese + " · " + city.english;
    }
    LauncherDialog.Builder dialog = dialogBuilder().recycleChoiceRows()
        .setMessage("Choose the city for your Home clock and weather. Tokyo stays available for comparison. No GPS needed.")
        .inspectListItems((row, index) -> {
          HomeWeather.City city = cities.get(index);
          explainLabel(row, city.japanese, city.reading, city.english);
        })
        .setItems(names, (d, index) -> {
          HomeWeather.City city = cities.get(index);
          // An unset city is distinct from Atlanta and still saves.
          if (replayRender != null && city == savedHomeCity()) return;
          put(HomeWeather.City.HOME_PREF, city.id);
          if (replayRender == null) render();
          else replayRender.run();
          scheduleReleaseNotes();
        });
    if (!firstRun) dialog.returnFocusTo(opener).setNegativeButton("Cancel", null);
    if (replayKeyboardFocus) dialog.returnKeyboardFocusTo(opener);
    showConsole(dialog, "都市を選ぶ · Choose your city");
  }

  private void showFirstOpenSetup() {
    LinearLayout panel = col();
    panel.setPadding(dp(4), dp(10), dp(4), dp(4));
    panel.addView(text("Choose what to enable. You can use Hikoboshi without granting access.",
        15, fg), lp(-1, -2));

    TextView defaultHome = firstOpenAction(panel, "ホームアプリ · Default Home app",
        "Use Hikoboshi when you press Home. You can switch back in Android Settings.",
        "Set as default Home", this::chooseHome);
    TextView playback = firstOpenAction(panel, "再生 · Media controls",
        "Optional. Android notification access lets Hikoboshi display and control active media in the dock.",
        "Open notification access", this::mediaSettings);
    TextView anki = AnkiExport.available(this)
        ? firstOpenAction(panel, "AnkiDroid",
            "Optional. Allow access to the card database for direct export. TSV export works without access.",
            "Allow AnkiDroid access", this::requestAnkiSetupAccess)
        : null;
    gap(panel, 12);
    panel.addView(text("Change these later in Settings → Permissions and integrations.", 13, fg),
        lp(-1, -2));

    refreshFirstOpenActions = () -> {
      updateFirstOpenAction(defaultHome, "Set as default Home", "Already your Home app", holdsHome());
      updateFirstOpenAction(playback, "Open notification access", "Notification access enabled",
          notificationAccess());
      if (anki != null) updateFirstOpenAction(anki, "Allow AnkiDroid access", "AnkiDroid access enabled",
          checkSelfPermission(AnkiExport.permission(this)) == PackageManager.PERMISSION_GRANTED);
    };
    refreshFirstOpenActions.run();
    firstOpenDialog = showConsole(dialogBuilder().setView(panel).pinActions()
        .onUserDismiss(this::finishFirstOpenSetup)
        .setPositiveButton("Continue to Hikoboshi", null), "初回設定 · First-time setup");
  }

  private TextView firstOpenAction(LinearLayout panel, String title, String description,
      String actionLabel, Runnable action) {
    gap(panel, 12);
    TextView heading = text(title, 16, fg);
    heading.setAccessibilityHeading(true);
    panel.addView(heading, lp(-1, -2));
    panel.addView(text(description, 14, fg), lp(-1, -2));
    gap(panel, 5);
    TextView control = button(actionLabel, "", description, action);
    panel.addView(control, lp(-1, -2));
    return control;
  }

  private void updateFirstOpenAction(TextView control, String request, String granted, boolean enabled) {
    String label = enabled ? "✓ " + granted : request;
    if (!label.contentEquals(control.getText())) {
      control.setText(label);
      control.setContentDescription(label);
    }
    control.setEnabled(!enabled);
  }

  private void requestAnkiSetupAccess() {
    if (!AnkiExport.available(this)) {
      toast("AnkiDroid is not installed. TSV export is still available.");
      return;
    }
    String permission = AnkiExport.permission(this);
    if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED)
      requestPermissions(new String[] {permission}, REQUEST_ANKI_SETUP);
  }

  private void finishFirstOpenSetup() {
    firstOpenPending = false;
    firstOpenDialog = null;
    refreshFirstOpenActions = null;
    firstOpenPrefs.edit().putInt("state", FirstOpenSetup.COMPLETE).apply();
  }

  private LauncherDialog.Builder dialogBuilder() {
    return dialogBuilder(() -> handler.post(() -> {
      renderAppCatalogIfNeeded();
      scheduleReleaseNotes();
      maybeShowBackupPreview();
    }));
  }

  private LauncherDialog.Builder dialogBuilder(Runnable onDismiss) {
    return new LauncherDialog.Builder(this, root, onDismiss)
        .setTypeface(uiTypeface).setNeonOutline(!lightNavigation).setActionFeedback(this::queueHaptic)
        .inspectActions(this::inspectMenuAction).inspectHeading(this::inspectDialogHeading);
  }

  private void inspectDialogHeading(View heading, CharSequence label) {
    switch (label.toString()) {
      case "編集": explainLabel(heading, "編集", "へんしゅう", "Edit this app’s name, reading, or shortcut."); break;
      case "アプリの名前": explainLabel(heading, "アプリの名前", "アプリのなまえ", "App name"); break;
      case "辞書": explainLabel(heading, "辞書", "じしょ", "Dictionary"); break;
      case "学ぶ": explainLabel(heading, "学ぶ", "まなぶ", "Study apps"); break;
      case "読む": explainLabel(heading, "読む", "よむ", "Reading apps"); break;
      case "アンキへ書き出す":
        explainLabel(heading, "アンキへ書き出す", "アンキへかきだす", "Export to Anki"); break;
      case "バックアップを復元":
        explainLabel(heading, "バックアップを復元", "バックアップをふくげん", "Restore a backup"); break;
      case "ご挨拶 · Greeting":
        explainLabel(heading, "ご挨拶", "ごあいさつ", "Greeting"); break;
      case "彦星 · 使い方":
        explainLabel(heading, "使い方", "つかいかた", "How to use Hikoboshi"); break;
      default: break;
    }
  }

  private void inspectMenuAction(View option, CharSequence label) {
    MenuOptionGlossary.Entry help = MenuOptionGlossary.lookup(label);
    if (help != null) inspectSetting(option, label.toString(), help.reading, help.english);
  }

  private TextView inspectableMenuButton(String japanese, String reading, String english, Runnable tap) {
    return explainLabel(button(japanese, reading, english, tap), japanese, reading, english);
  }

  private LauncherDialog showConsole(LauncherDialog.Builder builder, String title) {
    if (searchKanaPanel != null) invalidateSearchKeyboardInput();
    return builder.setTitle(title).create().show(dialogueTop(), well, edge, fg, accent, motion());
  }

  private void definition(View anchor, String k, String r, String m) {
    if (k == null || k.isEmpty()) return;
    if (r == null) r = "";
    Lexicon.Word word = Lexicon.get(k);
    if (m != null && !m.isEmpty() && !m.equals(k)) {
      if (!r.isEmpty() && word == null) word = new Lexicon.Word(k, r, m, "");
    } else if (word != null) {
      m = word.meaning;
    }
    definition(anchor, k, r, m, word);
  }

  private void definition(View anchor, Lexicon.Word w) {
    definition(anchor, w, null);
  }

  private void definition(View anchor, Lexicon.Word w, Runnable savedStateChanged) {
    definition(anchor, w.kanji, w.kana, w.meaning, w, savedStateChanged, true);
  }

  private void definition(View anchor, String k, String r, String m, Lexicon.Word word) {
    definition(anchor, k, r, m, word, null, false);
  }

  private void definition(View anchor, String k, String r, String m, Lexicon.Word word,
      Runnable savedStateChanged, boolean copyWord) {
    definition(anchor, k, r, m, word, savedStateChanged, copyWord, false);
  }

  private void definition(View anchor, String k, String r, String m, Lexicon.Word word,
      Runnable savedStateChanged, boolean copyWord, boolean quickReview) {
    definition(anchor, k, r, m, word, savedStateChanged, copyWord, quickReview, null);
  }

  private void definition(View anchor, String k, String r, String m, Lexicon.Word word,
      Runnable savedStateChanged, boolean copyWord, boolean quickReview, Runnable openPastedReader) {
    if (anchor == null || !anchor.isAttachedToWindow() || k == null) return;
    if (r == null) r = "";
    LinearLayout panel = col();
    panel.setPadding(dp(23), dp(6), dp(23), dp(12));
    if (!r.isEmpty() && !r.equals(k)) panel.addView(text(r, 15, accent));
    panel.addView(text(k, 26, fg));
    boolean already = word != null && savedWords.isSaved(word);
    if (already) {
      gap(panel, 6);
      TextView saved;
      if (copyWord && !quickReview) {
        saved = button("保存済み", "ほぞんずみ", "Find this word in Saved Words",
            () -> jumpToSavedWord(word));
        saved.setText("✓ " + show("保存済み", "ほぞんずみ") + " ›");
        saved.setContentDescription("保存済み · Find this exact word in Saved Words");
        inspectSetting(saved, "保存済み", "ほぞんずみ", "Already saved. Tap to find this word in Saved Words.");
      } else {
        saved = glossText("✓ 保存済み", "ほぞんずみ", "Already in Saved Words.", 13, accent);
        saved.setContentDescription("保存済み · Already in Saved Words");
      }
      panel.addView(saved, lp(-1, -2));
    }
    gap(panel, 8);
    if (m != null) panel.addView(text(m, 16, fg));
    if (word != null && !word.example.isEmpty()) {
      gap(panel, 9);
      panel.addView(text(annotate(word.example), 16, muted));
    }
    if (openPastedReader != null) {
      gap(panel, 10);
      panel.addView(inspectableMenuButton("文章を調べる", "ぶんしょうをしらべる",
          "Look up words in pasted text", openPastedReader), lp(-1, 48));
    }
    if (copyWord) addWordCopyActions(panel, k, r);
    if (copyWord && !quickReview && word != null && !word.kana.isEmpty()) {
      gap(panel, 8);
      panel.addView(inspectableMenuButton("Renshuuに送る", "れんしゅうにおくる", "Send to Renshuu",
          () -> startRenshuuExport(panel, word.kanji, word.kana)), lp(-1, -2));
    }
    ScrollView box = new ScrollView(this);
    box.setFillViewport(true);
    box.addView(panel);
    LauncherDialog.Builder dialog = dialogBuilder().returnFocusTo(anchor).allowNested().setView(box)
        .setNegativeButton("閉じる", null);
    // The Close button in a meaning-only sheet only closes, so help never recurses into itself.
    if (word == null) dialog.inspectActions(null).inspectHeading(null);
    if (word != null) {
      if (!quickReview) dialog.setPositiveButton(already ? "保存を解除" : "保存", (d, which) -> {
        if (savedWords.set(word, !already)) {
          sound("complete");
          toast(already ? "保存を解除しました" : "保存しました");
        }
        if (page.equals("vocab")) render();
        else if (savedStateChanged != null) savedStateChanged.run();
      });
      String key = word.kanji + "|" + word.kana;
      boolean familiar = known(key);
      dialog.setNeutralButton(familiar ? "読みを表示" : "読める", (d, which) -> {
        Set<String> keys = new HashSet<>(stringSet("known", Collections.emptySet()));
        if (familiar) keys.remove(key);
        else keys.add(key);
        prefs.edit().putStringSet("known", keys).apply();
        sound("complete");
        if (!quickReview) render();
      });
    }
    showConsole(dialog, word == null ? "ことばの案内" : "辞書");
  }

  private interface RenshuuWork<T> { T run() throws java.io.IOException, RenshuuClient.Failure; }

  private <T> void runRenshuu(RenshuuWork<T> work,
      java.util.function.Consumer<T> success, boolean sending) {
    if (renshuuBusy) { toast("A Renshuu action is already in progress."); return; }
    renshuuBusy = true;
    renshuuIo.execute(() -> {
      T result = null;
      String error = null;
      try {
        result = work.run();
      } catch (RenshuuClient.Failure failure) {
        switch (failure.reason) {
          case AUTH: case FORBIDDEN: error = "Check your Renshuu API key in Settings."; break;
          case RATE_LIMITED: error = "Renshuu's API limit was reached. Try later."; break;
          case NOT_FOUND: error = "That Renshuu destination is no longer available."; break;
          case SEARCH_LIMIT: error = "Too many Renshuu matches to confirm the exact word."; break;
          case UNKNOWN_WRITE: error = "Renshuu did not confirm the send. Check the destination before retrying."; break;
          default: error = sending ? "Renshuu did not confirm the send. Check the destination before retrying."
              : "Couldn't reach or read Renshuu."; break;
        }
      } catch (java.io.IOException failure) {
        error = "Couldn't use the Renshuu key. Reconnect in Settings if this continues.";
      } catch (RuntimeException failure) {
        error = sending ? "Renshuu did not confirm the send. Check the destination before retrying."
            : "Couldn't complete the Renshuu action.";
      }
      final T value = result;
      final String message = error;
      handler.post(() -> {
        renshuuBusy = false;
        if (!active || isDestroyed() || isFinishing()) return;
        if (message != null) toast(message);
        else success.accept(value);
      });
    });
  }

  private void showRenshuuSettings() {
    EditText key = input("Renshuu API key");
    key.setSaveEnabled(false);
    key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    key.setInputType(android.text.InputType.TYPE_CLASS_TEXT
        | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
    key.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        | android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
    key.setSingleLine(true);
    key.setContentDescription("Renshuu API key");
    showConsole(dialogBuilder().allowNested().setView(key)
        .setMessage("Get a personal key in Renshuu → Tools → Renshuu API. Hikoboshi stores it on this device and contacts Renshuu only when you preview an import or send a word.")
        .setNegativeButton("Cancel", null)
        .setNeutralButton("Disconnect", (d, which) -> {
          key.setText("");
          showConsole(dialogBuilder().allowNested()
              .setMessage("Remove the Renshuu key from this device? Words already sent to Renshuu stay there.")
              .setNegativeButton("Cancel", null).setPositiveButton("Remove key", (confirm, button) ->
                  runRenshuu(() -> { new RenshuuKeyStore(this).clear(); return true; },
                      done -> toast("Renshuu disconnected."), false)), "Disconnect Renshuu");
        })
        .validatePositiveButton(() -> {
          if (RenshuuKeyStore.validToken(key.getText().toString().trim())) return true;
          key.setError("Enter a valid Renshuu API key.");
          return false;
        })
        .setPositiveButton("Save key", (d, which) -> {
          String value = key.getText().toString().trim();
          key.setText("");
          runRenshuu(() -> { new RenshuuKeyStore(this).save(value); return true; },
              done -> toast("Renshuu key saved on this device."), false);
        }), "Renshuu連携 · Renshuu integration");
  }

  private boolean ownsRenshuuImport(View opener, LinearLayout owner, long lease) {
    return active && screenInteractive && !isDestroyed() && !isFinishing()
        && lease == updateForegroundLease && body == owner && page.equals("settings")
        && settingsTopic == 4 && !expanding && opener.isAttachedToWindow();
  }

  private void previewRenshuuKnownWords(View opener) {
    if (renshuuBusy) { toast("A Renshuu action is already in progress."); return; }
    LinearLayout owner = body;
    long lease = updateForegroundLease;
    if (!ownsRenshuuImport(opener, owner, lease)) return;
    java.util.concurrent.atomic.AtomicBoolean closed = new java.util.concurrent.atomic.AtomicBoolean();
    LauncherDialog loading = showConsole(dialogBuilder(() -> closed.set(true))
        .setMessage("習熟度を確認しています。\nChecking Renshuu mastery. Nothing is being imported yet.")
        .returnFocusTo(opener).pinActions().setNegativeButton("中止 · Cancel", null),
        "Renshuuの読み込み · Preview Renshuu import");
    if (!loading.isTopPresented()) return;
    renshuuBusy = true;
    renshuuIo.execute(() -> {
      Set<String> entries = null;
      String error = null;
      final long deadline = android.os.SystemClock.elapsedRealtime() + 45_000;
      java.util.function.BooleanSupplier stale = () -> closed.get() || lease != updateForegroundLease
          || android.os.SystemClock.elapsedRealtime() >= deadline;
      try {
        if (!stale.getAsBoolean()) {
          String token = new RenshuuKeyStore(this).read();
          if (!stale.getAsBoolean()) {
            if (token == null || token.isEmpty()) error = "Save your Renshuu API key first in Permissions.";
            else entries = new RenshuuClient().knownWordsPreview(token, 90, stale);
          }
        }
      } catch (RenshuuClient.Failure failure) {
        if (failure.reason == RenshuuClient.Reason.AUTH || failure.reason == RenshuuClient.Reason.FORBIDDEN)
          error = "Check your Renshuu API key in Permissions.";
        else if (failure.reason == RenshuuClient.Reason.RATE_LIMITED)
          error = "Renshuu's API limit was reached. Wait before trying again.";
        else if (android.os.SystemClock.elapsedRealtime() >= deadline)
          error = "The preview timed out. No words were imported.";
        else error = "Couldn't read the complete preview. No words were imported.";
      } catch (java.io.IOException | RuntimeException unavailable) {
        error = "Couldn't open the Renshuu preview. No words were imported.";
      }
      final Set<String> preview = entries;
      final String message = error;
      handler.post(() -> {
        renshuuBusy = false;
        if (closed.get() || !loading.isPresented()) return;
        if (!loading.isTopPresented()) {
          // A covered dialog must not dismiss through the newer layer or seize its focus.
          // It becomes a cancelable terminal notice if revealed; the preview is discarded.
          loading.replacePresentedMessage("確認を中止しました。\n"
              + "Preview closed. Nothing was imported. Close this notice and try again.");
          return;
        }
        if (!ownsRenshuuImport(opener, owner, lease)) {
          loading.dismiss();
          return;
        }
        loading.dismiss();
        if (message != null) { toast(message); return; }
        confirmRenshuuKnownWords(opener, owner, lease, preview);
      });
    });
  }

  private void confirmRenshuuKnownWords(View opener, LinearLayout owner, long lease,
      Set<String> preview) {
    if (preview == null || !ownsRenshuuImport(opener, owner, lease)) return;
    Set<String> before = new HashSet<>(stringSet("known", Collections.emptySet()));
    Set<String> merged = RenshuuKnownWords.mergeWithinLimit(before, preview, LocalBackup.MAX_SET_ENTRIES);
    if (merged == null) {
      toast("This would exceed the 5,000 known-word limit. No words were imported.");
      return;
    }
    int newCount = merged.size() - before.size();
    List<String> examples = RenshuuKnownWords.newExamples(before, preview);
    int alreadyKnownCount = preview.size() - newCount;
    String summary = "新規 " + newCount + " 語・既知 " + alreadyKnownCount + " 語"
        + "\n" + newCount + " new · " + alreadyKnownCount + " already marked known."
        + "\n\nRenshuuの平均習熟度が90%以上の単語が対象です。"
        + "\nRenshuu average mastery of 90% or higher. This is not the lightbulb-known list."
        + (examples.isEmpty() ? "" : "\n新しく追加される例 · Examples of new marks\n"
            + String.join("\n", examples))
        + "\n\n一部のラベルや例文では、既知語のふりがなを省きます。"
        + "\nMatching words can lose furigana in some labels and examples."
        + "\nThis does not add entries to Saved Words, change furigana on pasted Reader passages, "
        + "remove existing known marks, or change Renshuu.";
    LauncherDialog.Builder confirmation = dialogBuilder().setMessage(summary).pinActions()
        .returnFocusTo(opener).setNegativeButton(newCount == 0 ? "閉じる · Close" : "中止 · Cancel", null);
    if (newCount > 0) confirmation.setPositiveButton("追加 · Import " + newCount, (dialog, which) ->
        applyRenshuuKnownWords(opener, owner, lease, before, merged, newCount));
    showConsole(confirmation, "既知語を取り込む · Import known words");
  }

  private void applyRenshuuKnownWords(View opener, LinearLayout owner, long lease, Set<String> before,
      Set<String> merged, int count) {
    if (!ownsRenshuuImport(opener, owner, lease) || renshuuBusy) return;
    Map<String, Object> snapshot = LocalBackup.backupSnapshot(prefs);
    Object known = snapshot.get("known");
    if (!before.equals(known == null ? Collections.emptySet() : known)) {
      toast("Known words changed. Preview again before importing.");
      return;
    }
    java.util.concurrent.atomic.AtomicBoolean closed = new java.util.concurrent.atomic.AtomicBoolean();
    LauncherDialog checking = showConsole(dialogBuilder(() -> closed.set(true))
        .setMessage("バックアップの容量を確認しています。\nChecking backup size. Nothing has been imported.")
        .returnFocusTo(opener).pinActions().setNegativeButton("中止 · Cancel", null),
        "既知語を取り込む · Import known words");
    if (!checking.isTopPresented()) return;
    renshuuBusy = true;
    try {
      renshuuIo.execute(() -> {
        String error = null;
        if (!closed.get() && lease == updateForegroundLease) {
          try {
            LocalBackup.validateKnownReplacement(snapshot, merged, java.time.Instant.now());
          } catch (LocalBackup.TooLarge sizeLimit) {
            error = "This import would exceed Hikoboshi’s backup limit. No words were imported; existing data is unchanged.";
          } catch (org.json.JSONException | RuntimeException invalid) {
            error = "Couldn’t validate the backup. No words were imported.";
          }
        }
        String outcome = error;
        handler.post(() -> {
          renshuuBusy = false;
          if (closed.get() || !checking.isPresented()) return;
          if (!checking.isTopPresented()) {
            checking.replacePresentedMessage("取り込みを中止しました。\nImport canceled. No words were added.");
            return;
          }
          checking.dismiss();
          if (!ownsRenshuuImport(opener, owner, lease)) return;
          if (outcome != null) { toast(outcome); return; }
          boolean changed;
          synchronized (MemoTimeline.LOCK) {
            changed = snapshot.equals(LocalBackup.backupSnapshot(prefs));
            if (changed) prefs.edit().putStringSet("known", new HashSet<>(merged)).apply();
          }
          if (!changed) { toast("Backup data changed. Preview again before importing."); return; }
          toast("Marked " + count + " words known.");
        });
      });
    } catch (java.util.concurrent.RejectedExecutionException stopped) {
      renshuuBusy = false;
      checking.dismiss();
    }
  }

  private static final class RenshuuPreview {
    final RenshuuContract.Match match;
    final List<RenshuuClient.Choice> destinations;
    RenshuuPreview(RenshuuContract.Match match, List<RenshuuClient.Choice> destinations) {
      this.match = match;
      this.destinations = destinations;
    }
  }

  private void startRenshuuExport(View opener, String spelling, String reading) {
    runRenshuu(() -> {
      String key = new RenshuuKeyStore(this).read();
      if (key == null) return null;
      RenshuuClient client = new RenshuuClient();
      RenshuuContract.Match match = RenshuuContract.match(spelling, reading, client.search(key, spelling));
      ArrayList<RenshuuClient.Choice> choices = new ArrayList<>();
      if (match.status == RenshuuContract.Status.UNIQUE) {
        choices.addAll(client.lists(key));
        choices.addAll(client.schedules(key));
      }
      return new RenshuuPreview(match, choices);
    }, preview -> {
      if (!opener.isAttachedToWindow()) return;
      if (preview == null) { showRenshuuSettings(); return; }
      if (preview.match.status != RenshuuContract.Status.UNIQUE) {
        toast(preview.match.status == RenshuuContract.Status.AMBIGUOUS
            ? "Multiple exact Renshuu matches. Nothing was sent."
            : "No Renshuu match for both spelling and reading. Nothing was sent.");
        return;
      }
      if (preview.destinations.isEmpty()) { toast("No vocabulary lists or schedules in Renshuu."); return; }
      CharSequence[] labels = new CharSequence[preview.destinations.size()];
      for (int i = 0; i < labels.length; i++) {
        RenshuuClient.Choice choice = preview.destinations.get(i);
        labels[i] = (choice.destination.kind == RenshuuContract.Kind.LIST ? "List: " : "Schedule: ")
            + choice.title;
      }
      showConsole(dialogBuilder().allowNested().setMessage(spelling + " · " + reading)
          .setItems(labels, (dialog, index) -> {
            RenshuuClient.Choice target = preview.destinations.get(index);
            showConsole(dialogBuilder().allowNested()
                .setMessage("Send " + spelling + " (" + reading + ") to " + labels[index] + "?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Send word", (confirm, which) ->
                    runRenshuu(() -> {
                      String key = new RenshuuKeyStore(this).read();
                      if (key == null) throw new java.io.IOException();
                      return new RenshuuClient().export(key, preview.match.wordId, target.destination);
                    }, status -> toast(status == RenshuuClient.ExportStatus.ALREADY_PRESENT
                        ? "Already in that Renshuu destination." : "Sent to Renshuu."), true)),
                "Confirm Renshuu export");
          }).setNegativeButton("Cancel", null), "Choose a Renshuu destination");
    }, false);
  }

  private void addWordCopyActions(LinearLayout panel, String spelling, String reading) {
    gap(panel, 12);
    boolean separateReading = !reading.isEmpty() && !reading.equals(spelling);
    boolean sideBySide = separateReading && contentWidth() >= 320
        && getResources().getConfiguration().fontScale < 1.25f;
    LinearLayout actions = sideBySide ? row() : col();
    actions.addView(wordCopyButton("単語をコピー", "たんごをコピー", "Copy Japanese word", spelling),
        sideBySide ? new LinearLayout.LayoutParams(0, -2, 1f) : lp(-1, -2));
    if (separateReading) {
      gap(actions, 6);
      actions.addView(wordCopyButton("読みをコピー", "よみをコピー", "Copy Japanese reading", reading),
          sideBySide ? new LinearLayout.LayoutParams(0, -2, 1f) : lp(-1, -2));
    }
    panel.addView(actions, lp(-1, -2));
  }

  private TextView wordCopyButton(String title, String reading, String english, String value) {
    TextView copy = button(title, reading, english, () -> copyWordText(english, value));
    copy.setContentDescription(title + " · " + english);
    return inspectSetting(copy, title, reading, english + " to the clipboard.");
  }

  private void copyWordText(String label, String value) {
    try {
      android.content.ClipboardManager clipboard = getSystemService(android.content.ClipboardManager.class);
      if (clipboard != null) {
        clipboard.setPrimaryClip(ClipData.newPlainText(label, value));
        sound("complete");
        // Android 13 and later already display a system preview on clipboard writes.
        if (Build.VERSION.SDK_INT < 33) toast("コピーしました · Copied");
        return;
      }
    } catch (SecurityException | IllegalStateException unavailable) {
      // A device policy or a lost window may make the clipboard unavailable.
    }
    toast("コピーできませんでした · Couldn't copy");
  }

  private boolean known(String key) {
    return stringSet("known", Collections.emptySet()).contains(key);
  }

  private void toast(String text) {
    Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
  }

  private void wordRow(LinearLayout parent, Lexicon.Word w, boolean initial) {
    wordRow(parent, w, initial, null, null);
  }

  private View wordRow(LinearLayout parent, Lexicon.Word w, boolean initial, Set<String> stars,
      java.util.function.Consumer<Boolean> onStarChanged) {
    return wordRow(parent, w, initial, stars, onStarChanged, null);
  }

  private View wordRow(LinearLayout parent, Lexicon.Word w, boolean initial, Set<String> stars,
      java.util.function.Consumer<Boolean> onStarChanged, JishoDesk desk) {
    LinearLayout line = row();
    line.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout info = desk == null ? label(w.kanji, w.kana, 19)
        : label(w.kanji, w.kana, 19, desk.ink, desk.muted, null);
    TextView meaning = text(w.meaning, 13, desk == null ? muted : desk.muted);
    meaning.setMaxLines(2);
    meaning.setEllipsize(TextUtils.TruncateAt.END);
    info.addView(meaning, lp(-1, -2));
    line.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
    if (stars != null) {
      // On Saved Words, membership is already implied. Leave room for the word and its star.
      String description = w.kanji + (w.kana.isEmpty() || w.kana.equals(w.kanji) ? "" : " · " + w.kana)
          + (w.meaning.isEmpty() ? "" : " · " + w.meaning);
      String state = "保存済み · Saved word";
      if (Build.VERSION.SDK_INT >= 30) {
        info.setContentDescription(description);
        info.setStateDescription(state);
      } else info.setContentDescription(description + " · " + state);
      TextView star = fitText("", 20, 14, 1, fg);
      star.setGravity(Gravity.CENTER);
      String identity = SavedWordIndex.starIdentity(w);
      press(star, () -> {
        boolean select = !stars.contains(identity);
        if (!savedWords.setStarred(w, select)) return;
        sound("complete");
        if (select) stars.add(identity);
        else stars.remove(identity);
        if (reviewStarredOnly && !select) render();
        else {
          updateWordStar(star, w, select);
          if (onStarChanged != null) onStarChanged.accept(select);
        }
      }, "", null, null, null);
      updateWordStar(star, w, stars.contains(identity));
      LinearLayout.LayoutParams starBounds = lp(48, 48);
      starBounds.setMarginStart(dp(6));
      line.addView(star, starBounds);
    }
    TextView save = stars == null ? createWordSaveControl(w, initial) : null;
    if (save != null) {
      LinearLayout.LayoutParams saveBounds = lp(48, 48);
      saveBounds.setMarginStart(dp(6));
      line.addView(save, saveBounds);
    }
    line.setPaddingRelative(desk == null ? 0 : dp(11), dp(8), desk == null ? 0 : dp(8), dp(8));
    if (desk != null) info.setMinimumHeight(dp(48));
    Runnable showWord = () -> definition(info, w, () -> {
      if (save != null && save.isAttachedToWindow())
        updateWordSaveControl(save, w, savedWords.isSaved(w));
    });
    press(info, showWord, "open", null, null, null);
    setExamine(info,
        v -> {
          showWord.run();
          return true;
        });
    parent.addView(line, lp(-1, -2));
    if (desk == null) separator(parent);
    else addJishoRule(parent, desk.rule);
    return info;
  }

  private void updateWordStar(TextView star, Lexicon.Word word, boolean selected) {
    String japanese = selected ? "復習から外す" : "復習に追加";
    String reading = selected ? "ふくしゅうからはずす" : "ふくしゅうについか";
    String english = selected ? "Starred for review. Remove star." : "Star for review";
    star.setText(selected ? "★" : "☆");
    star.setSelected(selected);
    star.setTextColor(selected ? accent : muted);
    star.setBackground(selected ? selectedPlate() : utilityPlate(false));
    star.setContentDescription(word.kanji + " · " + japanese + " · " + english);
    inspectSetting(star, japanese, reading, english);
  }

  private TextView createWordSaveControl(Lexicon.Word word, boolean saved) {
    TextView save = fitText("", 13, 10, 1, fg);
    save.setGravity(Gravity.CENTER);
    press(save, () -> {}, "", null, null, null);
    updateWordSaveControl(save, word, saved);
    return save;
  }

  private void updateWordSaveControl(TextView save, Lexicon.Word word, boolean saved) {
    String japanese = saved ? "保存済み" : "保存";
    String reading = saved ? "ほぞんずみ" : "ほぞん";
    String english = saved ? "Already saved. Open the word's definition to remove it." : "Save word";
    save.setText(saved ? "✓" : show("保存", "ほぞん"));
    // A check is a status, not a hidden remove control.
    save.setOnClickListener(saved ? null : v -> {
      if (savedWords.set(word, true)) sound("complete");
      updateWordSaveControl(save, word, savedWords.isSaved(word));
    });
    save.setClickable(!saved);
    save.setBackground(saved ? null : utilityPlate(true));
    save.setTextColor(saved ? accent : fg);
    save.setContentDescription(word.kanji + " · " + japanese + " · " + english);
    inspectSetting(save, japanese, reading, english);
  }

  private void openQuickReview(View opener, List<Lexicon.Word> stars) {
    List<Lexicon.Word> shuffled = new ArrayList<>(stars);
    Collections.shuffle(shuffled);
    SavedWordIndex.QuickReview session = new SavedWordIndex.QuickReview(shuffled);
    if (session.total == 0) return;
    sound("open");
    LinearLayout panel = col(), card = col();
    TextView progress = text("", 14, muted);
    progress.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    panel.addView(progress, lp(-1, -2));
    gap(panel, 9);
    panel.addView(card, lp(-1, -2));
    drawQuickReviewCard(card, progress, session);
    showConsole(dialogBuilder().returnFocusTo(opener).setView(panel)
        .setNegativeButton("閉じる", null), "1分復習 · Quick review");
  }

  private void drawQuickReviewCard(LinearLayout card, TextView progress, SavedWordIndex.QuickReview session) {
    card.removeAllViews();
    Lexicon.Word word = session.current();
    progress.setText(session.completed() + " / " + session.total + " 語 完了");
    progress.setContentDescription(session.completed() + " of " + session.total + " words complete");
    if (word == null) {
      TextView summary = text("覚えた " + session.gotIt() + " 語\n要復習 " + session.needsPractice() + " 語", 20, fg);
      summary.setContentDescription("Review complete. Got it: " + session.gotIt()
          + ". Still to review: " + session.needsPractice() + ".");
      card.addView(summary, lp(-1, -2));
      return;
    }
    TextView prompt = text(word.kanji, 27, fg);
    prompt.setAccessibilityHeading(true);
    card.addView(prompt, lp(-1, -2));
    gap(card, 8);
    if (!session.revealed()) {
      card.addView(settingsButton("答えを見る", "こたえをみる", "Reveal the reading and meaning", () -> {
        if (session.reveal()) drawQuickReviewCard(card, progress, session);
      }), lp(-1, -2));
    } else {
      for (String answer : SavedWordIndex.reviewAnswer(word, true))
        card.addView(text(answer, 16, fg), lp(-1, -2));
      gap(card, 10);
      card.addView(settingsButton("もう一度", "もういちど", "Again. See this word once more in the session.",
          () -> rateQuickReview(card, progress, session, false)), lp(-1, -2));
      gap(card, 6);
      card.addView(settingsButton("覚えた", "おぼえた", "Got it. Finish this word for this session.",
          () -> rateQuickReview(card, progress, session, true)), lp(-1, -2));
    }
    gap(card, 6);
    TextView details = settingsButton("詳細", "しょうさい", "Open the full definition and answer", () -> {});
    details.setOnClickListener(v -> {
      sound("open");
      definition(v, word.kanji, word.kana, word.meaning, word, null, true, true);
    });
    card.addView(details, lp(-1, -2));
  }

  private void rateQuickReview(LinearLayout card, TextView progress, SavedWordIndex.QuickReview session,
      boolean remembered) {
    if (!session.rate(remembered)) return;
    drawQuickReviewCard(card, progress, session);
    ViewParent ancestor = card.getParent();
    while (ancestor instanceof View && !(ancestor instanceof ScrollView)) ancestor = ancestor.getParent();
    if (ancestor instanceof ScrollView) ((ScrollView) ancestor).scrollTo(0, 0);
  }

  private boolean reviewStarredOnly;
  private String savedWordsQuery = "";
  private static final long SAVED_WORDS_FILTER_DEBOUNCE_MS = 150L;
  private Runnable pendingSavedWordsFilter;
  private long savedWordsFilterDueAt;
  private static final String SAVED_WORD_SEARCH_FIELD = "savedWordsSearch";
  private final Set<String> revealedReviewWords = new HashSet<>();
  private String pendingSavedWordJump;
  private FrameLayout reviewStarUndoHost;
  private View reviewStarUndoNotice;
  private ReviewStarUndo pendingReviewStarUndo;
  private final Runnable expireReviewStarUndo = this::clearReviewStarUndo;

  private static final class ReviewStarUndo {
    final Lexicon.Word word;
    final long expiresAt;
    final boolean revealed;
    boolean announce = true;
    ReviewStarUndo(Lexicon.Word word, long expiresAt, boolean revealed) {
      this.word = word;
      this.expiresAt = expiresAt;
      this.revealed = revealed;
    }
  }

  private void offerReviewStarUndo(Lexicon.Word word, boolean revealed) {
    clearReviewStarUndo();
    android.view.accessibility.AccessibilityManager manager =
        getSystemService(android.view.accessibility.AccessibilityManager.class);
    int duration = manager == null ? 5500 : manager.getRecommendedTimeoutMillis(5500,
        android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT
            | android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS);
    pendingReviewStarUndo = new ReviewStarUndo(word, SystemClock.uptimeMillis() + duration, revealed);
    handler.postDelayed(expireReviewStarUndo, duration);
  }

  private void clearReviewStarUndo() {
    handler.removeCallbacks(expireReviewStarUndo);
    if (reviewStarUndoNotice != null && reviewStarUndoNotice.getParent() instanceof ViewGroup)
      ((ViewGroup) reviewStarUndoNotice.getParent()).removeView(reviewStarUndoNotice);
    reviewStarUndoNotice = null;
    pendingReviewStarUndo = null;
  }

  private void restoreReviewStar(ReviewStarUndo undo) {
    if (pendingReviewStarUndo != undo || SystemClock.uptimeMillis() >= undo.expiresAt) return;
    clearReviewStarUndo();
    // setStarred checks the live saved collection by exact spelling and reading. It never saves.
    if (savedWords.setStarred(undo.word, true)) {
      if (undo.revealed) revealedReviewWords.add(SavedWordIndex.starIdentity(undo.word));
      sound("complete");
      render(); // Normal same-page scroll retention, without jumping the user's viewport.
    } else if (!savedWords.isSaved(undo.word)) {
      toast("その言葉は保存されていません · This word is no longer saved");
    }
  }

  private void showReviewStarUndo() {
    ReviewStarUndo undo = pendingReviewStarUndo;
    if (undo == null || reviewStarUndoHost == null) return;
    if (!reviewStarredOnly || SystemClock.uptimeMillis() >= undo.expiresAt) {
      clearReviewStarUndo();
      return;
    }
    LinearLayout notice = row();
    notice.setGravity(Gravity.CENTER_VERTICAL);
    notice.setClickable(true); // Do not also tap a review item behind the notice.
    notice.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    notice.setPadding(dp(12), dp(4), dp(4), dp(4));
    notice.setBackground(menuSurface(12));
    notice.setElevation(dp(3));
    TextView message = fitText("", 14, 10, 2, fg);
    notice.addView(message, new LinearLayout.LayoutParams(0, -1, 1f));
    gap(notice, 6);
    TextView action = fitText(show("元に戻す", "もとにもどす"), 14, 10, 1, fg);
    action.setGravity(Gravity.CENTER);
    action.setBackground(controlSurface(utilityPlate(true)));
    action.setContentDescription("元に戻す · Undo removing the review star for " + undo.word.kanji);
    press(action, () -> restoreReviewStar(undo), "", null, null, null);
    inspectSetting(action, "元に戻す", "もとにもどす", "Restore this word's review star.");
    notice.addView(action, lp(82, 48));
    FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(
        dp(contentWidth() - 2 * gutter()), dp(56), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
    position.bottomMargin = dp(6);
    reviewStarUndoHost.addView(notice, position);
    reviewStarUndoNotice = notice;
    String caption = undo.word.kanji + " · " + show("復習から外しました", "ふくしゅうからはずしました");
    if (!undo.announce) message.setText(caption);
    else message.post(() -> {
      if (pendingReviewStarUndo != undo || reviewStarUndoNotice != notice || !message.isAttachedToWindow())
        return;
      message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
      message.setText(caption);
      undo.announce = false;
    });
  }

  private View reviewWordRow(LinearLayout parent, Lexicon.Word word, Set<String> stars) {
    String identity = SavedWordIndex.starIdentity(word);
    LinearLayout card = col();
    card.setPadding(0, dp(7), 0, dp(7));
    LinearLayout header = row();
    header.setGravity(Gravity.CENTER_VERTICAL);
    TextView prompt = fitText(word.kanji, 20, 12, 2, fg);
    prompt.setMinHeight(dp(48));
    prompt.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout answers = col();
    answers.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    Runnable update = () -> {
      boolean revealed = revealedReviewWords.contains(identity);
      prompt.setSelected(revealed);
      String state = revealed ? "答えを表示中 · Answer shown" : "答えは非表示 · Answer hidden";
      String action = revealed ? "答えを隠す · Hide answer" : "答えを見る · Reveal answer";
      prompt.setContentDescription(word.kanji + " · " + action
          + (Build.VERSION.SDK_INT < 30 ? " · " + state : ""));
      if (Build.VERSION.SDK_INT >= 30) prompt.setStateDescription(state);
      answers.removeAllViews();
      for (String answer : SavedWordIndex.reviewAnswer(word, revealed))
        answers.addView(text(answer, 15, fg), lp(-1, -2));
      answers.setVisibility(revealed ? View.VISIBLE : View.GONE);
    };
    press(prompt, () -> {
      if (!revealedReviewWords.add(identity)) revealedReviewWords.remove(identity);
      update.run();
    }, "select", null, null, null);
    header.addView(prompt, new LinearLayout.LayoutParams(0, -2, 1f));
    TextView details = fitText(show("詳細", "しょうさい"), 13, 10, 1, fg);
    details.setGravity(Gravity.CENTER);
    details.setBackground(utilityPlate(true));
    details.setContentDescription(word.kanji + " · 詳細 · Open full definition");
    press(details, () -> definition(details, word), "open", null, null, null);
    inspectSetting(details, "詳細", "しょうさい", "Open the full definition, including the answer.");
    gap(header, 6);
    header.addView(details, lp(52, 48));
    TextView star = fitText("", 20, 14, 1, fg);
    star.setGravity(Gravity.CENTER);
    press(star, () -> {
      if (!savedWords.setStarred(word, false)) return;
      stars.remove(identity);
      offerReviewStarUndo(word, revealedReviewWords.remove(identity));
      sound("complete");
      render();
    }, "", null, null, null);
    updateWordStar(star, word, true);
    gap(header, 6);
    header.addView(star, lp(48, 48));
    card.addView(header, lp(-1, -2));
    card.addView(answers, lp(-1, -2));
    update.run();
    parent.addView(card, lp(-1, -2));
    separator(parent);
    return prompt;
  }

  private void jumpToSavedWord(Lexicon.Word word) {
    if (!savedWords.isSaved(word)) {
      toast("見つかりませんでした · This word is no longer saved");
      return;
    }
    reviewStarredOnly = SavedWordIndex.keepReviewFilterForJump(reviewStarredOnly, savedWords.stars(), word);
    if (!SavedWordIndex.matchesSearch(word, savedWordsQuery)) savedWordsQuery = "";
    pendingSavedWordJump = SavedWordIndex.identity(word);
    // Same-page navigation would otherwise be a no-op; rendering dismisses the in-app sheet.
    if (page.equals("vocab") && !expanding) render();
    else go("vocab", "navigate");
    pendingSavedWordJump = null;
  }

  private void revealSavedWordLocation(View target) {
    ScrollView viewport = scroll;
    View group = body;
    View container = target;
    while (container.getParent() != group && container.getParent() instanceof View)
      container = (View) container.getParent();
    View row = container;
    if (viewport == null || row.getParent() != group) return;
    ViewTreeObserver observer = viewport.getViewTreeObserver();
    observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override public boolean onPreDraw() {
        viewport.getViewTreeObserver().removeOnPreDrawListener(this);
        if (viewport != scroll || !row.isAttachedToWindow() || !page.equals("vocab")
            || LauncherDialog.isShowing(MainActivity.this)) return true;
        int height = viewport.getHeight() - viewport.getPaddingTop() - viewport.getPaddingBottom();
        int desired = row.getTop() - Math.max(dp(6), (height - row.getHeight()) / 2);
        viewport.scrollTo(0, KanaJump.clamp(desired, group.getHeight(), height));
        Drawable original = row.getBackground();
        Drawable outline = controlOutline(10, 2, accent);
        row.setBackground(outline);
        row.postDelayed(() -> {
          if (row.getBackground() == outline) row.setBackground(original);
        }, 1400L);
        android.view.accessibility.AccessibilityManager manager =
            getSystemService(android.view.accessibility.AccessibilityManager.class);
        if (manager != null && manager.isTouchExplorationEnabled())
          target.performAccessibilityAction(
              android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        return true;
      }
    });
  }

  private void vocabPage(LinearLayout toolsLane, List<Lexicon.Word> allWords,
      List<Lexicon.Word> words, Set<String> stars) {
    boolean landscape = toolsLane != null;
    Configuration config = getResources().getConfiguration();
    boolean portrait = config.orientation == Configuration.ORIENTATION_PORTRAIT;
    String jump = pendingSavedWordJump;
    LinearLayout titleRow = row();
    titleRow.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout collection = explainLabel(label("保存した言葉", "ほぞんしたことば",
        landscape ? 16 : 22, "Saved words"), "保存した言葉", "ほぞんしたことば", "Saved words");
    collection.setAccessibilityHeading(true);
    if (landscape) addKotobaRhythmHeader(toolsLane);
    else if (portrait && contentWidth() >= 400 && config.fontScale <= 1.05f) {
      titleRow.addView(kotobaRhythmSeal(), lp(32, 32));
      gap(titleRow, 6);
    }
    titleRow.addView(collection, new LinearLayout.LayoutParams(0, -2, 1f));
    TextView reader = miniButton("文章", "ぶんしょう", "文章 · Read or paste text",
        () -> openWordTool("reader"));
    TextView tools = miniButton("ツール", "", "ツール · Study tools", null);
    tools.setOnClickListener(v -> performWithFeedback("open",
        () -> showKotobaTools(tools, allWords, stars)));
    if (landscape) {
      toolsLane.addView(titleRow, lp(-1, -2));
      gap(toolsLane, 4);
      LinearLayout actions = kotobaPairRow();
      styleKotobaLaneChoice(reader, KOTOBA_READER, true);
      styleKotobaLaneChoice(tools, KOTOBA_REVIEW, true);
      actions.addView(reader, new LinearLayout.LayoutParams(0, -2, 1f));
      gap(actions, 4);
      actions.addView(tools, new LinearLayout.LayoutParams(0, -2, 1f));
      toolsLane.addView(actions, lp(-1, -2));
      gap(toolsLane, 4);
    } else {
      gap(titleRow, 8);
      if (portrait) styleKotobaChoiceAccent(reader, KOTOBA_READER, 10, 3);
      else reader.setBackground(controlSurface(utilityPlate(false)));
      titleRow.addView(reader, lp(64, 48));
      gap(titleRow, 5);
      if (portrait) styleKotobaChoiceAccent(tools, KOTOBA_REVIEW, 10, 3);
      else tools.setBackground(controlSurface(utilityPlate(false)));
      titleRow.addView(tools, lp(64, 48));
      body.addView(titleRow, lp(-1, -2));
      gap(body, 8);
    }
    if (allWords.isEmpty()) {
      kotobaEmpty(body, "保存した言葉はまだありません。", "ほぞんしたことばはまだありません。",
          "No saved words yet.", "辞書や文章で、言葉の意味を開いて「保存」を押してください。",
          "じしょやぶんしょうで、ことばのいみをひらいて「ほぞん」をおしてください。",
          "Open a word’s definition in Dictionary or Reader, then tap Save.");
      return;
    }

    LinearLayout filters = landscape ? null : kotobaPairRow();
    TextView all = wordReviewFilter("すべて", "", "Show all saved words", false);
    TextView starred = wordReviewFilter("復習", "ふくしゅう", "Show saved words starred for review", true);
    if (landscape) {
      gap(toolsLane, 4);
      addKotobaLaneChoice(toolsLane, all, KOTOBA_ALL);
      addKotobaLaneChoice(toolsLane, starred, KOTOBA_REVIEW);
    } else {
      int beadSize = contentWidth() >= 300 && config.fontScale < 1.30f ? 10 : 0;
      if (portrait) {
        styleKotobaChoiceAccent(all, KOTOBA_ALL, beadSize, 3);
        styleKotobaChoiceAccent(starred, KOTOBA_REVIEW, beadSize, 3);
      }
      filters.addView(all, new LinearLayout.LayoutParams(0, -2, 1f));
      gap(filters, 6);
      filters.addView(starred, new LinearLayout.LayoutParams(0, -2, 1f));
    }
    TextView order = null;
    if (!words.isEmpty()) {
      if (!landscape) gap(filters, 6);
      order = miniButton("かな順", "かなじゅん", "かな順 · Change saved-word sort order", null);
      order.setMinimumHeight(dp(48));
      if (landscape) addKotobaLaneChoice(toolsLane, order, KOTOBA_SORT);
      else {
        if (portrait) styleKotobaChoiceAccent(order, KOTOBA_SORT, contentWidth() >= 350 ? 10 : 0, 3);
        else order.setBackground(controlSurface(utilityPlate(false)));
        filters.addView(order, lp(76, -2));
      }
    }
    if (!landscape) body.addView(filters, lp(-1, -2));
    // Only the first display needs to reconcile counts with storage. The row callback refreshes
    // the visible tab label using the single changed value, without rebuilding or moving the list.
    int[] reviewCount = {reviewStarredOnly ? words.size() : SavedWordIndex.starredWords(allWords, stars).size()};
    setWordFilterCount(all, false, allWords.size());
    setWordFilterCount(starred, true, reviewCount[0]);
    java.util.function.Consumer<Boolean> onStarChanged = isStarred -> {
      reviewCount[0] += isStarred ? 1 : -1;
      setWordFilterCount(starred, true, reviewCount[0]);
    };
    gap(body, 8);
    if (words.isEmpty()) {
      kotobaEmpty(body, "復習する言葉はまだありません。", "ふくしゅうすることばはまだありません。",
          "No starred words yet.", "「すべて」で復習したい言葉の☆を押してください。",
          "「すべて」でふくしゅうしたいことばのほしをおしてください。",
          "In All, tap the star next to a word to practice it here.");
      return;
    }

    LinearLayout searchRow = row();
    searchRow.setGravity(Gravity.CENTER_VERTICAL);
    Drawable searchIdle = surface(false, 8);
    Drawable searchFocused = surface(false, 8, 2, accent);
    searchRow.setBackground(searchIdle);
    RotationEditText find = styleInput(new RotationEditText(), "保存語を検索");
    find.setBackground(null);
    find.setOnFocusChangeListener((view, focused) ->
        searchRow.setBackground(focused ? searchFocused : searchIdle));
    find.setTag(SAVED_WORD_SEARCH_FIELD);
    find.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
    find.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
    find.setAccessibilityDelegate(new View.AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(View host,
          android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        info.setHintText("保存した言葉を検索 · Search saved words");
      }
    });
    find.setText(savedWordsQuery);
    find.setSelection(find.length());
    seedConfigurationEditor(find);
    searchRow.addView(find, new LinearLayout.LayoutParams(0, -2, 1f));
    gap(searchRow, 6);
    TextView clear = kotobaControl("×", "", "Clear saved-word search", () -> find.setText(""));
    clear.setContentDescription("検索を消去 · Clear saved-word search");
    clear.setBackground(controlSurface(utilityPlate(false)));
    searchRow.addView(clear, lp(48, 48));
    body.addView(searchRow, lp(-1, -2));
    TextView count = text("", 13, muted);
    count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    body.addView(count, lp(-1, -2));
    gap(body, 6);
    bindSavedWordSearch(find, clear, count, order, words, stars, onStarChanged, jump);
  }

  private static final int KOTOBA_READER = 0xffe75b34, KOTOBA_REVIEW = 0xff3b9dc2;
  private static final int KOTOBA_ALL = 0xffdf5d3e, KOTOBA_SORT = 0xffaa7642;

  private TextView kotobaRhythmSeal() {
    TextView drum = fitText("鼓", 19, 14, 1, Color.WHITE);
    drum.setGravity(Gravity.CENTER);
    drum.setBackground(kotobaDrumFace(0xffb4432c));
    drum.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return drum;
  }

  private void addKotobaRhythmHeader(LinearLayout parent) {
    LinearLayout band = row();
    band.setGravity(Gravity.CENTER_VERTICAL);
    band.addView(kotobaRhythmSeal(), lp(32, 32));
    gap(band, 6);
    TextView heading = fitText(show("ことば道場", "ことばどうじょう"), 16, 12, 1,
        readableSecondary(fg, well, bg));
    heading.setContentDescription(show("ことば道場", "ことばどうじょう") + " · Words practice");
    heading.setAccessibilityHeading(true);
    explainLabel(heading, "ことば道場", "ことばどうじょう", "Words practice");
    band.addView(heading, new LinearLayout.LayoutParams(0, -2, 1f));
    parent.addView(band, lp(-1, -2));
    gap(parent, 5);
  }

  private Drawable kotobaDrumFace(int color) {
    GradientDrawable drum = new GradientDrawable();
    drum.setShape(GradientDrawable.OVAL);
    drum.setColor(color);
    drum.setStroke(dp(2), blend(color, Color.WHITE, .48f));
    return drum;
  }

  private void addKotobaLaneChoice(LinearLayout lane, TextView control, int color) {
    styleKotobaLaneChoice(control, color, false);
    lane.addView(control, lp(-1, -2));
    gap(lane, 4);
  }

  private void styleKotobaLaneChoice(TextView control, int color, boolean compact) {
    control.setMinimumHeight(dp(48));
    control.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    control.setPadding(dp(compact ? 5 : 8), dp(4), dp(compact ? 3 : 7), dp(4));
    styleKotobaChoiceAccent(control, color, compact ? 12 : 16, compact ? 3 : 5);
  }

  /** Shared drum/bead accents without changing the portrait controls' padding or gravity. */
  private void styleKotobaChoiceAccent(TextView control, int color, int beadSize, int beadGap) {
    if (beadSize > 0) {
      Drawable bead = kotobaDrumFace(color);
      int size = dp(beadSize);
      bead.setBounds(0, 0, size, size);
      control.setCompoundDrawablePadding(dp(beadGap));
      control.setCompoundDrawablesRelative(bead, null, null, null);
    }
    int rim = blend(edge, color, control.isSelected() ? .83f : .42f);
    control.setBackground(controlSurface(control.isSelected()
        ? bowedShell(dp(10), dp(1.7f), well, bg, rim) : actionPlate(false, rim)));
  }

  private void showKotobaTools(View opener, List<Lexicon.Word> words, Set<String> stars) {
    String[] titles = {"辞書", "1分復習", "書き出す"};
    String[] readings = {"じしょ", "いっぷんふくしゅう", "かきだす"};
    String[] english = {"Dictionary", "One-minute review", "Export to Anki or TSV"};
    int count = words.isEmpty() ? 2 : 3;
    CharSequence[] options = new CharSequence[count];
    for (int i = 0; i < count; i++) {
      String title = titles[i], reading = readings[i];
      if (englishGuides()) options[i] = title + " · " + english[i];
      else if (ruby() && !known(title + "|" + reading)) {
        SpannableString caption = new SpannableString(title);
        caption.setSpan(new RubySpan(reading, muted), 0, caption.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        options[i] = caption;
      } else options[i] = show(title, reading);
    }
    showConsole(dialogBuilder().returnFocusTo(opener)
        .setItems(options, (dialog, index) -> {
          if (index == 0) openWordTool("dictionary");
          else if (index == 1) {
            List<Lexicon.Word> review = SavedWordIndex.starredWords(words, stars);
            if (review.isEmpty()) {
              showConsole(dialogBuilder().returnFocusTo(opener)
                  .setMessage("保存した言葉の☆を押すと、ここで復習できます。\n\nStar a saved word to practice it here.")
                  .setPositiveButton("閉じる", null), "1分復習 · Quick review");
            } else openQuickReview(opener, review);
          } else if (index == 2) exportWords();
        })
        .inspectListItems((item, i) -> {
          item.setContentDescription(titles[i] + " · " + english[i]);
          inspectSetting(item, titles[i], readings[i], english[i]);
        })
        .setNegativeButton("閉じる", null), "学習ツール · Study tools");
  }

  private TextView kotobaControl(String title, String reading, String meaning, Runnable tap) {
    TextView control = settingsButton(title, reading, meaning, tap);
    control.setTextSize(15f);
    control.setMaxLines(2);
    control.setContentDescription(title + " · " + meaning);
    return control;
  }

  private LinearLayout kotobaPairRow() {
    LinearLayout pair = new LinearLayout(this) {
      @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // Measure weighted WRAP_CONTENT buttons normally, including their minimum touch
        // size and wrapped text. Stretch only the shorter button after the row is sized.
        super.onMeasure(widthSpec, heightSpec);
        int height = getMeasuredHeight() - getPaddingTop() - getPaddingBottom();
        for (int i = 0; i < getChildCount(); i++) {
          View cell = getChildAt(i);
          if (cell instanceof TextView && cell.getMeasuredHeight() < height) {
            cell.measure(View.MeasureSpec.makeMeasureSpec(cell.getMeasuredWidth(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
          }
        }
      }
    };
    pair.setOrientation(LinearLayout.HORIZONTAL);
    pair.setGravity(Gravity.CENTER_VERTICAL);
    pair.setBaselineAligned(false);
    return pair;
  }

  private void kotobaEmpty(LinearLayout parent, String title, String reading, String meaning,
      String hint, String hintReading, String hintMeaning) {
    LinearLayout panel = col();
    panel.setBackground(menuSurface(12));
    panel.setPadding(dp(12), dp(10), dp(12), dp(11));
    TextView headline = glossText(title, reading, meaning, 16, fg);
    headline.setAccessibilityHeading(true);
    headline.setContentDescription(title + " · " + meaning);
    panel.addView(headline, lp(-1, -2));
    gap(panel, 4);
    TextView help = glossText(hint, hintReading, hintMeaning, 14, muted);
    help.setContentDescription(hint + " · " + hintMeaning);
    panel.addView(help, lp(-1, -2));
    parent.addView(panel, lp(-1, -2));
  }

  private boolean savedWordsNewestFirst;

  private void suspendSavedWordsFilter() {
    if (pendingSavedWordsFilter != null) handler.removeCallbacks(pendingSavedWordsFilter);
  }

  private void resumeSavedWordsFilter() {
    if (active && screenInteractive && !degraded && pendingSavedWordsFilter != null
        && !handler.hasCallbacks(pendingSavedWordsFilter))
      handler.postAtTime(pendingSavedWordsFilter, savedWordsFilterDueAt);
  }

  private void clearSavedWordsFilter(Runnable expected) {
    if (expected == null || expected != pendingSavedWordsFilter) return;
    suspendSavedWordsFilter();
    pendingSavedWordsFilter = null;
  }

  private void bindSavedWordSearch(EditText field, TextView clear, TextView count, TextView order,
      List<Lexicon.Word> words, Set<String> stars, java.util.function.Consumer<Boolean> onStarChanged,
      String jump) {
    final LinearLayout owner = body;
    final int start = owner.getChildCount();
    final boolean review = reviewStarredOnly;
    final SavedWordIndex.Search index = new SavedWordIndex.Search(words,
        review ? null : () -> savedWords.kanaGroupsForDisplay(words));
    Runnable update = new Runnable() {
      private String previous;
      private boolean previousNewest;
      private String jumpOnce = jump;

      @Override public void run() {
        if (body != owner || !page.equals("vocab")) return;
        boolean newest = savedWordsNewestFirst;
        String query = SavedWordIndex.foldSearch(field.getText().toString());
        updateSavedWordClear(clear, field.length());
        if (query.equals(previous) && newest == previousNewest) return;
        previous = query;
        previousNewest = newest;
        if (owner.getChildCount() > start) owner.removeViews(start, owner.getChildCount() - start);
        kanaAnchors.clear();
        View jumpTarget = null;
        int matches = 0;
        Iterable<Map.Entry<String, List<Lexicon.Word>>> groups = newest
            ? Collections.singletonMap("", index.newestFirst(query)).entrySet()
            : index.filter(query).entrySet();
        for (Map.Entry<String, List<Lexicon.Word>> group : groups) {
          if (group.getValue().isEmpty()) continue;
          if (!newest) kanaAnchors.put(group.getKey(), kanaHeading(group.getKey(), true));
          for (Lexicon.Word word : group.getValue()) {
            View target = review ? reviewWordRow(owner, word, stars)
                : wordRow(owner, word, true, stars, onStarChanged);
            if (jumpOnce != null && jumpOnce.equals(SavedWordIndex.identity(word))) jumpTarget = target;
            matches++;
          }
          gap(owner, 8);
        }
        jumpOnce = null;
        String countLabel = matches + "語" + (query.isEmpty() ? "" : " 一致");
        String countMeaning = query.isEmpty() ? matches + (matches == 1 ? " word shown" : " words shown")
            : matches + (matches == 1 ? " matching word" : " matching words");
        count.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        count.setText(countLabel);
        count.setContentDescription(countMeaning);
        inspectSetting(count, countLabel, matches + "ご" + (query.isEmpty() ? "" : " いっち"), countMeaning);
        if (matches == 0) {
          kotobaEmpty(owner, "一致する言葉はありません。", "いっちすることばはありません。",
              "No saved words match this search.",
              "表記・読み・英語で検索できます。× で検索を消去できます。",
              "ひょうき・よみ・えいごでけんさくできます。× でけんさくをしょうきょできます。",
              "Search by spelling, reading, or English meaning. Tap × to clear.");
        }
        if (kanaRail != null) {
          boolean showRail = !kanaAnchors.isEmpty();
          kanaRail.setVisibility(showRail ? View.VISIBLE : View.GONE);
          // Reclaim both the rail and its narrow gutters when there is no index.
          boolean right = isDrawerRailOnRight();
          owner.setPadding(dp(showRail && !right ? 7 : gutter()), owner.getPaddingTop(),
              dp(showRail && right ? 7 : gutter()), owner.getPaddingBottom());
          if (showRail) bindKanaRail();
        }
        if (jumpTarget != null) revealSavedWordLocation(jumpTarget);
      }
    };
    Runnable deferred = new Runnable() {
      @Override public void run() {
        if (pendingSavedWordsFilter != this || !active || !screenInteractive || degraded) return;
        clearSavedWordsFilter(this);
        if (field.isAttachedToWindow() && body == owner && page.equals("vocab")) update.run();
      }
    };
    Runnable updateOrder = () -> {
      String title = savedWordsNewestFirst ? "新しい順" : "かな順";
      String reading = savedWordsNewestFirst ? "あたらしいじゅん" : "かなじゅん";
      String meaning = savedWordsNewestFirst ? "Newest saved first. Tap for kana order."
          : "Kana order. Tap for newest saved first.";
      order.setText(show(title, reading) + " ⇅");
      order.setContentDescription(title + " · " + meaning);
      inspectSetting(order, title, reading, meaning);
    };
    order.setOnClickListener(v -> {
      savedWordsNewestFirst = !savedWordsNewestFirst;
      sound("select");
      updateOrder.run();
      clearSavedWordsFilter(deferred);
      update.run();
    });
    field.setOnEditorActionListener((view, action, event) -> {
      if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return false;
      clearSavedWordsFilter(deferred);
      update.run();
      android.view.inputmethod.InputMethodManager keyboard =
          getSystemService(android.view.inputmethod.InputMethodManager.class);
      if (keyboard != null) keyboard.hideSoftInputFromWindow(view.getWindowToken(), 0);
      return true;
    });
    field.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
      @Override public void onViewAttachedToWindow(View view) {}
      @Override public void onViewDetachedFromWindow(View view) { clearSavedWordsFilter(deferred); }
    });
    field.addTextChangedListener(new TextWatcher() {
      @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
      @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
        if (!field.isAttachedToWindow() || body != owner || !page.equals("vocab")) return;
        savedWordsQuery = text.toString();
        updateSavedWordClear(clear, text.length());
        clearSavedWordsFilter(pendingSavedWordsFilter);
        pendingSavedWordsFilter = deferred;
        savedWordsFilterDueAt = SystemClock.uptimeMillis() + SAVED_WORDS_FILTER_DEBOUNCE_MS;
        resumeSavedWordsFilter();
      }
      @Override public void afterTextChanged(Editable editable) {}
    });
    updateOrder.run();
    update.run();
  }

  private void updateSavedWordClear(TextView clear, int length) {
    clear.setEnabled(length != 0);
    clear.setVisibility(length == 0 ? View.INVISIBLE : View.VISIBLE);
  }

  private TextView wordReviewFilter(String title, String reading, String meaning, boolean starred) {
    boolean checked = reviewStarredOnly == starred;
    TextView filter = kotobaControl(title, reading, meaning, () -> {
      if (reviewStarredOnly == starred) return;
      EditText priorField = body.findViewWithTag(SAVED_WORD_SEARCH_FIELD);
      int selectionStart = priorField != null && priorField.hasFocus() ? priorField.getSelectionStart() : -1;
      int selectionEnd = selectionStart < 0 ? -1 : priorField.getSelectionEnd();
      clearReviewStarUndo();
      reviewStarredOnly = starred;
      revealedReviewWords.clear();
      if (scroll != null) scroll.scrollTo(0, 0);
      render();
      EditText nextField = body.findViewWithTag(SAVED_WORD_SEARCH_FIELD);
      if (selectionStart >= 0 && nextField != null && nextField.requestFocus())
        nextField.setSelection(Math.min(selectionStart, nextField.length()),
            Math.min(Math.max(0, selectionEnd), nextField.length()));
    });
    filter.setSelected(checked);
    filter.setBackground(controlSurface(checked ? selectedPlate() : utilityPlate(false)));
    return filter;
  }

  private void setWordFilterCount(TextView filter, boolean starred, int count) {
    String title = starred ? "復習" : "すべて";
    String reading = starred ? "ふくしゅう" : "";
    String meaning = (starred ? "Starred for review: " : "All saved words: ") + count;
    filter.setText((starred ? "★ " : "") + show(title, reading) + "  " + count);
    filter.setContentDescription(title + " · " + meaning + (filter.isSelected() ? " · 選択中 · Selected" : ""));
    inspectSetting(filter, title, reading, meaning);
  }

  private void exportWords() {
    List<Lexicon.Word> words = new ArrayList<>(savedWords.get().values());
    if (words.isEmpty()) return;
    LinearLayout options = col();
    options.setPadding(dp(16), dp(10), dp(16), dp(12));
    int wordCount = words.size();
    String countLabel = "保存した " + wordCount + " 語";
    TextView summary = text(countLabel + "\nExport saved words to your own Anki deck.", 16, fg);
    explainLabel(summary, countLabel, "", wordCount == 1 ? "1 saved word" : wordCount + " saved words");
    options.addView(summary);
    gap(options, 10);
    LauncherDialog d =
        dialogBuilder()
            .setTitle("アンキへ書き出す")
            .setView(options)
            .setNegativeButton("戻る", null)
            .create();
    if (AnkiExport.available(this)) {
      options.addView(
          inspectableMenuButton(
              "AnkiDroid に追加",
              "アンキドロイドについか",
              "Add to the Kotoba deck",
              () -> {
                d.dismiss();
                startAnki(words);
              }),
          lp(-1, -2));
      gap(options, 8);
    }
    options.addView(
        inspectableMenuButton(
            "TSV を保存",
            "ティーエスブイをほぞん",
            "Save a tab-separated file",
            () -> {
              d.dismiss();
              pendingExport = AnkiExport.tsv(words);
              Intent create =
                  new Intent(Intent.ACTION_CREATE_DOCUMENT)
                      .addCategory(Intent.CATEGORY_OPENABLE)
                      .setType("text/tab-separated-values")
                      .putExtra(Intent.EXTRA_TITLE, "kotoba-words.tsv");
              try {
                startActivityForResult(create, REQUEST_TSV);
              } catch (ActivityNotFoundException | SecurityException e) {
                pendingExport = null;
                toast("TSV を保存できません");
              }
            }),
        lp(-1, -2));
    gap(options, 8);
    options.addView(
        inspectableMenuButton(
            "コピー",
            "",
            "Copy tab-separated text",
            () -> {
              ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                  .setPrimaryClip(ClipData.newPlainText("Hikoboshi", AnkiExport.tsv(words)));
              d.dismiss();
              sound("complete");
            }),
        lp(-1, -2));
    d.show(dialogueTop(), well, edge, fg, accent, motion());
  }

  private static final int REQUEST_ANKI = 12,
      REQUEST_TSV = 13,
      REQUEST_BACKUP = 14,
      REQUEST_RESTORE = 15,
      REQUEST_BACKUP_BEFORE_RESTORE = 16,
      REQUEST_ANKI_SETUP = 17,
      REQUEST_EPUB = 18,
      REQUEST_WAVE_AUDIO = 19,
      REQUEST_WAVE_PROJECTION = 20,
      REQUEST_LOCAL_WAVE_AUDIO = 22;
  private String pendingExport;
  private final BackupPreviewGate backupPreviewGate = new BackupPreviewGate();
  // A destination selected in the system picker authorizes the backup write independently
  // of whether the preview is still visible. The generation gates UI reentry only.
  private Uri backupBeforeRestoreSource;
  private long backupBeforeRestoreGeneration;
  private boolean backupBeforeRestoreWriting, awaitingRestorePicker;
  private LauncherDialog backupRestoreDialog;

  private void startAnki(List<Lexicon.Word> words) {
    if (checkSelfPermission(AnkiExport.permission(this)) != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[] {AnkiExport.permission(this)}, REQUEST_ANKI);
    } else {
      sendToAnki(words);
    }
  }

  private void sendToAnki(List<Lexicon.Word> words) {
    io.execute(
        () -> {
          String result;
          try {
            AnkiExport.Result r = AnkiExport.add(this, words);
            result = "AnkiDroid: " + r.added + " 語を追加 · " + r.skipped + " 語は追加済み";
            if (r.failed > 0) result += " · " + r.failed + " 語は追加できませんでした";
          } catch (RuntimeException e) {
            result = "AnkiDroid に追加できません。TSV をお試しください。";
          }
          String message = result;
          handler.post(
              () -> {
                if (!isFinishing()) toast(message);
              });
        });
  }

  @Override
  public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(code, permissions, results);
    if (code == REQUEST_BETA_SCAN) {
      String permission = betaAudioPermission();
      boolean granted = permissions.length == 1 && results.length == 1
          && permission.equals(permissions[0]) && results[0] == PackageManager.PERMISSION_GRANTED;
      if (betaScanConsent.permissionResult(betaDeviceScanOwner(), granted))
        toast("音楽を選べます · You can still import from a folder");
      maybeStartBetaDeviceScan();
      return;
    }
    if (code == REQUEST_WAVE_AUDIO) {
      if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) requestWaveProjection();
      else discardWaveConsent();
      return;
    }
    if (code == REQUEST_LOCAL_WAVE_AUDIO) {
      syncLocalWaveform(isBetaLocal());
      updateWaveStatusLine();
      return;
    }
    if (code == REQUEST_ANKI_SETUP) {
      if (page.equals("settings") && settingsTopic == 4) render();
      scheduleReleaseNotes();
    } else if (code == REQUEST_ANKI) {
      if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED)
        sendToAnki(new ArrayList<>(savedWords.get().values()));
      else toast("許可されませんでした。TSV は利用できます。");
    }
  }

  @Override
  protected void onActivityResult(int code, int result, Intent data) {
    super.onActivityResult(code, result, data);
    if (code == REQUEST_BETA_FOLDER) {
      if (result == RESULT_OK && data != null && data.getData() != null && betaEnabled())
        loadBetaLibrary(data.getData(), false);
      return;
    }
    if (code == REQUEST_BETA_MP3) {
      if (result == RESULT_OK && data != null && betaEnabled()) receiveBetaTracks(data);
      return;
    }
    if (code == REQUEST_WAVE_PROJECTION) {
      if (result == RESULT_OK && data != null && !waveConsentPackage.isEmpty()
          && flag(MEDIA_LIVE_WAVE, false)) {
        waveApprovedConsent = data;
        handler.removeCallbacks(expireWaveApproval);
        handler.postDelayed(expireWaveApproval, 20_000L);
        syncLiveWave(mediaPackage(controller), playing(playbackState));
      } else discardWaveConsent();
      return;
    }
    if (code == REQUEST_EPUB) {
      if (result == RESULT_OK && data != null && data.getData() != null) importEpub(data.getData());
      return;
    }
    if (code == REQUEST_BACKUP_BEFORE_RESTORE) {
      Uri source = backupBeforeRestoreSource;
      if (source == null) return;
      long request = backupBeforeRestoreGeneration;
      backupBeforeRestoreSource = null;
      Uri target = result == RESULT_OK && data != null ? data.getData() : null;
      Runnable resumePreview = () -> {
        if (!backupPreviewGate.current(request) || !onBackupSurface()) return;
        backupBeforeRestoreWriting = false;
        // A normal provider visit leaves the validated dialog in place. After recreation
        // reopen the source and revalidate without falling through to a restore.
        if (backupRestoreDialog == null || !backupRestoreDialog.isPresented()) previewRestore(source);
      };
      if (target == null) resumePreview.run();
      else if (source.equals(target)) {
        toast("復元元とは別のファイルを選んでください。");
        resumePreview.run();
      } else {
        backupBeforeRestoreWriting = backupPreviewGate.current(request) && onBackupSurface();
        writeBackup(target, resumePreview);
      }
      return;
    }
    if (code == REQUEST_RESTORE) {
      boolean currentPicker = awaitingRestorePicker;
      awaitingRestorePicker = false;
      if (currentPicker && result == RESULT_OK && data != null && data.getData() != null)
        previewRestore(data.getData());
      return;
    }
    if (code == REQUEST_BACKUP && result == RESULT_OK && data != null && data.getData() != null) {
      writeBackup(data.getData(), null);
      return;
    }
    if (code == REQUEST_TSV) {
      String selectedExport = pendingExport;
      pendingExport = null;
      android.net.Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
      if (uri == null) return;
      String payload = selectedExport != null
          ? selectedExport : AnkiExport.tsv(new ArrayList<>(savedWords.get().values()));
      io.execute(
          () -> {
            String message;
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
              if (out == null) throw new java.io.IOException();
              out.write(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
              message = "TSV を保存しました";
            } catch (java.io.IOException | RuntimeException e) {
              message = "TSV を保存できませんでした";
            }
            String reply = message;
            handler.post(
                () -> {
                  if (!isFinishing()) toast(reply);
                });
          });
    }
  }

  private void writeBackup(Uri uri, Runnable completion) {
    io.execute(() -> {
      String message;
      try {
        // Validate before opening the destination in truncate mode.
        byte[] payload = LocalBackup.encodeUtf8(prefs);
        try (java.io.OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
          if (out == null) throw new java.io.IOException();
          out.write(payload);
        }
        message = "バックアップを保存しました";
      } catch (org.json.JSONException invalid) {
        message = "バックアップを保存できません。データ量または形式を確認してください。";
      } catch (Exception unavailable) {
        message = "バックアップを保存できませんでした";
      }
      String result = message;
      handler.post(() -> {
        if (isFinishing() || isDestroyed()) return;
        toast(result);
        if (completion != null) completion.run();
      });
    });
  }

  private boolean onBackupSurface() {
    return page.equals("settings") && settingsTopic == 6 && !expanding;
  }

  private void maybeShowBackupPreview() {
    Runnable present = backupPreviewGate.take(onBackupSurface() && active && screenInteractive
        && !degraded && !isFinishing() && !isDestroyed() && hasWindowFocus()
        && root != null && root.isAttachedToWindow() && !LauncherDialog.isShowing(this));
    if (present != null) present.run();
  }

  private void previewRestore(Uri uri) {
    if (!onBackupSurface()) return;
    long request = backupPreviewGate.generation();
    io.execute(() -> {
      try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
        if (in == null) throw new java.io.IOException();
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int count; (count = in.read(buffer)) != -1; ) {
          LocalBackup.requireSize(bytes.size() + count);
          bytes.write(buffer, 0, count);
        }
        LocalBackup.Preview validated = LocalBackup.previewUtf8(bytes.toByteArray());
        handler.post(() -> finishBackupPreview(request, () -> confirmRestore(uri, validated)));
      } catch (Exception invalidOrUnreadable) {
        handler.post(() -> finishBackupPreview(request,
            () -> toast("バックアップを読み込めません。設定やデータは変更されていません。")));
      }
    });
  }

  private void finishBackupPreview(long request, Runnable present) {
    if (!onBackupSurface() || isFinishing() || isDestroyed() || degraded) return;
    backupPreviewGate.complete(request, present);
    maybeShowBackupPreview();
  }

  private void backupPreviewLine(LinearLayout parent, String japanese, String reading, String english) {
    TextView line = glossText(japanese, reading, english, 15, fg);
    line.setContentDescription(japanese + " · " + english);
    parent.addView(line, lp(-1, -2));
    gap(parent, 6);
  }

  private void confirmRestore(Uri source, LocalBackup.Preview preview) {
    long previewGeneration = backupPreviewGate.generation();
    LinearLayout details = col();
    details.setPadding(dp(12), dp(5), dp(12), dp(6));
    String date = preview.createdAt == null ? null : preview.createdAt.toString().split("T", 2)[0];
    backupPreviewLine(details, "保存日：" + (date == null ? "不明" : date + " (UTC)"),
        "ほぞんび：" + (date == null ? "ふめい" : date),
        "Backup date: " + (date == null ? "unknown" : date + " (UTC)"));
    backupPreviewLine(details, "保存した言葉：" + preview.savedWordCount + " 語",
        "ほぞんしたことば：" + preview.savedWordCount + " ご",
        "Saved word count: " + preview.savedWordCount);
    backupPreviewLine(details, "星を付けた言葉：" + preview.starCount + " 語",
        "ほしをつけたことば：" + preview.starCount + " ご",
        "Starred word count: " + preview.starCount);
    backupPreviewLine(details, "ホームの固定アプリ：" + preview.homePinCount + " 件",
        "ホームのこていアプリ：" + preview.homePinCount + " けん",
        "Pinned Home shortcut count: " + preview.homePinCount);
    backupPreviewLine(details, "メモの投稿：" + preview.memoPostCount + " 件",
        "メモのとうこう：" + preview.memoPostCount + " けん",
        "Memo posts in this backup: " + preview.memoPostCount);
    gap(details, 6);
    backupPreviewLine(details,
        preview.includesMemoTimeline
            ? "復元すると、現在の設定・保存した言葉・メモの投稿が置き換わります。"
            : "復元すると、現在の設定・保存した言葉が置き換わります。新しいメモの投稿は残ります。",
        preview.includesMemoTimeline
            ? "ふくげんすると、げんざいのせってい・ほぞんしたことば・メモのとうこうがおきかわります。"
            : "ふくげんすると、げんざいのせってい・ほぞんしたことばがおきかわります。あたらしいメモのとうこうはのこります。",
        preview.includesMemoTimeline
            ? "Restoring replaces Hikoboshi settings, saved words, and Memo posts."
            : "Restoring this older backup replaces Hikoboshi settings and saved words, but keeps your new Memo posts.");
    backupPreviewLine(details, "Android の権限や標準のホームアプリは変わりません。",
        "アンドロイドのけんげんやひょうじゅんのホームアプリはかわりません。",
        "Android permissions and the default Home app do not change.");
    TextView save = inspectableMenuButton("先に現在のデータを保存", "さきにげんざいのデータをほぞん",
        "Save a backup of your current data first", () -> {
          if (backupBeforeRestoreSource != null || backupBeforeRestoreWriting) return;
          backupBeforeRestoreSource = source;
          backupBeforeRestoreGeneration = previewGeneration;
          if (!openBackupDocument(false, REQUEST_BACKUP_BEFORE_RESTORE)) backupBeforeRestoreSource = null;
        });
    save.setContentDescription("先に現在のデータを保存 · Save a backup of current data first");
    details.addView(save, lp(-1, -2));
    backupRestoreDialog = showConsole(dialogBuilder().allowNested().setView(details)
        .setNegativeButton("戻る", null)
        .onUserDismiss(() -> {
          // Back, the scrim and button-driven dismissal end this preview. Programmatic
          // removal on a same-route redraw does not: backup completion may revalidate there.
          if (backupPreviewGate.current(previewGeneration)) invalidateBackupPreview();
        })
        .validatePositiveButton(() -> !backupBeforeRestoreWriting
            && (backupBeforeRestoreSource == null
                || !backupPreviewGate.current(backupBeforeRestoreGeneration)))
        .setPositiveButton("復元", (dialog, which) -> {
          backupRestoreDialog = null;
          io.execute(() -> {
            try {
              boolean savedToDisk = LocalBackup.restore(prefs, preview);
              handler.post(() -> {
                if (!isFinishing() && !isDestroyed()) {
                  reloadApps(false);
                  render();
                  // Android updates in-memory preferences first; false does not prove rollback.
                  // Retrying or restoring a snapshot could overwrite unrelated edits.
                  toast(savedToDisk ? "復元しました"
                      : "復元したデータを端末に保存できたか確認できません。元のバックアップを残してください。");
                }
              });
            } catch (Exception failure) {
              handler.post(() -> {
                if (!isFinishing() && !isDestroyed()) toast("バックアップを復元できませんでした");
              });
            }
          });
        }), "バックアップを復元");
  }

  private void invalidateBackupPreview() {
    backupPreviewGate.invalidate();
    awaitingRestorePicker = false;
    backupBeforeRestoreWriting = false;
  }

  private void backupFile(boolean restore) {
    if (restore) {
      invalidateBackupPreview();
      awaitingRestorePicker = openBackupDocument(true, REQUEST_RESTORE);
    } else openBackupDocument(false, REQUEST_BACKUP);
  }

  private boolean openBackupDocument(boolean restore, int request) {
    Intent intent =
        new Intent(restore ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json");
    if (!restore) intent.putExtra(Intent.EXTRA_TITLE,
        request == REQUEST_BACKUP_BEFORE_RESTORE ? "kotoba-before-restore.json" : "kotoba-backup.json");
    try {
      startActivityForResult(intent, request);
      return true;
    } catch (ActivityNotFoundException | SecurityException failure) {
      toast("ファイルを開けません");
      return false;
    }
  }

  private EditText input(String hint) {
    return styleInput(new EditText(this), hint);
  }

  private <T extends EditText> T styleInput(T e, String hint) {
    e.setTextColor(fg);
    e.setHintTextColor(muted);
    e.setTextSize(17);
    applyUiTypeface(e);
    e.setHint(hint);
    e.setSingleLine(true);
    e.setPadding(dp(13), dp(10), dp(13), dp(10));
    e.setBackground(surface(false, 8));
    e.setMinHeight(dp(52));
    return e;
  }

  private RotationEditText searchEditor() {
    View host = landscapeSearchControls == null ? body : landscapeSearchControls;
    return host == null ? null : host.findViewWithTag("searchInput");
  }

  private static final String SEARCH_KEYBOARD_PREF = "searchKanaPilot";
  private RotationEditText searchKanaEditor;
  private final KanaComposition searchKanaComposition = new KanaComposition();
  private LinearLayout searchKeyboardSuggestions;
  private EnglishKeySequence searchEnglishSequence = EnglishKeySequence.EMPTY;
  private Object searchEnglishRevision = new Object();
  private EnglishT9 searchEnglishIndex;
  private boolean searchEnglishMode;
  private LocalKeyEditObserver searchKanaEdit;
  private CancellationSignal searchKeyboardWork;
  private Runnable pendingKanaConversion;
  private LinearLayout searchKanaLane, searchKanaPanel;
  private boolean searchKanaWide, searchKanaSystemOverride;
  private int searchKanaOpenGeneration;
  private ViewTreeObserver searchKanaMeasureObserver;
  private ViewTreeObserver.OnPreDrawListener searchKanaMeasureWait;

  private boolean ownsSearchKana(EditText e) {
    return e != null && e == searchKanaEditor && e == searchEditor() && e.isAttachedToWindow()
        && page.equals("search") && active && screenInteractive && hasWindowFocus()
        && !degraded && betaLayer == null
        && !LauncherDialog.isShowing(this);
  }

  private boolean searchKanaVisible() {
    return searchKanaPanel != null && searchKanaPanel.isShown();
  }

  private void hideSearchKana() {
    if (searchKanaEditor != null) searchKanaOpenGeneration++;
    clearSearchKanaMeasureWait();
    invalidateSearchKeyboardInput();
    searchKeyboardSuggestions = null;
    searchEnglishIndex = null;
    LinearLayout old = searchKanaPanel;
    searchKanaPanel = null;
    if (old != null && old.getParent() instanceof ViewGroup)
      ((ViewGroup) old.getParent()).removeView(old);
  }

  private void clearSearchKanaMeasureWait() {
    if (searchKanaMeasureObserver != null && searchKanaMeasureObserver.isAlive())
      searchKanaMeasureObserver.removeOnPreDrawListener(searchKanaMeasureWait);
    searchKanaMeasureObserver = null;
    searchKanaMeasureWait = null;
  }

  private void awaitSearchKanaMeasurement(EditText editor, LinearLayout lane) {
    if (searchKanaMeasureWait != null) return;
    ViewTreeObserver observer = lane.getViewTreeObserver();
    if (!observer.isAlive()) return;
    int generation = searchKanaOpenGeneration;
    searchKanaMeasureObserver = observer;
    searchKanaMeasureWait = () -> {
      clearSearchKanaMeasureWait();
      if (searchKanaOpenGeneration == generation && searchKanaLane == lane
          && ownsSearchKana(editor) && editor.hasFocus()
          && lane.getWidth() > 0 && lane.getHeight() > 0) {
        openMeasuredSearchKana(editor);
      }
      return true;
    };
    observer.addOnPreDrawListener(searchKanaMeasureWait);
  }

  private void prepareSearchKanaLane(boolean wide) {
    searchKanaWide = wide;
    if (!wide) {
      scroll.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
      searchKanaLane = workspace;
      return;
    }
    int index = workspace.indexOfChild(scroll);
    workspace.removeView(scroll);
    searchKanaLane = row();
    searchKanaLane.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    searchKanaLane.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1));
    workspace.addView(searchKanaLane, index, new LinearLayout.LayoutParams(-1, 0, 1));
  }

  private void showSearchSystemInput(EditText e, boolean fallback) {
    if (fallback) {
      if (!ownsSearchKana(e) || !e.hasFocus()) return;
      hideSearchKana();
      searchKanaSystemOverride = true;
      e.setShowSoftInputOnFocus(true);
    }
    InputMethodManager ime = getSystemService(InputMethodManager.class);
    if (ime != null) ime.showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
  }

  private void openSearchInput(EditText e) {
    if (!active || !page.equals("search") || !e.isAttachedToWindow() || !e.hasFocus()) return;
    if (e != searchKanaEditor) {
      showSearchSystemInput(e, false);
      return;
    }
    if (!ownsSearchKana(e)) return;
    if (searchKanaSystemOverride) {
      showSearchSystemInput(e, true);
      return;
    }
    if (searchKanaPanel != null || searchKanaLane == null) return;
    if (!searchKanaLane.isLaidOut() || searchKanaLane.isLayoutRequested()
        || searchKanaLane.getWidth() <= 0 || searchKanaLane.getHeight() <= 0) {
      awaitSearchKanaMeasurement(e, searchKanaLane);
      return;
    }
    openMeasuredSearchKana(e);
  }

  private void openMeasuredSearchKana(EditText e) {
    if (!ownsSearchKana(e) || !e.hasFocus() || searchKanaSystemOverride
        || searchKanaPanel != null || searchKanaLane == null) return;
    // Size against the laid-out Search workspace, not the physical display or unadjusted notch.
    int keySide = dp(48);
    int panelHeight = 5 * keySide + dp(8);
    if (searchKanaLane.getWidth() < 4 * keySide + dp(searchKanaWide ? 208 : 12)
        || searchKanaLane.getHeight() < panelHeight + dp(searchKanaWide ? 4 : 96)) {
      showSearchSystemInput(e, true);
      return;
    }
    LinearLayout panel = col();
    panel.setPadding(dp(4), dp(4), dp(4), dp(4));
    panel.setGravity(Gravity.CENTER);
    panel.setTag("searchKeyboardPanel");
    panel.setBackground(surface(false, 8));
    searchKanaPanel = panel;
    LinearLayout toolbar = row();
    int barWidth = 4 * keySide;
    panel.addView(toolbar, new LinearLayout.LayoutParams(barWidth, keySide));
    toolbar.addView(miniButton(searchEnglishMode ? "EN" : "かな", "",
        searchEnglishMode ? "Switch to Japanese flick keyboard" : "Switch to English T9 keyboard", () -> {
          if (!ownsSearchKeyboardPanel(e, panel)) return;
          hideSearchKana();
          searchEnglishMode = !searchEnglishMode;
          e.requestFocus();
          e.post(() -> {
            if (ownsSearchKana(e) && searchKanaPanel == null) openSearchInput(e);
          });
        }), new LinearLayout.LayoutParams(keySide, keySide));
    if (!searchEnglishMode) {
      toolbar.addView(miniButton("゛小", "", "Voice or make the last kana small", () -> {
        if (!ownsSearchKeyboardPanel(e, panel)) return;
        String modified = searchKanaComposition.tailModifier(e.getText(),
            e.getSelectionStart(), e.getSelectionEnd());
        if (!modified.isEmpty()) editSearchKana(e, panel, modified, true);
      }), new LinearLayout.LayoutParams(keySide, keySide));
    }
    HorizontalScrollView suggestions = new HorizontalScrollView(this);
    suggestions.setHorizontalScrollBarEnabled(false);
    searchKeyboardSuggestions = row();
    searchKeyboardSuggestions.setGravity(Gravity.CENTER_VERTICAL);
    suggestions.addView(searchKeyboardSuggestions, new android.widget.FrameLayout.LayoutParams(-2, -1));
    toolbar.addView(suggestions, new LinearLayout.LayoutParams(0, keySide, 1));
    KanaFlick.Key[] keys = KanaFlick.Key.values();
    for (int i = 0; i < 4; i++) {
      LinearLayout line = row();
      panel.addView(line, new LinearLayout.LayoutParams(4 * keySide, keySide));
      for (int j = 0; j < 3; j++) {
        int at = 3 * i + j;
        if (searchEnglishMode) {
          String[] labels = {"2 ABC", "3 DEF", "4 GHI", "5 JKL", "6 MNO", "7 PQRS",
              "8 TUV", "9 WXYZ", "’", "−", ".", "空"};
          String label = labels[at];
          line.addView(miniButton(label, "", at < 8 ? label : at == 11 ? "Insert space" : label,
              () -> {
                if (at < 8) typeSearchEnglish(e, panel, label.charAt(0));
                else editSearchKana(e, panel, at == 8 ? "'" : at == 9 ? "-" : at == 10 ? "." : " ");
              }), new LinearLayout.LayoutParams(keySide, keySide));
        } else if (at < keys.length) {
          KanaFlickKey key = new KanaFlickKey(this, keys[at], kana -> editSearchKana(e, panel, kana));
          applyUiTypeface(key);
          key.setTextColor(fg);
          key.setBackground(surface(false, 6));
          line.addView(key, new LinearLayout.LayoutParams(keySide, keySide));
        } else {
          line.addView(miniButton("空", "", "空白 · Insert space", () -> editSearchKana(e, panel, " ")),
              new LinearLayout.LayoutParams(keySide, keySide));
        }
      }
      final int command = i;
      String[] glyph = {"⌫", "↵", "切替", "⌄"};
      String[] label = {"Delete previous character", "Search", "Use system keyboard", "Close kana keyboard"};
      line.addView(miniButton(glyph[i], "", label[i], () -> {
        if (!ownsSearchKana(e) || searchKanaPanel != panel) return;
        if (command == 0) {
          if (searchEnglishMode && !searchEnglishSequence.digits().isEmpty()) {
            searchEnglishSequence = searchEnglishSequence.backspace();
            showSearchEnglishChoices(e, panel);
          } else editSearchKana(e, panel, null);
        } else if (command == 1) {
          // Never run a search for the unchanged field while an English sequence is uncommitted.
          if (searchEnglishSequence.digits().isEmpty()) submitAppSearch(e, EditorInfo.IME_ACTION_GO, null);
          else if (searchKeyboardSuggestions.getChildCount() > 1)
            searchKeyboardSuggestions.getChildAt(1).requestFocus();
        }
        else if (command == 2) {
          e.requestFocus();
          showSearchSystemInput(e, true);
        } else hideSearchKana();
      }), new LinearLayout.LayoutParams(keySide, keySide));
    }
    LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(4 * keySide + dp(8), panelHeight);
    bounds.gravity = searchKanaWide ? Gravity.BOTTOM : Gravity.CENTER_HORIZONTAL;
    searchKanaLane.addView(panel, searchKanaWide && !isDrawerRailOnRight() ? 0
        : searchKanaLane.getChildCount(), bounds);
  }

  private boolean ownsSearchKeyboardPanel(EditText e, LinearLayout panel) {
    return panel != null && ownsSearchKana(e) && searchKanaPanel == panel && panel.isShown();
  }

  private void cancelSearchKeyboardWork() {
    if (pendingKanaConversion != null) handler.removeCallbacks(pendingKanaConversion);
    pendingKanaConversion = null;
    CancellationSignal stale = searchKeyboardWork;
    searchKeyboardWork = null;
    if (stale != null) stale.cancel();
  }

  private void invalidateSearchKeyboardInput() {
    cancelSearchKeyboardWork();
    searchKanaComposition.invalidate();
    searchEnglishSequence = EnglishKeySequence.EMPTY;
    searchEnglishRevision = new Object();
    if (searchKeyboardSuggestions != null) searchKeyboardSuggestions.removeAllViews();
  }

  private void editSearchKana(EditText e, LinearLayout panel, String insert) {
    editSearchKana(e, panel, insert, insert == null);
  }

  private void editSearchKana(EditText e, LinearLayout panel, String insert, boolean rewriteTail) {
    if (!ownsSearchKeyboardPanel(e, panel) || searchKanaEdit != null) return;
    if (searchEnglishMode) invalidateSearchKeyboardInput();
    Editable text = e.getText();
    LauncherKeyEdit.Range range = rewriteTail
        ? LauncherKeyEdit.deletion(text, e.getSelectionStart(), e.getSelectionEnd())
        : LauncherKeyEdit.selection(text, e.getSelectionStart(), e.getSelectionEnd());
    if (rewriteTail && range.start == range.end) return;
    String replacement = insert == null ? "" : insert;
    KanaComposition.LocalEdit plan = searchKanaComposition.planLocalEdit(text,
        e.getSelectionStart(), e.getSelectionEnd(), range, replacement, rewriteTail);
    cancelSearchKeyboardWork();
    searchKeyboardSuggestions.removeAllViews();
    if (!replaceSearchKeyboardText(e, panel, range, replacement)) {
      invalidateSearchKeyboardInput();
      return;
    }
    KanaComposition.Candidate choice = searchKanaComposition.finishLocalEdit(plan, e.getText(),
        e.getSelectionStart(), e.getSelectionEnd());
    if (choice != null && !searchEnglishMode) queueKanaConversion(e, panel, choice);
  }

  private boolean replaceSearchKeyboardText(EditText e, LinearLayout panel,
      LauncherKeyEdit.Range range, String replacement) {
    if (!ownsSearchKeyboardPanel(e, panel) || searchKanaEdit != null) return false;
    Editable text = e.getText();
    int originalLength = text.length();
    LocalKeyEditObserver mutation = new LocalKeyEditObserver(
        range.start, range.end - range.start, replacement.length());
    searchKanaEdit = mutation;
    try {
      text.replace(range.start, range.end, replacement);
      if (ownsSearchKeyboardPanel(e, panel))
        e.setSelection(LauncherKeyEdit.caretAfterReplace(range, originalLength, text));
    } finally {
      searchKanaEdit = null;
    }
    return ownsSearchKeyboardPanel(e, panel) && mutation.accepted();
  }

  private boolean ownsKanaCandidate(EditText e, LinearLayout panel, KanaComposition.Candidate choice) {
    return ownsSearchKeyboardPanel(e, panel) && searchKanaComposition.owns(choice, e.getText(),
        e.getSelectionStart(), e.getSelectionEnd());
  }

  private void queueKanaConversion(EditText e, LinearLayout panel, KanaComposition.Candidate choice) {
    pendingKanaConversion = () -> {
      pendingKanaConversion = null;
      if (!ownsKanaCandidate(e, panel, choice) || io.isShutdown()) return;
      CancellationSignal signal = new CancellationSignal();
      searchKeyboardWork = signal;
      dictionaryWarm = true;
      keepDictionaryWarmFor(30_000L);
      io.execute(() -> {
        List<String> words;
        try { words = dictionary.convertKana(choice.raw, signal); }
        catch (java.io.IOException | RuntimeException ex) { words = Collections.emptyList(); }
        if (signal.isCanceled()) return;
        final List<String> result = words;
        handler.post(() -> {
          if (searchKeyboardWork != signal || signal.isCanceled()) return;
          searchKeyboardWork = null;
          if (!ownsKanaCandidate(e, panel, choice)) return;
          searchKeyboardSuggestions.removeAllViews();
          for (String word : result) {
            if (choice.raw.equals(word)) continue;
            addSearchKeyboardChoice(word, "Convert to " + word, () -> {
              if (!ownsKanaCandidate(e, panel, choice) || searchKanaEdit != null) return;
              invalidateSearchKeyboardInput();
              replaceSearchKeyboardText(e, panel,
                  new LauncherKeyEdit.Range(choice.start, choice.end), word);
            });
          }
        });
      });
    };
    handler.postDelayed(pendingKanaConversion, 140L);
  }

  private void typeSearchEnglish(EditText e, LinearLayout panel, char digit) {
    if (!ownsSearchKeyboardPanel(e, panel) || !searchEnglishMode || searchKanaEdit != null) return;
    if (!searchEnglishSequence.matches(e, searchEnglishRevision, e.getText(),
        e.getSelectionStart(), e.getSelectionEnd()))
      searchEnglishSequence = EnglishKeySequence.capture(e, searchEnglishRevision, e.getText(),
          e.getSelectionStart(), e.getSelectionEnd());
    searchEnglishSequence = searchEnglishSequence.append(digit);
    showSearchEnglishChoices(e, panel);
  }

  private void showSearchEnglishChoices(EditText e, LinearLayout panel) {
    if (!ownsSearchKeyboardPanel(e, panel) || !searchEnglishMode) return;
    searchKeyboardSuggestions.removeAllViews();
    EnglishKeySequence offered = searchEnglishSequence;
    String digits = offered.digits();
    if (digits.isEmpty()) {
      cancelSearchKeyboardWork();
      return;
    }
    TextView code = text(digits, 13, muted);
    code.setPadding(dp(6), 0, dp(6), 0);
    searchKeyboardSuggestions.addView(code);
    if (searchEnglishIndex == null) {
      if (searchKeyboardWork != null || io.isShutdown()) return;
      CancellationSignal signal = new CancellationSignal();
      searchKeyboardWork = signal;
      io.execute(() -> {
        EnglishT9 loaded = null;
        try (java.io.InputStream asset = getAssets().open("english-t9.txt")) {
          loaded = EnglishT9.readRankedAsset(asset, signal::isCanceled);
        } catch (java.io.IOException | RuntimeException ex) {
          if (!signal.isCanceled()) android.util.Log.w("Kotoba", "T9 data unavailable", ex);
        }
        if (signal.isCanceled()) return;
        final EnglishT9 result = loaded;
        handler.post(() -> {
          if (searchKeyboardWork != signal) return;
          searchKeyboardWork = null;
          if (!ownsSearchKeyboardPanel(e, panel) || !searchEnglishMode) return;
          searchEnglishIndex = result;
          if (result != null) showSearchEnglishChoices(e, panel);
          else addSearchKeyboardChoice("切替", "Use Android keyboard", () -> showSearchSystemInput(e, true));
        });
      });
      return;
    }
    List<String> options = searchEnglishIndex.predict(digits, EnglishT9.MAX_RESULTS);
    for (String option : options) {
      addSearchKeyboardChoice(option, "Type " + option, () -> {
        if (!ownsSearchKeyboardPanel(e, panel) || searchKanaEdit != null
            || !searchEnglishSequence.canCommit(offered, e, searchEnglishRevision, e.getText(),
                e.getSelectionStart(), e.getSelectionEnd())) return;
        LauncherKeyEdit.Range range = LauncherKeyEdit.selection(e.getText(),
            offered.selectionStart, offered.selectionEnd);
        invalidateSearchKeyboardInput();
        replaceSearchKeyboardText(e, panel, range, option);
      });
    }
    if (options.isEmpty())
      addSearchKeyboardChoice("切替", "No match. Use Android keyboard", () -> showSearchSystemInput(e, true));
  }

  private void addSearchKeyboardChoice(String word, String label, Runnable action) {
    TextView chip = miniButton(word, "", label, action);
    chip.setMinWidth(dp(48));
    chip.setPadding(dp(8), 0, dp(8), 0);
    searchKeyboardSuggestions.addView(chip, new LinearLayout.LayoutParams(-2, dp(48)));
  }

  private void searchPage() {
    if (landscapeSearchControls == null) heading("検索", "けんさく", "Search");
    else {
      TextView title = fitText(show("検索", "けんさく"), 17, 11, 1, fg);
      title.setGravity(Gravity.CENTER);
      title.setAccessibilityHeading(true);
      explainLabel(title, "検索", "けんさく", "Search apps, words, and settings");
      landscapeSearchControls.addView(title, lp(60, 48));
      gap(landscapeSearchControls, 6);
    }
    searchUI(false);
    if (landscapeSearchControls != null) {
      gap(landscapeSearchControls, 6);
      landscapeSearchControls.addView(miniButton("‹", "", "戻る · Close search",
          () -> go(previous, "back")), lp(48, 48));
    }
  }

  private void dictionaryPage() {
    LinearLayout controls = shortcutControlsOrBody();
    if (wordToolReturn != null && wordToolReturn.matches(page)) {
      controls.addView(button("言葉に戻る", "ことばにもどる", "Back to Words",
          this::returnToWordsFromTool), lp(-1, -2));
      gap(controls, 12);
    } else if (shortcutControls != null) {
      controls.addView(button("ホームに戻る", "ホームにもどる", "Back to Home", () -> go("home", "back")),
          lp(-1, 48));
      gap(controls, 8);
    }
    addJishoIndex(controls, JishoDesk.palette(lightNavigation, oledBlack));
    searchUI(true);
  }

  private void addJishoIndex(LinearLayout controls, JishoDesk desk) {
    LinearLayout index = row();
    index.setBaselineAligned(false);
    index.setGravity(Gravity.CENTER_VERTICAL);
    index.setBackgroundColor(desk.page);
    index.setPaddingRelative(dp(9), dp(7), dp(10), dp(8));
    TextView mark = fitText("辞", 30, 20, 1, desk.tabInk);
    mark.setGravity(Gravity.CENTER);
    mark.setBackground(ConsoleShellDrawable.roundedMenu(dp(5), dp(1), desk.accent, desk.accent, desk.accent));
    mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    index.addView(mark, lp(46, 48));
    gap(index, 10);
    LinearLayout copy = col();
    LinearLayout title = explainLabel(label("辞書", "じしょ", 23, desk.ink, desk.muted, "Dictionary"),
        "辞書", "じしょ", "Dictionary");
    title.setAccessibilityHeading(true);
    copy.addView(title, lp(-1, -2));
    copy.addView(glossText("オフライン · 日英辞書", "オフライン・にちえいじしょ",
        "Offline Japanese–English dictionary.", 12, desk.muted), lp(-1, -2));
    index.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
    controls.addView(index, lp(-1, -2));
    addJishoRule(controls, desk.accent);
    gap(controls, 7);
  }

  private void addJishoRule(LinearLayout parent, int color) {
    View rule = new View(this);
    rule.setBackgroundColor(color);
    rule.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    parent.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
  }

  // Only the debounce is suspended. An already started query keeps its
  // existing cancellation/publication rules and does not run a second time.
  private void suspendPendingSearch() {
    if (pendingSearch != null) handler.removeCallbacks(pendingSearch);
  }

  private void resumePendingSearch() {
    if (active && screenInteractive && !degraded && pendingSearch != null
        && !handler.hasCallbacks(pendingSearch))
      handler.postAtTime(pendingSearch, pendingSearchDueAt);
  }

  private int cancelPendingSearch() {
    suspendPendingSearch();
    pendingSearch = null;
    if (dictionarySearch != null) dictionarySearch.cancel();
    dictionarySearch = null;
    return ++searchGeneration;
  }

  private Runnable refreshVisibleAppSearch;

  private static boolean exactAppSearchMatch(AppEntry app, String labelKey) {
    return labelKey.equals(app.exactLabel) || labelKey.equals(app.exactEnglish);
  }

  private static boolean appNameOrGlyphSearchMatch(AppEntry app, String raw, String lower) {
    return app.searchableLabel.contains(lower) || app.searchableEnglish.contains(lower)
        || app.glyph.contains(raw);
  }

  private boolean submitAppSearch(TextView input, int actionId, KeyEvent event) {
    if (event == null) {
      if (actionId != EditorInfo.IME_ACTION_GO) return false;
    } else {
      if ((event.getKeyCode() != KeyEvent.KEYCODE_ENTER
              && event.getKeyCode() != KeyEvent.KEYCODE_NUMPAD_ENTER)
          || !event.hasNoModifiers()) return false;
      // Hardware Enter may dispatch both DOWN and UP; launch only on an uncanceled UP.
      if (event.getAction() != KeyEvent.ACTION_UP || event.isCanceled()) return true;
    }
    if (input == searchKanaEditor && !searchEnglishSequence.digits().isEmpty()) return true;
    if (input == searchKanaEditor) hideSearchKana();
    InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
    if (keyboard != null) keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
    if (appsLoaded) {
      String exact = AppSearchOrder.labelKey(input.getText().toString());
      AppEntry match = exactApps.singleExact(exact);
      if (match != null && launch(match, input)) sound("open");
    }
    return true;
  }

  private void refreshAppSearchResults(LinearLayout results, String query) {
    String lower = OfflineDictionary.normalize(query);
    String exact = AppSearchOrder.labelKey(query);
    String reading = AppSearchOrder.readingKey(exact);
    List<AppEntry> matching = Collections.emptyList();
    int readingMask = 0;
    if (!exact.isEmpty()) {
      matching = exactApps.matches(apps, exact,
          app -> exactAppSearchMatch(app, exact),
          app -> appNameOrGlyphSearchMatch(app, query, lower)
              || AppSearchOrder.readingOnly(false, app.searchableReading, reading), 12);
      for (int i = 0; i < matching.size(); i++) {
        AppEntry app = matching.get(i);
        boolean nameMatch = exactAppSearchMatch(app, exact) || appNameOrGlyphSearchMatch(app, query, lower);
        if (AppSearchOrder.readingOnly(nameMatch, app.searchableReading, reading))
          readingMask |= 1 << i;
      }
    }
    List<SettingsSearchTarget> targets = SettingsSearchTarget.matchesReadingKey(reading);
    boolean settings = query.isEmpty()
        || (targets.isEmpty() && "設定 せってい settings".contains(lower));
    boolean notes = query.isEmpty() || "メモ notes".contains(lower);
    boolean dictionary = query.isEmpty() || "辞書 じしょ dictionary".contains(lower);
    int shortcutMask = (settings ? 1 : 0) | (notes ? 2 : 0) | (dictionary ? 4 : 0);
    boolean noApps = !query.isEmpty() && matching.isEmpty()
        && targets.isEmpty() && shortcutMask == 0;
    int status = !noApps ? 0 : !appsLoaded ? 1 : 2;
    AppSearchOrder.Projection<AppEntry, SettingsSearchTarget> shown =
        new AppSearchOrder.Projection<>(matching, targets, readingMask, shortcutMask, status);
    // Query edits can leave every visible match unchanged. Keep the live rows and their focus.
    if (shown.sameContent(results.getTag())) return;
    results.setTag(shown);
    results.removeAllViews();
    if (!matching.isEmpty())
      addSearchHeading(results, "アプリ", "", "Installed apps");
    for (int i = 0; i < matching.size(); i++)
      appSearchRow(results, matching.get(i), (readingMask & (1 << i)) != 0);
    if (!targets.isEmpty() || shortcutMask != 0) {
      if (!matching.isEmpty()) gap(results, 10);
      if (query.isEmpty())
        addSearchHeading(results, "クイックアクセス", "", "Quick access");
      else
        addSearchHeading(results, "設定・機能", "せってい・きのう", "Settings and tools");
    }
    for (SettingsSearchTarget target : targets)
      actionRow(results, "設", target.title, target.reading, target.english,
          () -> openSettingSearchTarget(target));
    if (noApps) {
      if (!appsLoaded) {
        addSearchStatus(results, "アプリを読み込んでいます…", "アプリをよみこんでいます",
            "Loading installed apps…");
      } else {
        addSearchStatus(results, "アプリ・設定に一致なし", "アプリ・せっていにいっちなし",
            "No matching apps or settings.");
      }
      gap(results, 8);
    }
    if (settings)
      actionRow(results, "設", "設定", "せってい", "Settings", () -> go("settings", "open"));
    if (notes)
      actionRow(results, "記", "メモ", "", "Notes", () -> go("notes", "open"));
    if (dictionary)
      actionRow(results, "辞", "辞書", "じしょ", "Dictionary", () -> go("dictionary", "open"));
  }

  private void addSearchHeading(LinearLayout section, String japanese, String reading,
      String english) {
    addSearchHeading(section, japanese, reading, english, null);
  }

  private void addSearchHeading(LinearLayout section, String japanese, String reading,
      String english, JishoDesk desk) {
    TextView heading = examineSearchCopy(japanese, reading, english, 15, desk == null ? accent : desk.accent);
    heading.setAccessibilityHeading(true);
    if (desk == null) heading.setPadding(dp(6), dp(3), dp(6), dp(4));
    else {
      heading.setBackgroundColor(desk.field);
      heading.setPaddingRelative(dp(11), dp(7), dp(8), dp(7));
      addJishoRule(section, desk.rule);
    }
    section.addView(heading, lp(-1, -2));
    if (desk != null) addJishoRule(section, desk.rule);
  }

  private void addSearchStatus(LinearLayout section, String japanese, String reading, String english) {
    addSearchStatus(section, japanese, reading, english, null);
  }

  private void addSearchStatus(LinearLayout section, String japanese, String reading, String english,
      JishoDesk desk) {
    TextView status = examineSearchCopy(japanese, reading, english, 14, desk == null ? muted : desk.muted);
    status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    status.setPadding(dp(6), dp(4), dp(6), dp(4));
    section.addView(status, lp(-1, -2));
  }

  private TextView examineSearchCopy(String japanese, String reading, String english,
      int size, int color) {
    return explainLabel(text(show(japanese, reading), size, color), japanese, reading, english);
  }

  private void searchUI(boolean dictionaryPage) {
    final boolean wideSearch = !dictionaryPage && landscapeSearchControls != null;
    LinearLayout controls = dictionaryPage ? shortcutControlsOrBody() : wideSearch ? landscapeSearchControls : body;
    final SettingsSearchReturn returning = dictionaryPage ? null : restoringSettingsSearch;
    final JishoDesk desk = dictionaryPage ? JishoDesk.palette(lightNavigation, oledBlack) : null;
    if (desk == null && !wideSearch) {
      controls.addView(glossText("アプリ・言葉・設定", "アプリ・ことば・せってい",
          "Find apps, words, and settings.", 13, muted), lp(-1, -2));
      gap(controls, 7);
    }
    RotationEditText e = styleInput(new RotationEditText(),
        dictionaryPage ? "日本語・かな・English" : "アプリ・言葉・設定");
    e.setTag("searchInput");
    if (controls != body) e.setImeOptions(e.getImeOptions() | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    if (!dictionaryPage) {
      if (flag(SEARCH_KEYBOARD_PREF, false)) {
        searchKanaEditor = e;
        e.setShowSoftInputOnFocus(false);
        e.setOnClickListener(v -> {
          if (!searchKanaSystemOverride) openSearchInput(e);
        });
      }
      e.setImeOptions(EditorInfo.IME_ACTION_GO | (wideSearch
          ? EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN : 0));
      if (wideSearch) {
        e.setMinHeight(dp(48));
        e.setPadding(dp(11), dp(6), dp(6), dp(6));
      }
      e.setOnEditorActionListener(this::submitAppSearch);
    }
    e.setText(query);
    if (returning == null) e.setSelection(e.length());
    else {
      e.setSelection(Math.min(e.length(), Math.max(0, returning.selectionStart)),
          Math.min(e.length(), Math.max(0, returning.selectionEnd)));
    }
    seedConfigurationEditor(e);
    LinearLayout searchField = row();
    Drawable unfocusedSearch = desk == null ? surface(false, 8)
        : ConsoleShellDrawable.roundedMenu(dp(8), dp(1), desk.field, desk.field, desk.rule);
    Drawable focusedSearch = desk == null ? surface(false, 8, 2, accent)
        : ConsoleShellDrawable.roundedMenu(dp(8), dp(2), desk.field, desk.field, desk.accent);
    if (desk != null) {
      e.setTextColor(desk.ink);
      e.setHintTextColor(desk.muted);
      e.setContentDescription("日本語・かな・英語 · Search in Japanese, kana, or English");
    }
    searchField.setBackground(unfocusedSearch);
    searchField.setMinimumHeight(dp(wideSearch ? 48 : 52));
    e.setBackground(null);
    e.setOnFocusChangeListener((view, hasFocus) ->
        searchField.setBackground(hasFocus ? focusedSearch : unfocusedSearch));
    searchField.addView(e, new LinearLayout.LayoutParams(0, -2, 1f));
    TextView clearSearch = miniButton("×", "", "消去 · Clear search", () -> {
      e.requestFocus();
      e.setText("");
    });
    explainLabel(clearSearch, "消去", "しょうきょ", "Clear the search query");
    if (desk != null) {
      clearSearch.setTextColor(desk.accent);
      clearSearch.setBackground(controlSurface(ConsoleShellDrawable.roundedMenu(
          dp(7), dp(1), desk.field, desk.field, desk.rule)));
    }
    LinearLayout.LayoutParams clearBounds = lp(48, 48);
    clearBounds.setMarginStart(dp(2));
    clearBounds.setMarginEnd(dp(4));
    searchField.addView(clearSearch, clearBounds);
    clearSearch.setVisibility(e.length() == 0 ? View.INVISIBLE : View.VISIBLE);
    if (wideSearch) controls.addView(searchField, new LinearLayout.LayoutParams(0, -2, 1f));
    else controls.addView(searchField, lp(-1, -2));
    if (controls == body) gap(body, 10);
    LinearLayout appResults = col(), wordResults = col();
    body.addView(appResults, lp(-1, -2));
    body.addView(wordResults, lp(-1, -2));
    if (desk != null) wordResults.setBackgroundColor(desk.page);
    final ScrollView searchViewport = scroll;
    final long initialTouch = searchRestoreTouch;
    Runnable restorePosition = () -> {
      if (returning != null && searchViewport != null && searchViewport == scroll
          && page.equals("search") && e.isAttachedToWindow() && searchRestoreTouch == initialTouch
          && e.getText().toString().equals(returning.text))
        searchViewport.scrollTo(0, returning.scrollY);
    };
    Runnable refreshApps = () -> refreshAppSearchResults(appResults, e.getText().toString().trim());
    if (!dictionaryPage) {
      // Refresh the app subsection in place; replacing its parent would reset the IME,
      // selected text, or a dictionary request already running for the live query.
      appResults.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View view) {
          refreshVisibleAppSearch = refreshApps;
          if (appCatalogUiDirty) handler.post(MainActivity.this::renderAppCatalogIfNeeded);
        }

        @Override public void onViewDetachedFromWindow(View view) {
          if (refreshVisibleAppSearch == refreshApps) refreshVisibleAppSearch = null;
        }
      });
    }
    Runnable refresh =
        () -> {
          int generation = cancelPendingSearch();
          wordResults.removeAllViews();
          String q = e.getText().toString().trim();
          if (!dictionaryPage) refreshApps.run();
          if (q.isEmpty()) {
            if (dictionaryPage) {
              addSearchHeading(wordResults, "例：よく使う言葉", "れい：よくつかうことば",
                  "Examples: common words", desk);
              Set<String> savedIds = savedWords.identities();
              for (int i = 0; i < Math.min(8, Lexicon.WORDS.length); i++) {
                Lexicon.Word word = Lexicon.WORDS[i];
                wordRow(wordResults, word, savedIds.contains(SavedWordIndex.identity(word)), null, null, desk);
              }
            }
            return;
          }
          addSearchStatus(wordResults, "辞書を検索中…", "じしょをけんさくちゅう",
              "Searching the dictionary…", desk);
          pendingSearchDueAt = SystemClock.uptimeMillis() + SEARCH_DEBOUNCE_MS;
          pendingSearch = () -> {
            if (generation != searchGeneration || !active || !screenInteractive || degraded) return;
            pendingSearch = null;
            if (io.isShutdown()) return;
            CancellationSignal signal = new CancellationSignal();
            dictionarySearch = signal;
            dictionaryWarm = true;
            keepDictionaryWarmFor(active ? 30_000L : 5_000L);
            io.execute(
              () -> {
                if (generation != searchGeneration) return;
                OfflineDictionary.SearchResult hits;
                boolean hasError = false;
                try {
                  hits = dictionary.searchWithSuggestions(q, signal);
                } catch (OperationCanceledException abandoned) {
                  return;
                } catch (java.io.IOException | RuntimeException ex) {
                  if (signal.isCanceled()) return;
                  hits = new OfflineDictionary.SearchResult(Lexicon.search(q), Collections.emptyList());
                  hasError = true;
                  android.util.Log.w("Kotoba", "Dictionary unavailable", ex);
                }
                final OfflineDictionary.SearchResult response = hits;
                final boolean fallback = hasError;
                handler.post(
                    () -> {
                      if (dictionarySearch == signal) dictionarySearch = null;
                      if (isFinishing() || isDestroyed() || signal.isCanceled()
                          || !DictionarySpelling.canPublish(generation, searchGeneration,
                              wordResults.isAttachedToWindow(), q, e.getText().toString())) return;
                      List<Lexicon.Word> result = response.words;
                      wordResults.removeAllViews();
                      if (fallback)
                        wordResults.addView(glossText("オフライン辞書を読み込めませんでした。", "オフラインじしょをよみこめませんでした。", "The offline dictionary couldn’t be loaded.", 14, desk == null ? muted : desk.muted));
                      if (result.isEmpty() && !fallback) {
                        if (!response.suggestions.isEmpty()) {
                          // Start with a useful next action, not two competing empty-state announcements.
                          addDictionarySpellingSuggestions(wordResults, e, q, response.suggestions, desk);
                        } else {
                          addSearchStatus(wordResults, "辞書に一致する言葉はありません。",
                              "じしょにいっちすることばはありません。", "No matching dictionary entries.", desk);
                          if (dictionaryPage)
                            addSearchStatus(wordResults, "別の表記や、かな・英語で検索してください。",
                                "べつのひょうきや、かな・えいごでけんさくしてください。",
                                "Try another spelling, kana, or English.", desk);
                        }
                      }
                      if (!result.isEmpty() && !dictionaryPage) {
                        gap(wordResults, 12);
                      }
                      if (!result.isEmpty()) {
                        addSearchHeading(wordResults, "辞書の結果", "じしょのけっか", "Dictionary results", desk);
                        Set<String> shown = new HashSet<>();
                        Set<String> savedIds = savedWords.identities();
                        for (Lexicon.Word w : result) {
                          if (shown.size() == 24) break;
                          String identity = SavedWordIndex.identity(w);
                          if (shown.add(identity)) wordRow(wordResults, w, savedIds.contains(identity), null, null, desk);
                        }
                      }
                      if (returning != null && searchViewport != null
                          && searchViewport.getScrollY() < returning.scrollY)
                        searchViewport.post(restorePosition);
                    });
              });
          };
          resumePendingSearch();
        };
    e.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int st, int c, int a) {
            if (e != searchKanaEditor || searchKanaPanel == null) return;
            if (searchKanaEdit == null) invalidateSearchKeyboardInput();
            else searchKanaEdit.beforeTextChanged(st, c, a);
          }

          public void onTextChanged(CharSequence s, int st, int before, int count) {
            if (e == searchKanaEditor && searchKanaEdit != null)
              searchKanaEdit.onTextChanged(st, before, count);
            query = s.toString();
            clearSearch.setVisibility(s.length() == 0 ? View.INVISIBLE : View.VISIBLE);
            refresh.run();
          }

          public void afterTextChanged(Editable x) {
            if (e == searchKanaEditor && searchKanaEdit != null) searchKanaEdit.afterTextChanged();
          }
        });
    refresh.run();
    if (returning != null && searchViewport != null) searchViewport.post(restorePosition);
  }

  private void addDictionarySpellingSuggestions(LinearLayout section, EditText searchField,
      String original, List<String> suggestions, JishoDesk desk) {
    TextView heading = text("もしかして… · Did you mean?", 15, desk == null ? accent : desk.accent);
    heading.setAccessibilityHeading(true);
    heading.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    heading.setPadding(dp(6), dp(5), dp(6), dp(4));
    section.addView(heading, lp(-1, -2));
    for (String suggestion : suggestions) {
      String label = DictionarySpelling.display(original, suggestion);
      TextView chip = button(label, "", "Search the dictionary for " + label, () -> {
        if (!searchField.isAttachedToWindow()
            || !original.equals(searchField.getText().toString().trim())) return;
        searchField.setText(label);
        searchField.setSelection(searchField.length());
      });
      chip.setContentDescription("検索 · Search for " + label);
      section.addView(chip, lp(-1, -2));
      gap(section, 6);
    }
  }

  private static final int MEMO_PAGE_SIZE = 24;
  private static final long MEMO_UNDO_MS = 6_000;
  private static final DateTimeFormatter MEMO_STAMP = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm", Locale.ROOT);
  private MemoScreen memoScreen;
  // Changed on the Activity thread; the serial I/O worker only reads it.
  private volatile long memoFeedGeneration;
  private LinearLayout memoUndoHost;
  private View memoUndoNotice;
  private MemoTimeline.Post memoDeleted;
  private long memoUndoUntil;
  private String memoDraft = ""; // Never written to preferences or a state Bundle.
  private boolean memoBusy;
  private final Runnable expireMemoUndo = () -> clearMemoUndo();

  private final class MemoScreen {
    final EditText composer;
    final TextView post, sort;
    final LinearLayout feed;
    List<MemoTimeline.Post> posts;
    int limit = MEMO_PAGE_SIZE;
    boolean loadFailed, oldestFirst = flag(MemoFeedOrder.OLDEST_FIRST_PREF, false);

    MemoScreen(EditText composer, TextView post, TextView sort, LinearLayout feed) {
      this.composer = composer;
      this.post = post;
      this.sort = sort;
      this.feed = feed;
    }

    void updateSort() {
      String title = oldestFirst ? "古い順" : "新しい順";
      String reading = oldestFirst ? "ふるいじゅん" : "あたらしいじゅん";
      String current = oldestFirst ? "Oldest first" : "Newest first";
      String action = oldestFirst ? "Tap for newest first." : "Tap for oldest first.";
      if (englishGuides()) sort.setText(englishGuideText(title, current, muted));
      else if (ruby()) {
        SpannableString ruby = new SpannableString(title);
        ruby.setSpan(new RubySpan(reading, muted), 0, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sort.setText(ruby);
      } else sort.setText(show(title, reading));
      sort.setContentDescription(title + " · " + current + ". " + action);
      inspectSetting(sort, title, reading, current + ". " + action);
    }

    void toggleSort() {
      oldestFirst = !oldestFirst;
      put(MemoFeedOrder.OLDEST_FIRST_PREF, oldestFirst);
      limit = MEMO_PAGE_SIZE;
      updateSort();
      refresh();
      if (scroll != null) scroll.scrollTo(0, 0);
      sort.announceForAccessibility(oldestFirst ? "Oldest first" : "Newest first");
    }

    void updatePost() {
      boolean enabled = MemoTimeline.canPost(composer.getText(), memoBusy);
      post.setEnabled(enabled);
      post.setAlpha(enabled ? 1f : .48f);
    }

    void refresh() {
      updatePost();
      feed.removeAllViews();
      if (posts == null || posts.isEmpty()) {
        String title = loadFailed ? "メモを読み込めませんでした" : posts == null ? "メモを読み込み中…" : "まだ投稿はありません";
        String meaning = loadFailed ? "Couldn't load your memo timeline." : posts == null
            ? "Loading your private memo timeline." : "No posts yet.";
        feed.addView(settingsCaption(title, meaning, 14, muted), lp(-1, -2));
        if (loadFailed) {
          gap(feed, 8);
          feed.addView(settingsButton("再試行", "さいしこう", "Retry loading memos", () -> loadMemoFeed(this)),
              lp(-1, 48));
        }
        return;
      }
      HomeWeather.City home = savedHomeCity();
      ZoneId zone = home == null ? ZoneId.systemDefault() : home.zone;
      List<MemoTimeline.Post> ordered = MemoFeedOrder.visible(posts, oldestFirst,
          post -> post.imported, post -> post.postedAtMillis);
      int end = Math.min(limit, ordered.size());
      for (int i = 0; i < end; i++) {
        if (i != 0) separator(feed);
        addMemoPost(feed, ordered.get(i), zone);
      }
      if (end < ordered.size()) {
        gap(feed, 8);
        feed.addView(settingsButton("もっと見る", "もっとみる",
            oldestFirst ? "Show more recent posts" : "Show older posts", () -> {
          limit += MEMO_PAGE_SIZE;
          refresh();
        }), lp(-1, 48));
      }
    }
  }

  private void notesPage() {
    LinearLayout controls = shortcutControlsOrBody();
    LinearLayout header = shortcutControls == null ? row() : col();
    LinearLayout title = explainLabel(label("メモ", "", 24), "メモ", "", "Private memo timeline");
    title.setAccessibilityHeading(true);
    header.addView(title, shortcutControls == null ? new LinearLayout.LayoutParams(0, -2, 1) : lp(-1, -2));
    gap(header, 8);
    TextView sort = miniButton("新しい順", "あたらしいじゅん", "新しい順 · Change timestamp order", () -> {
      if (memoScreen != null) memoScreen.toggleSort();
    });
    sort.setBackground(controlSurface(utilityPlate(false)));
    header.addView(sort, lp(shortcutControls == null ? 104 : -1, 48));
    controls.addView(header, lp(-1, -2));
    controls.addView(settingsCaption("端末内のみ", "On this device only", 13, muted), lp(-1, -2));
    gap(controls, 8);
    RotationEditText composer = styleInput(new RotationEditText(), show("ここに書く", "ここにかく"));
    composer.setTag("memoComposer");
    composer.setSingleLine(false);
    composer.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    composer.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_FLAG_NO_EXTRACT_UI
        | EditorInfo.IME_FLAG_NO_FULLSCREEN);
    composer.setSaveEnabled(false);
    composer.setIncludeFontPadding(true);
    composer.setFallbackLineSpacing(true);
    composer.setLineSpacing(dp(3), 1f);
    composer.setMinLines(1);
    composer.setMaxLines(3);
    composer.setPaddingRelative(dp(9), dp(7), dp(9), dp(7));
    composer.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    composer.setFilters(new InputFilter[] {new InputFilter.LengthFilter(MemoTimeline.MAX_TEXT_CHARS)});
    composer.setContentDescription("メモを書く · Write a private memo");
    composer.setText(memoDraft);
    composer.setSelection(composer.length());
    seedConfigurationEditor(composer);
    // Sibling of the weighted ScrollView, above the dock and its keyboard inset.
    // The editor scrolls internally for longer drafts, so large text / IME cannot
    // grow the composer into a second viewport. Undo shares the same row.
    LinearLayout bottom = viewportColumn(shortcutControls == null ? 540 : ShortcutLandscapeLayout.WIDTH_CAP);
    bottom.setBackground(surface(false, 0));
    bottom.setPadding(dp(gutter()), dp(4), dp(gutter()), dp(4));
    LinearLayout composeRow = row();
    composeRow.setBaselineAligned(false);
    composeRow.addView(composer, new LinearLayout.LayoutParams(0, dp(56), 1));
    memoUndoHost = row();
    composeRow.addView(memoUndoHost, lp(-2, 48));
    gap(composeRow, 6);
    TextView publish = inspectSetting(
        miniButton("投稿", "とうこう", "投稿 · Post privately", this::postMemo),
        "投稿", "とうこう", "Post privately");
    composeRow.addView(publish, lp(72, 48));
    bottom.addView(composeRow, lp(-1, -2));
    LinearLayout.LayoutParams footer = lp(-1, -2);
    footer.gravity = Gravity.CENTER_HORIZONTAL;
    workspace.addView(bottom, footer);
    LinearLayout feed = col();
    feed.setPadding(dp(2), 0, dp(2), 0);
    body.addView(feed, lp(-1, -2));
    MemoScreen view = new MemoScreen(composer, publish, sort, feed);
    memoScreen = view;
    view.updateSort();
    composer.addTextChangedListener(new TextWatcher() {
      @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
      @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
        if (memoScreen == view) {
          memoDraft = text.toString();
          view.updatePost();
        }
      }
      @Override public void afterTextChanged(Editable text) {}
    });
    loadMemoFeed(view);
    showMemoUndo(false);
  }

  private void addMemoPost(LinearLayout list, MemoTimeline.Post post, ZoneId zone) {
    LinearLayout entry = col();
    entry.setTag(post.id);
    entry.setPadding(dp(7), dp(3), dp(7), dp(11));
    LinearLayout meta = row();
    TextView stamp = post.imported
        ? settingsCaption("以前のメモ", "Imported memo, original date unknown", 13, muted)
        : text(java.time.Instant.ofEpochMilli(post.postedAtMillis).atZone(zone).format(MEMO_STAMP), 13, muted);
    meta.addView(stamp, new LinearLayout.LayoutParams(0, -2, 1));
    TextView remove = miniButton("削除", "さくじょ", "削除 · Delete this private post", () -> deleteMemo(post));
    remove.setBackground(controlSurface(utilityPlate(false)));
    meta.addView(remove, lp(48, 48));
    entry.addView(meta, lp(-1, -2));
    boolean preview = post.imported && post.text.length() > 800;
    int end = preview ? (Character.isHighSurrogate(post.text.charAt(799)) ? 799 : 800) : post.text.length();
    TextView message = text(preview ? post.text.substring(0, end) + "…" : post.text, 17, fg);
    message.setIncludeFontPadding(true);
    message.setFallbackLineSpacing(true);
    message.setLineSpacing(dp(3), 1f);
    entry.addView(message, lp(-1, -2));
    if (preview) {
      TextView expand = settingsButton("全文", "ぜんぶん", "Read the full imported memo", null);
      expand.setOnClickListener(v -> performWithFeedback("open", () ->
          showConsole(dialogBuilder().returnFocusTo(expand).setMessage(post.text)
              .setNegativeButton("閉じる", null), "以前のメモ · Imported memo")));
      entry.addView(expand, lp(104, 48));
    }
    list.addView(entry, lp(-1, -2));
  }

  private void loadMemoFeed(MemoScreen view) {
    if (io.isShutdown()) return;
    final long generation = ++memoFeedGeneration;
    view.loadFailed = false;
    view.refresh();
    io.execute(() -> {
      if (generation != memoFeedGeneration) return;
      List<MemoTimeline.Post> posts = null;
      try { posts = new MemoTimeline(prefs).posts(); }
      catch (IllegalStateException invalid) { /* Preserve original data for retry. */ }
      if (generation != memoFeedGeneration) return;
      List<MemoTimeline.Post> loaded = posts;
      handler.post(() -> {
        if (generation != memoFeedGeneration) return;
        if (isFinishing() || isDestroyed() || memoScreen != view || !page.equals("notes")) return;
        view.posts = loaded;
        view.loadFailed = loaded == null;
        view.refresh();
      });
    });
  }

  private interface MemoWrite { MemoTimeline.Post apply(MemoTimeline store); }

  private void writeMemo(MemoWrite write, java.util.function.Consumer<MemoTimeline.Post> completed,
      String failureMessage) {
    if (memoBusy || io.isShutdown()) return;
    memoBusy = true;
    if (memoScreen != null) memoScreen.updatePost();
    io.execute(() -> {
      MemoTimeline.Post changed = null;
      List<MemoTimeline.Post> posts = null;
      MemoTimeline store = new MemoTimeline(prefs);
      try {
        changed = write.apply(store);
        posts = store.posts();
      } catch (IllegalStateException | IllegalArgumentException invalid) {
        // A false Android commit can still replace the in-memory value. Don't claim
        // success or discard a draft; refresh the visible list before a possible retry.
        try { posts = store.posts(); }
        catch (IllegalStateException unreadable) { /* Keep the previous visible snapshot. */ }
      }
      MemoTimeline.Post result = changed;
      List<MemoTimeline.Post> loaded = posts;
      handler.post(() -> {
        memoBusy = false;
        if (isFinishing() || isDestroyed()) return;
        MemoScreen current = memoScreen;
        if (current != null) {
          current.updatePost();
          if (loaded != null) {
            current.posts = loaded;
            current.loadFailed = false;
            current.refresh();
          }
        }
        if (result == null) {
          if (current != null && page.equals("notes")) toast(failureMessage);
          return;
        }
        completed.accept(result);
      });
    });
  }

  private void postMemo() {
    MemoScreen current = memoScreen;
    if (current == null || !MemoTimeline.canPost(current.composer.getText(), memoBusy)) return;
    String draft = current.composer.getText().toString();
    if (!MemoTimeline.validText(draft)) {
      toast("文字を確認してください · Check the draft for unsupported characters. Nothing was erased.");
      return;
    }
    int authored = 0;
    if (current.posts != null) {
      for (MemoTimeline.Post post : current.posts) if (!post.imported) authored++;
    }
    if (authored >= MemoTimeline.MAX_POSTS) {
      toast("投稿がいっぱいです · Delete a post to make room. Your draft is still here.");
      return;
    }
    long postedAt = System.currentTimeMillis();
    writeMemo(store -> store.add(draft, postedAt), post -> {
      if (draft.equals(memoDraft)) {
        memoDraft = "";
        if (memoScreen != null && draft.contentEquals(memoScreen.composer.getText())) {
          EditText editor = memoScreen.composer;
          editor.setText("");
          if (editor.hasFocus()) {
            InputMethodManager keyboard = getSystemService(InputMethodManager.class);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(editor.getWindowToken(), 0);
            if (root != null) root.requestFocus();
          }
        }
      }
      if (memoScreen == null || !page.equals("notes")) return;
      MemoScreen screen = memoScreen;
      if (!screen.oldestFirst && scroll != null) scroll.scrollTo(0, 0);
      else {
        View justPosted = screen.feed.findViewWithTag(post.id);
        if (justPosted != null) justPosted.post(() -> {
          if (memoScreen != screen || scroll == null || !justPosted.isAttachedToWindow()) return;
          justPosted.requestRectangleOnScreen(new android.graphics.Rect(0, 0, justPosted.getWidth(),
              Math.min(justPosted.getHeight(), dp(96))), true);
        });
        else toast("投稿しました · Posted at the end of the timeline.");
      }
      sound("complete");
      screen.feed.announceForAccessibility("Posted to private memos.");
    }, "投稿を確認できませんでした · Couldn't confirm the post. Your draft is still here; you can retry.");
  }

  private void deleteMemo(MemoTimeline.Post post) {
    if (memoScreen == null || memoBusy) return;
    writeMemo(store -> store.delete(post.id), removed -> {
      if (memoScreen == null || !page.equals("notes")) return;
      clearMemoUndo();
      memoDeleted = removed;
      memoUndoUntil = SystemClock.uptimeMillis() + MEMO_UNDO_MS;
      handler.postDelayed(expireMemoUndo, MEMO_UNDO_MS);
      showMemoUndo(true);
    }, "削除を確認できませんでした · Couldn't confirm deletion.");
  }

  private void clearMemoUndo() {
    handler.removeCallbacks(expireMemoUndo);
    memoDeleted = null;
    if (memoUndoNotice != null && memoUndoNotice.getParent() instanceof ViewGroup)
      ((ViewGroup) memoUndoNotice.getParent()).removeView(memoUndoNotice);
    memoUndoNotice = null;
  }

  private void showMemoUndo(boolean announce) {
    if (memoUndoHost == null || memoDeleted == null || SystemClock.uptimeMillis() >= memoUndoUntil) return;
    MemoTimeline.Post removed = memoDeleted;
    LinearLayout slot = row();
    gap(slot, 5);
    TextView undo = miniButton("戻す", "もどす", "戻す · Undo deleting the last post", () -> {
      if (memoDeleted != removed || memoBusy || SystemClock.uptimeMillis() >= memoUndoUntil) return;
      writeMemo(store -> store.reinstate(removed) ? removed : null, item -> {
        if (memoDeleted == item) clearMemoUndo();
        if (memoScreen != null && page.equals("notes")) {
          sound("complete");
          memoScreen.feed.announceForAccessibility("Post restored.");
        }
      }, "元に戻せませんでした · Couldn't restore this post.");
    });
    slot.addView(undo, lp(54, 48));
    memoUndoHost.addView(slot, lp(-2, 48));
    memoUndoNotice = slot;
    if (announce) {
      android.view.accessibility.AccessibilityManager service =
          getSystemService(android.view.accessibility.AccessibilityManager.class);
      if (service != null && service.isEnabled())
        undo.announceForAccessibility("Post deleted. Undo available next to Post.");
      else toast("削除しました · Undo is beside Post.");
    }
  }

  private int settingsTopic = -1;
  private SettingsSearchTarget pendingSettingsSearchTarget;
  private SettingsSearchReturn settingsSearchReturn, restoringSettingsSearch;
  private long searchRestoreTouch;

  private static final class SettingsSearchReturn {
    final String text, previousPage;
    final int selectionStart, selectionEnd, scrollY, topic;

    SettingsSearchReturn(EditText input, String previousPage, int scrollY, int topic) {
      text = input.getText().toString();
      this.previousPage = previousPage;
      selectionStart = input.getSelectionStart();
      selectionEnd = input.getSelectionEnd();
      this.scrollY = scrollY;
      this.topic = topic;
    }
  }

  private void openSettingSearchTarget(SettingsSearchTarget target) {
    EditText input = page.equals("search") ? searchEditor() : null;
    settingsSearchReturn = input == null ? null
        : new SettingsSearchReturn(input, previous, scroll == null ? 0 : scroll.getScrollY(), target.topic);
    pendingSettingsSearchTarget = target;
    try {
      settingsOverviewScroll = 0;
      go("settings", "open");
    } finally {
      pendingSettingsSearchTarget = null;
    }
  }

  private void revealSettingSearchTarget(SettingsSearchTarget match) {
    if (match == null || scroll == null) return;
    View row = body.findViewWithTag(match.tag());
    if (row == null) return;
    ScrollView viewport = scroll;
    View expectedBody = body;
    ViewTreeObserver observer = viewport.getViewTreeObserver();
    observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override public boolean onPreDraw() {
        if (observer.isAlive()) observer.removeOnPreDrawListener(this);
        if (scroll != viewport || body != expectedBody || !row.isAttachedToWindow()
            || !page.equals("settings") || settingsTopic != match.topic) return true;
        android.graphics.Rect bounds = new android.graphics.Rect(0, 0, row.getWidth(), row.getHeight());
        viewport.offsetDescendantRectToMyCoords(row, bounds);
        viewport.scrollTo(0, Math.max(0, bounds.top - dp(12)));
        if (!row.isInTouchMode()) row.requestFocus();
        android.view.accessibility.AccessibilityManager accessibility =
            getSystemService(android.view.accessibility.AccessibilityManager.class);
        if (accessibility != null && accessibility.isTouchExplorationEnabled())
          row.performAccessibilityAction(
              android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        Drawable outline = controlOutline(9, 2, accent);
        outline.setBounds(0, 0, row.getWidth(), row.getHeight());
        row.getOverlay().add(outline);
        handler.postDelayed(() -> row.getOverlay().remove(outline), 2000L);
        return true;
      }
    });
  }
  private int settingsOverviewScroll;
  private static final String[][] SETTING_TOPICS = {
      {"家", "画面配置", "がめんはいち", "Home layout", "ホーム画面・スライダーの位置"},
      {"色", "外観", "がいかん", "Appearance", "テーマ・表示モード・書体"},
      {"字", "言語設定", "げんごせってい", "Language", "読み方・あいさつ・名前"},
      {"音", "音と操作", "おととそうさ", "Sound and interaction", "操作音・振動・動き"},
      {"鍵", "権限と連携", "けんげんとれんけい", "Permissions and integrations", "既定のホーム・AnkiDroid"},
      {"再", "再生", "さいせい", "Playback", "再生バー・表示効果・通知アクセス"},
      {"保", "データ", "", "Data and backups", "バックアップ・使い方"}
  };
  private static final String[] SETTING_TOPIC_DETAILS = {
      "Home quick actions, shortcuts, weather, battery display, and the kana slider.",
      "Color palette, light and dark modes, CRT, and typeface.",
      "Japanese readings, greetings, and your name.",
      "Sound effects, haptics, volume, and motion.",
      "Manage the default Home app and optional Android access.",
      "Playback controls, visual effects, and optional notification access.",
      "Backup, restore, app updates, patch notes, and help."
  };

  private void settingsPage() {
    if (settingsTopic >= 0 && settingsTopic < SETTING_TOPICS.length) {
      String[] topic = SETTING_TOPICS[settingsTopic];
      boolean fromSearch = settingsSearchReturn != null && settingsSearchReturn.topic == settingsTopic;
      String backTitle = fromSearch ? "検索に戻る" : "設定に戻る";
      String backReading = fromSearch ? "けんさくにもどる" : "せっていにもどる";
      String backEnglish = fromSearch ? "Back to Search" : "Back to Settings";
      TextView back = button("‹  " + backTitle, backReading, backEnglish, this::closeSettingsTopic);
      inspectSetting(back, backTitle, backReading, backEnglish);
      back.setContentDescription(show(backTitle, backReading) + " · " + backEnglish);
      body.addView(back, lp(-1, -2));
      gap(body, 16);
      LinearLayout title = inspectSetting(label(topic[1], topic[2], 26), topic[1], topic[2], topic[3]);
      if ("kana".equals(get("language", "ruby"))) title.setContentDescription(show(topic[1], topic[2]));
      title.setAccessibilityHeading(true);
      body.addView(title, lp(-1, -2));
      gap(body, 12);
      switch (settingsTopic) {
        case 0:
          settingsGroupTitle("ホーム画面", "ホームがめん", "Home screen");
          homeLayouts();
          gap(body, 10);
          toggle(body, "練習の火", "れんしゅうのひ",
              "Practice flame. The 火 beside the battery works on Home, Kotoba, and Apps. Tap to mark or unmark today.",
              PracticeFlame.SHOW_PREF, false, this::render);
          gap(body, 18);
          drawerRailSettings();
          gap(body, 10);
          settingsSwitch(body, "横画面のアプリ選択", "よこがめんのアプリせんたく",
              "Horizontal app selection", flag(HORIZONTAL_DRAWER_PREF, false),
              enabled -> put(HORIZONTAL_DRAWER_PREF, enabled));
          body.addView(settingsCaption("横画面のアプリを左右に選べます。",
              "Select apps side to side in landscape. Portrait and Saved Words stay the same.",
              13, muted), lp(-1, -2));
          break;
        case 1: appearanceSettings(); break;
        case 2:
          languageSettings();
          gap(body, 12);
          toggle(body, "検索キーボード（ベータ）", "けんさくキーボード（ベータ）",
              "In-app Search keyboard (beta). Other text fields still use Android’s keyboard.",
              SEARCH_KEYBOARD_PREF, false);
          break;
        case 3: audioSettings(); break;
        case 4:
          permissionsCard();
          gap(body, 12);
          settingsGroupTitle("ポケットカメラ", "", "Pocket camera");
          toggle(body, "ポケットカメラ（ベータ）", "", "Enable the optional in-app retro camera.",
              PocketCamera.ENABLED, false, this::render);
          if (flag(PocketCamera.ENABLED, false))
            body.addView(settingsButton("カメラを開く", "カメラをひらく", "Open Pocket Cam",
                () -> startActivity(new Intent(this, PocketCamera.class))), lp(-1, -2));
          break;
        case 5: playbackSettings(); break;
        case 6: backupSettings(); break;
      }
      revealSettingSearchTarget(pendingSettingsSearchTarget);
      return;
    }
    LinearLayout title = inspectSetting(label("設定", "せってい", 29), "設定", "せってい", "Settings");
    if ("kana".equals(get("language", "ruby"))) title.setContentDescription(show("設定", "せってい"));
    title.setAccessibilityHeading(true);
    body.addView(title, lp(-1, -2));
    gap(body, 14);
    settingsTopicGroup("画面と言葉", "がめんとことば", "Screen and language", 0, 1, 2);
    settingsTopicGroup("音と再生", "おととさいせい", "Sound and playback", 3, 5);
    settingsTopicGroup("権限とデータ", "けんげんとデータ", "Permissions and data", 4, 6);
    TextView replaySetup = settingsButton("初回設定を見直す", "しょかいせっていをみなおす",
        "Review first-time setup", this::showSetupReplay);
    replaySetup.setTag(REPLAY_SETUP_CONTROL);
    body.addView(replaySetup, lp(-1, -2));
    gap(body, 8);
    try {
      String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
      body.addView(inspectSetting(text("彦星  " + version, 12, muted),
          "彦星", "ひこぼし", "Hikoboshi, version " + version + "."));
    } catch (PackageManager.NameNotFoundException ignored) {}
  }

  private void settingsGroupTitle(String japanese, String reading, String english) {
    LinearLayout title = inspectSetting(label(japanese, reading, 16, accent, muted, english),
        japanese, reading, english);
    if ("kana".equals(get("language", "ruby"))) title.setContentDescription(show(japanese, reading));
    title.setAccessibilityHeading(true);
    body.addView(title, lp(-1, -2));
    gap(body, 6);
  }

  private LinearLayout settingsActionGroup() {
    LinearLayout panel = col();
    panel.setBackground(menuSurface(14));
    // Together with the row padding, glyphs start 20dp from the panel edge.
    panel.setPaddingRelative(dp(14), dp(6), dp(14), dp(6));
    return panel;
  }

  private void settingsTopicGroup(String japanese, String reading, String english, int... topics) {
    settingsGroupTitle(japanese, reading, english);
    LinearLayout panel = settingsActionGroup();
    for (int target : topics) {
      String[] topic = SETTING_TOPICS[target];
      String detail = SETTING_TOPIC_DETAILS[target];
      LinearLayout item = settingsActionRow(panel, topic[0], topic[1], topic[2], topic[3],
          () -> openSettingsTopic(target));
      inspectSetting(item, topic[1], topic[2], topic[3] + ". " + detail);
      item.setMinimumHeight(dp(72));
      item.setContentDescription(show(topic[1], topic[2]) + " · " + topic[3] + ". " + detail);
      LinearLayout words = (LinearLayout) item.getChildAt(2);
      gap(words, 3);
      TextView caption = settingsCaption(topic[4], detail, 13, muted);
      caption.setOnClickListener(v -> item.performClick());
      caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      words.addView(caption, lp(-1, -2));
    }
    // Rows are divided inside one panel rather than boxed on top of separate lines.
    panel.removeViewAt(panel.getChildCount() - 1);
    body.addView(panel, lp(-1, -2));
    gap(body, 20);
  }

  private <V extends View> V inspectSetting(V view, String japanese, String reading, String english) {
    explainLabel(view, japanese, reading, english);
    view.setAccessibilityDelegate(ENGLISH_MEANING_ACTION);
    return view;
  }

  private TextView settingsButton(String label, String reading, String english, Runnable tap) {
    return inspectSetting(button(label, reading, english, tap), label, reading, english);
  }

  private TextView settingsCaption(String japanese, String english, int size, int color) {
    List<SettingsCaption.Part> parts = SettingsCaption.parts(japanese);
    String reading = SettingsCaption.reading(parts);
    String language = get("language", "ruby");
    CharSequence visible = japanese;
    if (language.equals("kana")) {
      visible = reading;
    } else if (language.equals("ruby")) {
      SpannableStringBuilder rubyText = new SpannableStringBuilder();
      for (SettingsCaption.Part part : parts) {
        int start = rubyText.length();
        rubyText.append(part.text);
        if (!part.reading.isEmpty() && !known(part.text + "|" + part.reading)) {
          rubyText.setSpan(new RubySpan(part.reading, color), start, rubyText.length(),
              Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
      }
      visible = rubyText;
    }
    if (englishGuides() && english != null && !english.equals(japanese)
        && english.length() <= 160 && !english.isEmpty()) {
      SpannableStringBuilder bilingual = new SpannableStringBuilder(english);
      bilingual.setSpan(new android.text.style.RelativeSizeSpan(.87f), 0, bilingual.length(),
          Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      bilingual.append('\n').append(japanese);
      visible = bilingual;
    }
    TextView caption = text(visible, size, color);
    if (english != null) inspectSetting(caption, japanese, reading, english);
    return caption;
  }

  private void openSettingsTopic(int topic) {
    settingsSearchReturn = null;
    if (settingsTopic < 0) settingsOverviewScroll = scroll == null ? 0 : scroll.getScrollY();
    settingsTopic = topic;
    if (scroll != null) scroll.scrollTo(0, 0);
    render();
  }

  private boolean closeSettingsTopic() {
    if (settingsTopic < 0 || expanding) return false;
    SettingsSearchReturn target = settingsSearchReturn;
    settingsSearchReturn = null;
    if (target != null && target.topic == settingsTopic) {
      settingsTopic = -1;
      page = "search";
      previous = target.previousPage;
      query = target.text;
      focusSearch = false;
      restoringSettingsSearch = target;
      try {
        render();
      } finally {
        restoringSettingsSearch = null;
      }
      sound("back");
      return true;
    }
    settingsTopic = -1;
    if (scroll != null) scroll.scrollTo(0, 0);
    render();
    ScrollView view = scroll;
    int y = settingsOverviewScroll;
    if (view != null && y > 0) view.post(() -> view.scrollTo(0, y));
    sound("back");
    return true;
  }

  private void drawerRailSettings() {
    LinearLayout panel = col();
    LinearLayout heading = label("スライダーの位置", "スライダーのいち", 17);
    heading.setContentDescription("スライダーの位置 · Slider position");
    inspectSetting(heading, "スライダーの位置", "スライダーのいち",
        "Choose which side shows the kana slider in Apps and Saved Words.");
    panel.addView(heading, lp(-1, -2));
    gap(panel, 4);
    panel.addView(settingsCaption("アプリと言葉で使いやすい側を選べます。", "Pick the side that’s easier to reach in Apps and Saved Words.", 13, muted), lp(-1, -2));
    gap(panel, 10);
    LinearLayout sides = row();
    boolean right = isDrawerRailOnRight();
    for (int i = 0; i < 2; i++) {
      boolean value = i == 1;
      String title = value ? "右" : "左";
      String reading = value ? "みぎ" : "ひだり";
      String english = value ? "Right" : "Left";
      boolean selected = right == value;
      if (value) gap(sides, 8);
      TextView pick = button(title, reading, english, () -> {
        if (isDrawerRailOnRight() == value) return;
        setDrawerRailOnRight(value);
        render();
      });
      inspectSetting(pick, title, reading, value
          ? "Put the kana slider on the right." : "Put the kana slider on the left.");
      pick.setText((selected ? "●  " : "○  ") + show(title, reading));
      pick.setSelected(selected);
      pick.setBackground(controlSurface(selected ? selectedPlate() : utilityPlate(true)));
      pick.setContentDescription(title + " · " + english);
      pick.setMinHeight(dp(54));
      sides.addView(pick, new LinearLayout.LayoutParams(0, -2, 1));
    }
    panel.addView(sides, lp(-1, -2));
    body.addView(panel, lp(-1, -2));
  }

  private static final String[] APPEARANCE_THEME_NAMES =
      {"Blue gray", "Ink black", "Forest green", "Sand"};

  private void appearanceSettings() {
    settingsGroupTitle("配色", "はいしょく", "Color palette");
    LinearLayout choices = col();
    int selectedTheme = Math.max(0, Math.min(themes.length - 1, integer("theme", 0)));
    for (int i = 0; i < themes.length; i++) {
      int target = i;
      boolean selected = selectedTheme == target;
      ThemePalette.Preview preview = ThemePalette.preview(target, lightNavigation, oledBlack);
      int rim = selected ? preview.accent : blend(preview.edge, preview.accent, .48f);
      ConsoleShellDrawable plate = bowedShell(dp(10), dp(selected ? 2f : 1.25f),
          preview.top, preview.bottom, rim);
      if (!lightNavigation) plate.neonOutline(preview.accent, selected ? .68f : .43f);
      LinearLayout color = choiceRow(choices, themes[i], themeRead[i], APPEARANCE_THEME_NAMES[i], selected, () -> {
        prefs.edit().putInt("theme", target).apply();
        render();
      }, plate, preview.ink, preview.reading, preview.marker);
      if (selected) color.setTag(SettingsSearchTarget.THEME.tag());
    }
    body.addView(choices);
    gap(body, 10);
    settingsGroupTitle("表示モード", "ひょうじモード", "Display mode. Your color palette still sets accents.");
    choice(
        body,
        "ダーク",
        "",
        "Dark mode",
        get("mode", AppearanceMode.DEFAULT).equals("dark"),
        () -> {
          put("mode", "dark");
          render();
        });
    choice(
        body,
        "ライト",
        "",
        "Light mode",
        get("mode", AppearanceMode.DEFAULT).equals("light"),
        () -> {
          put("mode", "light");
          render();
        });
    choice(
        body,
        "システム",
        "",
        "Follow Android appearance",
        get("mode", AppearanceMode.DEFAULT).equals("system"),
        () -> {
          put("mode", "system");
          render();
        });
    choice(
        body,
        "時刻に合わせる",
        "じこくにあわせる",
        "Follow your selected city or Tokyo: Light from 5:00 AM and Dark from 6:00 PM.",
        AppearanceMode.DAY_NIGHT.equals(get("mode", AppearanceMode.DEFAULT)),
        () -> {
          put("mode", AppearanceMode.DAY_NIGHT);
          render();
        });
    toggle(body, "OLEDブラック", "オーレッドブラック",
        "Use pure black whenever the display mode is dark, including at night in time-based mode. Light stays unchanged.",
        AppearanceMode.OLED_PREF, false, this::render);
    toggle(body, "季節の色", "きせつのいろ", "Glow in a different color for each season", "seasonColor", true);
    gap(body, 8);
    LinearLayout sample = col();
    sample.setPadding(dp(14), dp(12), dp(14), dp(12));
    sample.setBackground(menuOutline(utilityPlate(true), false));
    TextView sampleHeading = text(show("外観の見本", "がいかんのみほん"), 13, accent);
    TextView sampleType = text(show("彦星", "ひこぼし") + "　" + show("東京", "とうきょう") + "　ABC 123", 21, fg);
    TextView sampleStatus = text("", 13, fg);
    sampleStatus.setPadding(0, dp(4), 0, 0);
    for (TextView part : new TextView[] {sampleHeading, sampleType, sampleStatus}) {
      part.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      sample.addView(part, lp(-1, -2));
    }
    sample.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    updateAppearanceSample(sample, sampleStatus);
    body.addView(sample, lp(-1, -2));
    gap(body, 6);
    toggle(body, "CRTフィルター", "", "Static CRT scanlines and slightly darker corners.",
        "crtFilter", CrtFilterStyle.DEFAULT_ENABLED, () -> {
          // The activity-wide foreground already applies the effect to this sample.
          applyCrtFilter();
          updateAppearanceSample(sample, sampleStatus);
        });
    typefaceSettings();
  }

  private void updateAppearanceSample(LinearLayout sample, TextView status) {
    int theme = Math.max(0, Math.min(themes.length - 1, integer("theme", 0)));
    boolean byClock = AppearanceMode.DAY_NIGHT.equals(get("mode", AppearanceMode.DEFAULT));
    boolean tokyo = flag("tokyo", false);
    String display = oledBlack ? "OLEDブラック" : lightNavigation ? "ライト" : "ダーク";
    HomeWeather.City city = HomeWeather.City.selected(tokyo, homeCity());
    String mode = byClock ? city.japanese + "・" + display : display;
    String face = pixelStyle() ? "ドット" : show("標準", "ひょうじゅん");
    boolean crt = flag("crtFilter", CrtFilterStyle.DEFAULT_ENABLED);
    String line = show(themes[theme], themeRead[theme]) + "・" + mode + "\n"
        + face + "・CRT " + (crt ? "オン" : "オフ");
    status.setText(line);
    sample.setContentDescription("外観の見本 · 彦星、東京、ABC 123 · " + line);
    String activeDisplay = oledBlack ? "OLED black" : lightNavigation ? "Light" : "Dark";
    inspectSetting(sample, "外観の見本", "がいかんのみほん",
        "Appearance sample. " + APPEARANCE_THEME_NAMES[theme] + " palette. " + activeDisplay
        + (byClock ? " according to the " + city.english + " clock." : ".")
        + (pixelStyle() ? " Pixel typeface." : " Standard typeface.")
        + (crt ? " CRT filter on." : " CRT filter off.")
        + " The Japanese sample reads Hikoboshi and Tokyo.");
  }

  private void typefaceSettings() {
    gap(body, 17);
    settingsGroupTitle("文字の書体", "もじのしょたい",
        "Typeface. English and Japanese interface text follow your selection. Tiny Japanese reading guides stay in the standard font.");
    LinearLayout standard = choice(body, "標準", "ひょうじゅん", "Standard system typeface and smooth playback controls.", !pixelStyle(), () -> {
      put(PIXEL_TYPEFACE, false);
      render();
    });
    standard.setTag(SettingsSearchTarget.FONT.tag());
    if (pixelTypeface() != null) {
      LinearLayout pixel = choice(body, "ドット（16×16）", "", "Japanese pixel typeface with matching pixel-style playback controls.",
          pixelStyle(), () -> {
            put(PIXEL_TYPEFACE, true);
            render();
          });
      pixel.setTag(SettingsSearchTarget.PIXEL_FONT.tag());
    } else {
      String unavailable = "ドット書体を使えません";
      TextView unavailableLabel = inspectSetting(text(unavailable, 13, muted), unavailable,
          "ドットしょたいをつかえません", "The Japanese pixel typeface is unavailable in this build.");
      unavailableLabel.setTag(SettingsSearchTarget.PIXEL_FONT.tag());
      body.addView(unavailableLabel, lp(-1, -2));
    }
  }

  private void languageSettings() {
    settingsGroupTitle("日本語の表示", "にほんごのひょうじ", "Japanese text style");
    choice(
        body,
        "ひらがな",
        "",
        "Show Japanese readings in kana",
        get("language", "ruby").equals("kana"),
        () -> {
          put("language", "kana");
          render();
        });
    choice(
        body,
        "振り仮名",
        "ふりがな",
        "Show readings above kanji",
        get("language", "ruby").equals("ruby"),
        () -> {
          put("language", "ruby");
          render();
        });
    choice(
        body,
        "漢字",
        "かんじ",
        "Show kanji without readings",
        get("language", "ruby").equals("kanji"),
        () -> {
          put("language", "kanji");
          render();
        });
    choice(
        body,
        "英語ガイド",
        "えいごガイド",
        "Keep Japanese headings and use short English hints instead of furigana. Stories and Reader text stay in Japanese.",
        get("language", "ruby").equals("english"),
        () -> {
          put("language", "english");
          render();
        });
    gap(body, 18);
    settingsGroupTitle("あいさつ", "", "Greetings");
    toggle(body, "やさしいあいさつ", "", "Use simpler Japanese for greetings", "simpleGreeting", false);
    gap(body, 8);
    settingsLabel("名前", "なまえ", "Name used in greetings. Enter it in katakana.");
    EditText n = input("カタカナ");
    n.setContentDescription("あいさつに使う名前 · Name used in greetings");
    n.setText(get("name", ""));
    n.setSingleLine(true);
    n.setMinHeight(dp(52));
    body.addView(n, lp(-1, -2));
    gap(body, 8);
    body.addView(
        settingsButton(
            "保存",
            "ほぞん",
            "Save your name in katakana",
            () -> {
              put("name", n.getText().toString().trim());
              sound("complete");
              InputMethodManager keyboard = getSystemService(InputMethodManager.class);
              if (keyboard != null) keyboard.hideSoftInputFromWindow(n.getWindowToken(), 0);
              toast(n.getText().toString().trim().isEmpty()
                  ? "名前を消しました。 · Greeting name cleared."
                  : "名前を保存しました。 · Greeting name saved.");
            }),
        lp(-1, -2));
  }

  private void audioSettings() {
    settingsGroupTitle("操作音と振動", "そうさおんとしんどう", "Sound effects and haptics");
    toggle(body, "操作音", "そうさおん", "Play short sounds when you interact", "sounds", true,
        () -> { if (!flag("sounds", true)) releaseUiSounds(); });
    toggle(body, "操作時の振動", "そうさじのしんどう",
        "Hikoboshi’s own tactile feedback for navigation, Examine, and confirmations. "
            + "Independent of its sound switch; Android may still limit vibration.",
        LAUNCHER_HAPTICS, false, () -> {
          if (!flag(LAUNCHER_HAPTICS, false)) cancelLauncherHaptics();
          else queueHaptic("complete");
        });
    addHapticStrengthChoices();
    body.addView(inspectSetting(button("振動を試す", "しんどうをためす", "Try haptics", () -> {
      if (!flag(LAUNCHER_HAPTICS, false)) {
        toast("操作時の振動をオンにしてください。Turn on haptics first.");
      } else queueHaptic("preview");
    }), "振動を試す", "しんどうをためす", "Try Hikoboshi’s confirmation pulse."), lp(-1, -2));
    gap(body, 16);
    settingsGroupTitle("動き", "うごき", "Motion");
    toggle(body, "アニメーション", "", "Animate buttons, page changes, and playback effects.",
        "motion", true, this::render);
    gap(body, 12);
    settingsGroupTitle("音量", "おんりょう", "Hikoboshi effects volume. Uses Android media volume.");
    TextView volumeValue = text("", 14, accent);
    volumeValue.setGravity(Gravity.END);
    volumeValue.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    SeekBar vol = new SeekBar(this);
    vol.setMax(100);
    vol.setContentDescription("操作音の音量 · Sound effect volume");
    vol.setProgress(integer("volume", 65));
    volumeValue.setText(vol.getProgress() + "%");
    body.addView(volumeValue, lp(-1, -2));
    vol.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar v) {}

          public void onProgressChanged(SeekBar v, int x, boolean user) {
            volumeValue.setText(x + "%");
            if (user) prefs.edit().putInt("volume", x).apply();
          }

          public void onStopTrackingTouch(SeekBar v) {
            sound("select");
          }
        });
    body.addView(vol, lp(-1, 48));
    body.addView(settingsButton("試聴", "しちょう", "Play a test sound", () -> {
      AudioManager audio = getSystemService(AudioManager.class);
      if (!flag("sounds", true)) toast("操作音をオンにしてください。Turn on sound effects first.");
      else if (integer("volume", 65) == 0)
        toast("彦星の音量を上げてください。Raise Hikoboshi’s sound volume.");
      else if (audio != null && audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0)
        toast("端末のメディア音量を上げてください。Raise Android media volume.");
      else {
        pressFeedback.audioHandledDirectly();
        uiAudio.play("complete", Math.max(0, Math.min(100, integer("volume", 65))) / 100f,
            () -> handler.post(() -> {
              if (active && !isDestroyed() && flag("sounds", true))
                toast("試聴できませんでした。Could not play the test sound.");
            }));
      }
    }), lp(-1, -2));
  }

  private void addHapticStrengthChoices() {
    settingsLabel("振動の強さ", "しんどうのつよさ",
        "Hikoboshi haptic strength. Uses amplitude where the motor supports it, and pulse length otherwise.");
    gap(body, 5);
    boolean stacked = getResources().getConfiguration().fontScale >= 1.25f
        || getResources().getConfiguration().screenWidthDp < 320;
    LinearLayout choices = stacked ? col() : row();
    int current = Math.max(0, Math.min(2, integer(HAPTIC_STRENGTH, 1)));
    String[] names = {"弱め", "標準", "強め"};
    String[] readings = {"よわめ", "ひょうじゅん", "つよめ"};
    String[] descriptions = {"Soft haptics", "Balanced haptics", "Strong haptics"};
    for (int i = 0; i < names.length; i++) {
      int strength = i;
      boolean selected = i == current;
      TextView choice = settingsButton(names[i], readings[i], descriptions[i], () -> {
        if (strength != current) prefs.edit().putInt(HAPTIC_STRENGTH, strength).apply();
        queueHaptic("preview");
        if (strength != current) render();
      });
      choice.setText((selected ? "● " : "○ ") + show(names[i], readings[i]));
      choice.setSelected(selected);
      choice.setBackground(controlSurface(selected ? selectedPlate() : utilityPlate(true)));
      choice.setContentDescription(names[i] + " · " + descriptions[i] + (selected ? " · 選択中" : ""));
      if (i > 0) gap(choices, 6);
      choices.addView(choice, stacked ? lp(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1f));
    }
    body.addView(choices);
    gap(body, 6);
  }

  private static final String UPDATE_PREFS = "official_updates";
  private static final String VERIFIED_UPDATE_TICKET = "verified_ticket";
  private static final String UPDATE_CURRENT_MESSAGE = "最新版を使用中です。";
  private final java.util.concurrent.ThreadPoolExecutor updateIo = IdleWorker.serial("Hikoboshi-update", 3_000L);
  private final Runnable updateOnOpen = () -> checkAppUpdate(false);
  private volatile boolean updateForeground, updateAutomatic = true;
  private UpdatePolicy.Track updateTrack = UpdatePolicy.Track.STABLE;
  private volatile long updateTrackEpoch, updateForegroundLease;
  private boolean updateBusy, updateUnsupported, updateDownloading;
  private volatile boolean updateCancelDownload;
  private OfficialUpdates.Release nextUpdate;
  private VerifiedUpdateTicket verifiedUpdate;
  private long verifiedUpdateReadEpoch = -1L;
  private boolean updateCacheCleanupQueued, updateVerifyingCache, updateRowsDirty;
  private LinearLayout updateRows;
  private String updateMessageJa = "端末内のデータを残したまま更新できます。";
  private String updateMessageEn = "Official updates keep your words and settings.";

  private SharedPreferences updatePrefs() {
    return getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE);
  }

  private void scheduleUpdateCacheCleanup() {
    if (updateCacheCleanupQueued || updateIo.isShutdown()
        || !UpdatePolicy.PACKAGE.equals(getPackageName())) return;
    updateCacheCleanupQueued = true;
    Context application = getApplicationContext();
    updateIo.execute(() -> OfficialUpdates.cleanCache(application));
  }

  private boolean restoreVerifiedUpdate() {
    if (!updateForeground || !screenInteractive || updateBusy || updateUnsupported || updateIo.isShutdown()
        || verifiedUpdateReadEpoch == updateTrackEpoch
        || !UpdatePolicy.PACKAGE.equals(getPackageName())) return false;
    long epoch = updateTrackEpoch;
    long lease = updateForegroundLease;
    verifiedUpdateReadEpoch = epoch;
    SharedPreferences prefs = updatePrefs();
    String snapshot = prefs.getString(VERIFIED_UPDATE_TICKET, null);
    VerifiedUpdateTicket ticket = VerifiedUpdateTicket.decode(snapshot);
    if (ticket == null) {
      if (snapshot != null) prefs.edit().remove(VERIFIED_UPDATE_TICKET).apply();
      return false;
    }
    if (!updateTrack.permits(ticket.tag)) return false;
    updateBusy = true;
    updateVerifyingCache = true;
    refreshUpdateSettings();
    Context application = getApplicationContext();
    updateIo.execute(() -> {
      VerifiedUpdateTicket.Reverification outcome;
      try {
        outcome = OfficialUpdates.reverify(application, ticket,
            () -> epoch != updateTrackEpoch || lease != updateForegroundLease
                || !updateForeground || !screenInteractive)
            ? VerifiedUpdateTicket.Reverification.VERIFIED : VerifiedUpdateTicket.Reverification.REJECTED;
      } catch (OfficialUpdates.InvalidPackage invalid) {
        outcome = VerifiedUpdateTicket.Reverification.REJECTED;
      } catch (java.io.IOException | RuntimeException unavailable) {
        // A cancelled lifecycle or transient storage failure is not proof of invalidity.
        outcome = VerifiedUpdateTicket.Reverification.RETRY;
      }
      VerifiedUpdateTicket.Reverification finalOutcome = outcome;
      handler.post(() -> {
        if (isFinishing() || isDestroyed() || !finishUpdateWork(epoch)) return;
        if (VerifiedUpdateTicket.sameRequest(epoch, updateTrackEpoch, snapshot,
            prefs.getString(VERIFIED_UPDATE_TICKET, null))) {
          // If a newer foreground event happened while we were busy, spend its
          // missed retry now. A plain I/O failure must not spin on the same lease.
          verifiedUpdateReadEpoch = finalOutcome.completedEpoch(epoch);
          if (finalOutcome == VerifiedUpdateTicket.Reverification.REJECTED)
            prefs.edit().remove(VERIFIED_UPDATE_TICKET).apply();
          if (finalOutcome == VerifiedUpdateTicket.Reverification.VERIFIED) {
            verifiedUpdate = ticket;
            updateStatus("検証が完了しました。", "Verified. Tap Install to continue.");
            scheduleAppUpdateCheck();
            return;
          }
        }
        if (finalOutcome == VerifiedUpdateTicket.Reverification.RETRY
            && lease != updateForegroundLease && restoreVerifiedUpdate()) return;
        refreshUpdateSettings();
        scheduleAppUpdateCheck();
      });
    });
    return true;
  }

  private void scheduleAppUpdateCheck() {
    handler.removeCallbacks(updateOnOpen);
    if (!updateForeground || !screenInteractive || updateBusy || updateUnsupported
        || !UpdatePolicy.PACKAGE.equals(getPackageName())) return;
    SharedPreferences settings = updatePrefs();
    updateAutomatic = settings.getBoolean("auto", true);
    if (updateAutomatic && UpdatePolicy.checkDue(System.currentTimeMillis(),
        settings.getLong(updateTrack.preferenceKey("attempt"), 0),
        settings.getLong(updateTrack.preferenceKey("success"), 0))) {
      handler.postDelayed(updateOnOpen, 10_000L);
    }
  }

  private void changeUpdateTrack(boolean beta) {
    UpdatePolicy.Track selected = beta ? UpdatePolicy.Track.BETA : UpdatePolicy.Track.STABLE;
    if (selected == updateTrack) return;
    updateTrack = selected;
    updateTrackEpoch++;
    updatePrefs().edit().putString("track", selected.value).apply();
    nextUpdate = null;
    verifiedUpdate = null;
    updateStatus(beta ? "ベータ版と安定版を確認します。" : "安定版のみ確認します。",
        beta ? "Beta is on. Check for official previews and stable releases."
             : "Stable is on. Your installed version hasn’t changed.");
    restoreVerifiedUpdate();
    scheduleAppUpdateCheck();
  }

  // An earlier check/download can finish after a switch, even if the user switched back.
  // It may release the busy state, but must not change the visible offer or cache grant.
  private boolean finishUpdateWork(long epoch) {
    updateBusy = false;
    updateDownloading = false;
    updateVerifyingCache = false;
    if (epoch == updateTrackEpoch) return true;
    refreshUpdateSettings();
    restoreVerifiedUpdate();
    scheduleAppUpdateCheck();
    return false;
  }

  private boolean finishUpdateCheck(long epoch, SharedPreferences settings, String attemptKey,
      long startedAt, long previousAttempt) {
    if (epoch != updateTrackEpoch) {
      long recorded = settings.getLong(attemptKey, 0);
      long restored = UpdatePolicy.attemptAfterCancelledSwitch(recorded, startedAt, previousAttempt);
      if (recorded != restored) settings.edit().putLong(attemptKey, restored).apply();
    }
    return finishUpdateWork(epoch);
  }

  private boolean updateSettingsVisible() {
    return updateForeground && screenInteractive && page.equals("settings") && settingsTopic == 6;
  }

  private void refreshUpdateSettings() {
    updateRowsDirty = true;
    if (!updateSettingsVisible() || updateRows == null || updateRows.getParent() != body) return;
    populateUpdateStatusRows(updateRows);
  }

  private void updateStatus(String japanese, String english) {
    updateMessageJa = japanese;
    updateMessageEn = english;
    refreshUpdateSettings();
  }

  private void checkAppUpdate(boolean manual) {
    if (!updateForeground || !screenInteractive || updateUnsupported || updateBusy || updateIo.isShutdown()) return;
    if (manual && restoreVerifiedUpdate()) return;
    SharedPreferences local = updatePrefs();
    UpdatePolicy.Track track = updateTrack;
    long epoch = updateTrackEpoch;
    String attemptKey = track.preferenceKey("attempt");
    String successKey = track.preferenceKey("success");
    String announcedKey = track.preferenceKey("announced");
    long now = System.currentTimeMillis();
    long previousAttempt = local.getLong(attemptKey, 0);
    if (!manual && (!local.getBoolean("auto", true) || !UpdatePolicy.checkDue(now,
        previousAttempt, local.getLong(successKey, 0)))) return;
    ConnectivityManager net = getSystemService(ConnectivityManager.class);
    NetworkCapabilities caps = net == null ? null : net.getNetworkCapabilities(net.getActiveNetwork());
    if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
      if (manual) updateStatus("インターネットに接続されていません。", "No internet connection. Try again when online.");
      return;
    }
    updateBusy = true;
    VerifiedUpdateTicket previouslyVerified = verifiedUpdate;
    local.edit().putLong(attemptKey, now).apply();
    if (manual) updateStatus("更新を確認中…", "Checking GitHub Releases…");
    updateIo.execute(() -> {
      try {
        PackageInfo installed = OfficialUpdates.installed(this);
        if (!OfficialUpdates.isOfficial(installed)) {
          handler.post(() -> {
            if (!finishUpdateCheck(epoch, local, attemptKey, now, previousAttempt)) return;
            updateUnsupported = true;
            updateStatus("このビルドは自動更新に対応していません。", "Updates are available only in the official signed standalone app.");
          });
          return;
        }
        java.util.function.BooleanSupplier cancelled = () -> UpdatePolicy.metadataCancelled(
            epoch, updateTrackEpoch, updateForeground, screenInteractive, manual, updateAutomatic);
        OfficialUpdates.Release result = OfficialUpdates.check(installed.versionName, track, cancelled);
        boolean available = result != null && previouslyVerified != null
            && UpdateCache.stillVerified(UpdateFileProvider.directory(this), previouslyVerified.digest,
                previouslyVerified.digest, result.size)
            && previouslyVerified.matchesOffer(result.tag, result.sha256, result.size,
                () -> OfficialUpdates.releaseDigest(result, cancelled));
        handler.post(() -> {
          if (isFinishing() || isDestroyed()
              || !finishUpdateCheck(epoch, local, attemptKey, now, previousAttempt)) return;
          local.edit().putLong(successKey, System.currentTimeMillis()).apply();
          boolean keepVerified = available && java.util.Objects.equals(previouslyVerified, verifiedUpdate);
          nextUpdate = result;
          if (!keepVerified) {
            verifiedUpdate = null;
            if (previouslyVerified != null && previouslyVerified.encode()
                .equals(local.getString(VERIFIED_UPDATE_TICKET, null)))
              local.edit().remove(VERIFIED_UPDATE_TICKET).apply();
          }
          if (result == null) {
            if (manual || updateSettingsVisible()) updateStatus(UPDATE_CURRENT_MESSAGE,
                track == UpdatePolicy.Track.BETA ? "No newer beta or stable release is available."
                    : "No newer stable release is available.");
          } else {
            if (keepVerified) updateStatus("検証が完了しました。", "Verified. Tap Install to continue.");
            else updateStatus("更新できます： " + result.label(),
                "Version " + result.label() + " is available.");
            if (!manual && updateForeground && screenInteractive && updateAutomatic && !updateSettingsVisible()
                && !result.label().equals(local.getString(announcedKey, ""))) {
              local.edit().putString(announcedKey, result.label()).apply();
              toast("更新があります · Update available in Settings");
            }
          }
        });
      } catch (OfficialUpdates.FeedUnavailable unavailable) {
        handler.post(() -> {
          if (!finishUpdateCheck(epoch, local, attemptKey, now, previousAttempt)) return;
          local.edit().putLong(successKey, System.currentTimeMillis()).apply();
          if (manual || updateSettingsVisible()) updateStatus("更新情報はまだ公開されていません。", "GitHub’s release feed is unavailable or not public yet.");
        });
      } catch (java.io.InterruptedIOException cancelled) {
        handler.post(() -> {
          if (!finishUpdateCheck(epoch, local, attemptKey, now, previousAttempt)) return;
          if (manual || updateSettingsVisible()) updateStatus("更新を確認できませんでした。", "Couldn’t check for updates. Try again when connected.");
        });
      } catch (Exception error) {
        handler.post(() -> {
          if (!finishUpdateCheck(epoch, local, attemptKey, now, previousAttempt)) return;
          if (manual || updateSettingsVisible()) updateStatus("更新を確認できませんでした。", "Couldn’t check for updates. Try again when connected.");
        });
      }
    });
  }

  private void updateSettingRows() {
    if (!UpdatePolicy.PACKAGE.equals(getPackageName())) return;
    gap(body, 14);
    settingsGroupTitle("アプリの更新", "アプリのこうしん", "App updates");
    updateAutomatic = updatePrefs().getBoolean("auto", true);
    settingsSwitch(body, "更新の自動確認", "こうしんのじどうかくにん",
        "Check for releases while Hikoboshi is open. Downloads and installs always ask first.",
        updateAutomatic, enabled -> {
          updateAutomatic = enabled;
          updatePrefs().edit().putBoolean("auto", enabled).apply();
          if (enabled) scheduleAppUpdateCheck();
          else handler.removeCallbacks(updateOnOpen);
        });
    settingsSwitch(body, "ベータ版を受け取る", "ベータばんをうけとる",
        "Opt in to official beta updates. Returning to Stable does not downgrade the installed app.",
        updateTrack == UpdatePolicy.Track.BETA, this::changeUpdateTrack);
    updateRows = new LinearLayout(this);
    updateRows.setOrientation(LinearLayout.VERTICAL);
    body.addView(updateRows, lp(-1, -2));
    populateUpdateStatusRows(updateRows);
  }

  private void populateUpdateStatusRows(LinearLayout rows) {
    updateRowsDirty = false;
    rows.removeAllViews();
    rows.addView(settingsCaption(
        updateTrack == UpdatePolicy.Track.BETA ? "更新先：ベータ版と安定版" : "更新先：安定版",
        updateTrack == UpdatePolicy.Track.BETA ? "Update track: Beta and Stable" : "Update track: Stable",
        13, muted), lp(-1, -2));
    View headline = updateVerifyingCache
        ? settingsCaption("更新ファイルを検証中…", "Checking downloaded update…", 13, muted)
        : UPDATE_CURRENT_MESSAGE.equals(updateMessageJa)
        ? settingsCaption(updateMessageJa, updateMessageEn, 13, muted)
        : inspectSetting(label(updateMessageJa, "", 13, muted, muted, updateMessageEn),
            updateMessageJa, "", updateMessageEn);
    headline.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    rows.addView(headline, lp(-1, -2));
    if (updateDownloading) {
      rows.addView(settingsButton("ダウンロードを中止", "ダウンロードをちゅうし",
          "Cancel update download", () -> updateCancelDownload = true), lp(-1, -2));
    }
    if (!updateBusy && !updateUnsupported) {
      rows.addView(settingsButton("更新を確認", "こうしんをかくにん", "Check for updates",
          () -> checkAppUpdate(true)), lp(-1, -2));
      if (verifiedUpdate != null && updateTrack.permits(verifiedUpdate.tag)) {
        String version = verifiedUpdate.tag.label();
        String channelJa = verifiedUpdate.tag.preview() ? "ベータ版" : "安定版";
        String channelEn = verifiedUpdate.tag.preview() ? "Beta" : "Stable";
        rows.addView(settingsCaption(version + " · " + channelJa, version + " · " + channelEn, 13, muted),
            lp(-1, -2));
        rows.addView(settingsButton("更新をインストール", "こうしんをインストール",
            "Install verified update " + version + " (" + channelEn + ")", this::installVerifiedUpdate), lp(-1, -2));
      } else if (nextUpdate != null) {
        rows.addView(settingsButton("ダウンロード", "", "Download Hikoboshi " + nextUpdate.label(),
            this::confirmUpdateDownload), lp(-1, -2));
      }
    }
  }

  private void confirmUpdateDownload() {
    OfficialUpdates.Release release = nextUpdate;
    if (updateBusy || release == null || !updateTrack.permits(release.tag)) return;
    int mb = (int) Math.ceil(release.size / 1_000_000.0);
    showConsole(dialogBuilder()
        .setMessage("Hikoboshi " + release.label() + " · 約 " + mb + " MB\n\n"
            + (release.tag.preview() ? "This is a beta release and may be less stable. " : "")
            + "The app will verify this download before Android asks you to install it. "
            + "Your words and settings will stay in place.")
        .setNegativeButton("戻る", null)
        .setPositiveButton("ダウンロード", (dialog, which) -> downloadUpdate(release)),
        "アプリの更新");
  }

  private void downloadUpdate(OfficialUpdates.Release release) {
    if (updateBusy || nextUpdate != release || !updateTrack.permits(release.tag) || updateIo.isShutdown()) return;
    long epoch = updateTrackEpoch;
    updateBusy = true;
    updateDownloading = true;
    updateCancelDownload = false;
    verifiedUpdate = null;
    updateStatus("ダウンロードと検証中…", "Downloading and verifying…");
    updateIo.execute(() -> {
      try {
        String checked = OfficialUpdates.download(this, release,
            () -> updateCancelDownload || epoch != updateTrackEpoch);
        handler.post(() -> {
          if (isFinishing() || isDestroyed() || !finishUpdateWork(epoch)) return;
          verifiedUpdate = new VerifiedUpdateTicket(release.tag, checked, release.size);
          updatePrefs().edit().putString(VERIFIED_UPDATE_TICKET, verifiedUpdate.encode()).apply();
          updateStatus("検証が完了しました。", "Verified. Tap Install to continue.");
          if (updateForeground && !updateSettingsVisible())
            toast("検証済み · Install from Settings");
        });
      } catch (java.io.InterruptedIOException cancelled) {
        handler.post(() -> {
          if (!finishUpdateWork(epoch)) return;
          if (updateCancelDownload) updateStatus("ダウンロードを中止しました。", "Download cancelled.");
          else updateStatus("ダウンロードできませんでした。", "Download timed out. Try again.");
        });
      } catch (OfficialUpdates.InvalidPackage error) {
        handler.post(() -> {
          if (!finishUpdateWork(epoch)) return;
          updateStatus("更新ファイルを検証できませんでした。", "The APK failed verification and was not installed.");
        });
      } catch (Exception error) {
        handler.post(() -> {
          if (!finishUpdateWork(epoch)) return;
          updateStatus("ダウンロードできませんでした。", "Download failed. Check the connection and available storage.");
        });
      }
    });
  }

  private void installVerifiedUpdate() {
    VerifiedUpdateTicket ticket = verifiedUpdate;
    if (!updateForeground || ticket == null || !updateTrack.permits(ticket.tag)) return;
    if (!UpdateFileProvider.file(this, ticket.digest).isFile()) {
      SharedPreferences prefs = updatePrefs();
      if (ticket.encode().equals(prefs.getString(VERIFIED_UPDATE_TICKET, null)))
        prefs.edit().remove(VERIFIED_UPDATE_TICKET).apply();
      verifiedUpdate = null;
      updateStatus("更新ファイルをもう一度ダウンロードしてください。", "Download the update again before installing.");
      return;
    }
    if (!getPackageManager().canRequestPackageInstalls()) {
      showConsole(dialogBuilder().setMessage(
          "Android の設定で「この提供元を許可」を有効にして、ここに戻ってください。\n\n"
          + "Android needs permission to install from Hikoboshi. After allowing it, return and tap Install again.")
          .setNegativeButton("後で", null)
          .setPositiveButton("権限を開く", (dialog, which) -> {
            try {
              startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                  Uri.parse("package:" + getPackageName())));
            } catch (ActivityNotFoundException | SecurityException unavailable) {
              toast("Android のインストール設定を開けません");
            }
          }), "インストールの許可");
      return;
    }
    try {
      Uri apk = UpdateFileProvider.uri(this, ticket.digest);
      Intent install = new Intent(Intent.ACTION_VIEW).setDataAndType(apk, UpdateFileProvider.MIME);
      install.setClipData(ClipData.newRawUri("Hikoboshi update", apk));
      install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      startActivity(install);
    } catch (ActivityNotFoundException | SecurityException unavailable) {
      updateStatus("Android のインストーラーを開けません。", "Android’s package installer couldn’t open the update.");
    }
  }

  private void backupSettings() {
    LinearLayout backups = settingsActionGroup();
    LinearLayout save = settingsActionRow(
        backups,
        "保",
        "バックアップを保存",
        "バックアップをほぞん",
        "Save a local Hikoboshi backup",
        () -> backupFile(false));
    inspectSetting(save, "バックアップを保存", "バックアップをほぞん", "Save a local Hikoboshi backup.");
    LinearLayout restore = settingsActionRow(
        backups,
        "復",
        "バックアップを復元",
        "バックアップをふくげん",
        "Restore a local Hikoboshi backup",
        () -> backupFile(true));
    inspectSetting(restore, "バックアップを復元", "バックアップをふくげん",
        "Choose a local Hikoboshi backup to restore. You will be asked to confirm.");
    backups.removeViewAt(backups.getChildCount() - 1);
    body.addView(backups, lp(-1, -2));
    gap(body, 8);
    SharedPreferences releasePrefs = getSharedPreferences(ReleaseNotes.PREFS, MODE_PRIVATE);
    settingsSwitch(body, "更新内容の自動表示", "こうしんないようのじどうひょうじ",
        "Automatically show What's New after future updates.",
        releasePrefs.getBoolean(ReleaseNotes.SHOW_AUTOMATICALLY, true), enabled -> {
          SharedPreferences.Editor edit = releasePrefs.edit()
              .putBoolean(ReleaseNotes.SHOW_AUTOMATICALLY, enabled);
          if (enabled) {
            // Re-enabling applies to future versions, not the current notes the user skipped.
            try {
              long installedCode = getPackageManager().getPackageInfo(getPackageName(), 0)
                  .getLongVersionCode();
              edit.putLong(ReleaseNotes.HANDLED_VERSION, ReleaseNotes.handledThrough(
                  installedCode, releasePrefs.getLong(ReleaseNotes.HANDLED_VERSION, 0L)));
            } catch (PackageManager.NameNotFoundException ignored) {
              // Keep the preference even if Android cannot supply a package version.
            }
          }
          edit.apply();
        });
    body.addView(settingsButton("使い方と出典", "つかいかたとしゅってん", "Help and credits", this::showHelp), lp(-1, -2));
    updateSettingRows();
  }

  private void homeLayouts() {
    String[] ids = {FavoriteGridLayout.LIST, FavoriteGridLayout.GRID}, names = {"リスト", "グリッド"};
    String[] descriptions = {"List. Show shortcuts in a list.", "Grid. Fit shortcut tiles to the Home screen."};
    String current = FavoriteGridLayout.arrangement(get("layout", FavoriteGridLayout.GRID));
    for (int i = 0; i < ids.length; i++) {
      final String key = ids[i];
      choice(body, names[i], "", descriptions[i], current.equals(key), () -> {
        put("layout", key);
        render();
      });
    }
    TextView quick = settingsButton("クイック操作", "クイックそうさ", "Remap the four Home quick actions", null);
    quick.setTag(SettingsSearchTarget.HOME_QUICK_ACTIONS.tag());
    quick.setOnClickListener(view -> performWithFeedback("select", () -> showQuickActionEditor(quick)));
    body.addView(quick, lp(-1, -2));
    TextView city = settingsButton("ホーム都市", "ホームとし",
        "Home city · " + homeCity().english, null);
    city.setText(show("ホーム都市", "ホームとし") + " · " + homeCity().japanese);
    city.setOnClickListener(view ->
        performWithFeedback("select", () -> showHomeCityPicker(city, false)));
    body.addView(city, lp(-1, -2));
    toggle(body, "天気を表示", "てんきをひょうじ",
        "Show weather for your Home city and Tokyo from Open-Meteo. No device location is used.",
        "homeWeather", true, this::updateHomeWeather);
    if (page.equals("settings")) {
      toggle(body, "80％を満充電として表示", "はちじゅっぱーせんとをまんじゅうでんとしてひょうじ",
          "Scale Hikoboshi’s battery display: 80% actual reads 100%, and 40% reads 50%. This does not change charging.",
          BatteryDisplayScale.PREF, false, this::updateDeviceIndicators);
    }
  }

  private boolean notificationAccess() {
    NotificationManager manager = getSystemService(NotificationManager.class);
    return manager != null && manager.isNotificationListenerAccessGranted(mediaComponent());
  }

  private String permissionState() {
    return holdsHome() + ":" + notificationAccess() + ":" + AnkiExport.available(this)
        + ":" + (checkSelfPermission(AnkiExport.permission(this)) == PackageManager.PERMISSION_GRANTED);
  }

  private void permissionsCard() {
    lastHomePermissionState = permissionState();
    if (settingsTopic != 4) {
      settingsLabel("権限と連携", "けんげんとれんけい", "Permissions and integrations");
      gap(body, 8);
    }
    LinearLayout card = settingsActionGroup();
    body.addView(settingsCaption("再生とAnkiDroidの連携は任意です。",
        "Choose Hikoboshi as the Home app in Android. Playback access and direct AnkiDroid export are optional.",
        14, muted), lp(-1, -2));
    gap(body, 10);
    permissionRow(card, "家", "ホームアプリ", "ホームアプリ", "Default Home app",
        holdsHome() ? "彦星を使用中" : "彦星は未設定", this::chooseHome);
    boolean anki = AnkiExport.available(this);
    boolean granted = checkSelfPermission(AnkiExport.permission(this)) == PackageManager.PERMISSION_GRANTED;
    permissionRow(card, "語", "AnkiDroid へのアクセス", "AnkiDroid へのアクセス",
        "Optional permission for direct vocabulary export. TSV export does not need it.",
        !anki ? "未インストール・任意" : granted ? "許可済み" : "未許可・任意",
        () -> {
          LauncherDialog.Builder explanation = dialogBuilder().setMessage(
              "AnkiDroid への直接書き出しにはアクセスが必要です。TSV には不要です。\n\n"
                  + "Direct export needs access to AnkiDroid’s card database. TSV export does not.");
          if (anki && !granted) explanation.setNegativeButton("閉じる · Close", null)
              .setPositiveButton("許可を求める · Request access", (dialog, which) -> requestAnkiSetupAccess());
          else explanation.setPositiveButton("閉じる · Close", null);
          showConsole(explanation, "AnkiDroid");
        });
    permissionRow(card, "練", "Renshuu連携", "れんしゅうれんけい",
        "Optional. Manage the key for sending words or previewing a known-word import.",
        "任意", this::showRenshuuSettings);
    View[] renshuuImport = new View[1];
    renshuuImport[0] = permissionRow(card, "語", "既知語の取り込み", "きちごのとりこみ",
        "Preview words with Renshuu average mastery of 90% or higher. Confirm before importing.",
        "任意", () -> previewRenshuuKnownWords(renshuuImport[0]));
    permissionRow(card, "再", "再生の通知アクセス", "さいせいのつうちアクセス",
        "Playback notification access. Open Playback settings to review or change this optional access.",
        notificationAccess() ? "許可済み" : "未許可・任意", () -> openSettingsTopic(5));
    card.removeViewAt(card.getChildCount() - 1);
    body.addView(card, lp(-1, -2));
  }

  private LinearLayout permissionRow(LinearLayout parent, String icon, String name, String reading,
      String meaning, String state, Runnable action) {
    LinearLayout line = settingsActionRow(parent, icon, name, reading, meaning, action);
    line.setMinimumHeight(dp(72));
    line.setPaddingRelative(dp(6), dp(10), dp(6), dp(10));
    LinearLayout words = (LinearLayout) line.getChildAt(2);
    gap(words, 4);
    String explanation;
    switch (state) {
      case "彦星を使用中": explanation = "Hikoboshi is the current Home app."; break;
      case "彦星は未設定": explanation = "Hikoboshi is not the default Home app yet."; break;
      case "許可済み": explanation = "Permission granted."; break;
      case "未許可・任意": explanation = "Permission is optional and has not been granted."; break;
      case "未インストール・任意": explanation = "The optional app is not installed."; break;
      case "書き出し時に確認": explanation = "Hikoboshi will ask for permission when you export."; break;
      default: explanation = null;
    }
    TextView status = settingsCaption(state, explanation, 12, accent);
    if (explanation != null) status.setOnClickListener(v -> line.performClick());
    status.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    words.addView(status, lp(-1, -2));
    String details = meaning + (explanation == null ? "" : " " + explanation);
    inspectSetting(line, name, reading, details);
    line.setContentDescription(name + " · " + state + " · " + details);
    return line;
  }

  private void chooseHome() {
    RoleManager role = getSystemService(RoleManager.class);
    try {
      if (role != null && role.isRoleAvailable(RoleManager.ROLE_HOME) && !holdsHome())
        startActivityForResult(role.createRequestRoleIntent(RoleManager.ROLE_HOME), 1);
      else startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
    } catch (ActivityNotFoundException | SecurityException unsupported) {
      toast("ホームアプリの設定を開けません · Cannot open Home settings");
    }
  }

  private void showHelp() {
    showConsole(dialogBuilder()
        .setMessage(
            SearchGestureTip.GESTURES + " " + SearchGestureTip.ACCESSIBLE_SEARCH
                + "\n\nLong-press Japanese text for help where available. 読める hides the reading for"
                + " that word in 振り仮名 mode.\n\n"
                + "Set or change your launcher under 設定 → 権限と連携 → ホームアプリ. You can choose One UI Home again"
                + " at any time. Playback controls are optional and use Android notification"
                + " access.\n\n"
                + "Offline dictionary: JMdict, © James William Breen and the Electronic Dictionary"
                + " Research and Development Group (EDRDG), via JMdict Simplified. Adapted to a"
                + " searchable Japanese–English SQLite index under CC BY-SA 4.0. License and project"
                + " documentation are included with the app.\n\n"
                + "Pixel font: DotGothic16 by Fontworks (SIL OFL 1.1). Weather: Open-Meteo (CC BY 4.0)."
                + " Calendar: Japan Cabinet Office and U.S. Office of Personnel Management.")
        .pinActions()
        .setNegativeButton("辞書の資料 · Dictionary source", (dialog, which) -> openCreditLink(
            "https://www.edrdg.org/dokuwiki/doku.php?id=wiki_index.php_jmdict-edict_dictionary_project"))
        .setNeutralButton("辞書の利用条件 · Dictionary license", (dialog, which) -> openCreditLink(
            "https://www.edrdg.org/edrdg/licence.html"))
        .setPositiveButton("閉じる", null), "彦星 · 使い方と出典");
  }

  private void openCreditLink(String url) {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
    } catch (ActivityNotFoundException unavailable) {
      toast("ブラウザを開けません · No browser available");
    }
  }

  private void settingsLabel(String k, String r, String meaning) {
    LinearLayout title = inspectSetting(label(k, r, 17, meaning), k, r, meaning);
    body.addView(title, lp(-1, -2));
  }

  private void section(String k, String r) {
    gap(body, 20);
    String meaning;
    switch (k) {
      case "外観": meaning = "Appearance"; break;
      case "画面配置": meaning = "Home screen layout"; break;
      case "言語設定": meaning = "Language settings"; break;
      case "名前": meaning = "Name"; break;
      case "音と操作": meaning = "Sound and interaction"; break;
      case "再生": meaning = "Playback"; break;
      case "データ": meaning = "Data and backups"; break;
      default: meaning = k;
    }
    settingsLabel(k, r, meaning);
    gap(body, 8);
  }

  private LinearLayout choice(LinearLayout p, String k, String r, String meaning, boolean checked, Runnable run) {
    ConsoleShellDrawable plate = checked
        ? actionPlate(false, oledBlack ? accent : blend(edge, accent, .2f)) : utilityPlate(true);
    return choiceRow(p, k, r, meaning, checked, run, page.equals("settings") ? menuOutline(plate, checked) : plate,
        fg, muted, accent);
  }

  private LinearLayout choiceRow(LinearLayout p, String k, String r, String meaning, boolean checked,
      Runnable run, Drawable plate, int ink, int readingInk, int markerColor) {
    LinearLayout line = row();
    line.setBackground(controlSurface(plate));
    line.setPadding(dp(12), dp(8), dp(12), dp(8));
    if (page.equals("settings")) line.setMinimumHeight(dp(54));
    LinearLayout words = label(k, r, 16, ink, readingInk, meaning);
    line.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
    TextView check = text(checked ? "●" : "○", 18, markerColor);
    check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    line.addView(check, lp(24, 32));
    line.setContentDescription(k + (checked ? " · 選択中" : ""));
    press(line, run, "select", k, r, meaning);
    if (page.equals("settings")) {
      setSettingsRowSpokenLabel(line, words, k, checked ? " · 選択中" : "");
      line.setSelected(checked);
      inspectSetting(line, k, r, meaning);
    }
    p.addView(line, lp(-1, -2));
    gap(p, page.equals("settings") ? 9 : 6);
    return line;
  }

  private void toggle(LinearLayout p, String k, String r, String meaning, String key, boolean def) {
    toggle(p, k, r, meaning, key, def, null);
  }

  private void toggle(LinearLayout p, String k, String r, String meaning, String key, boolean def,
      Runnable changed) {
    settingsSwitch(p, k, r, meaning, flag(key, def), checked -> {
      put(key, checked);
      if (changed != null) changed.run();
    }).setTag(SettingsSearchTarget.tag(key));
  }

  private LinearLayout settingsSwitch(LinearLayout p, String k, String r, String meaning, boolean checked,
      java.util.function.Consumer<Boolean> changed) {
    LinearLayout line = row();
    line.setMinimumHeight(dp(56));
    line.setPaddingRelative(dp(11), dp(5), dp(3), dp(5));
    LinearLayout words = label(k, r, 16, meaning);
    line.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
    Switch sw = new Switch(this);
    sw.setHapticFeedbackEnabled(false);
    applyUiTypeface(sw);
    sw.setChecked(checked);
    sw.setContentDescription(k);
    sw.setOnCheckedChangeListener(
        (v, b) -> {
          changed.accept(b);
          sound("select");
        });
    press(line, () -> sw.setChecked(!sw.isChecked()), "", k, r, meaning);
    inspectSetting(line, k, r, meaning);
    inspectSetting(sw, k, r, meaning);
    if (page.equals("settings")) {
      setSettingsRowSpokenLabel(line, words, k, "");
      line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
      sw.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      // One TalkBack stop reports the action, state, and Examine help for the whole row.
      line.setAccessibilityDelegate(new View.AccessibilityDelegate() {
        @Override public void onInitializeAccessibilityNodeInfo(View host,
            android.view.accessibility.AccessibilityNodeInfo info) {
          ENGLISH_MEANING_ACTION.onInitializeAccessibilityNodeInfo(host, info);
          info.setClassName(Switch.class.getName());
          info.setCheckable(true);
          info.setChecked(sw.isChecked());
        }
      });
    }
    line.addView(sw, lp(65, 48));
    p.addView(line, lp(-1, -2));
    return line;
  }

  private void setSettingsRowSpokenLabel(View row, View words, String japanese, String suffix) {
    // Reuse the visible label's gloss rather than generating a second independent translation.
    boolean english = englishGuides();
    row.setContentDescription(EnglishGuide.rowDescription(japanese, words.getContentDescription(),
        suffix, english));
    if (english) {
      row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
      words.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
  }

  private void syncPlayerTrainMotion() {
    boolean animate = active && screenInteractive && motion();
    if (dailyTrain != null) dailyTrain.setMotionEnabled(animate && betaLayer == null);
    if (betaPlayerView != null) betaPlayerView.setScenicTrainMotion(animate && !betaSheetInFlight());
  }

  private void syncHomeDecoration() {
    // Android's local visibility does not detect an opaque sibling covering the Home scene.
    boolean animate = active && screenInteractive && motion() && !betaSheetCoversDock()
        && !betaSheetInFlight();
    favoritesShine.setEnabled(animate && page.equals("home") && !expanding);
    if (clock != null) clock.setColonPulseEnabled(animate);
    if (greet != null) greet.setAmbientActive(animate && page.equals("home"));
  }

  private void updateAmbientMotion() {
    if (notchBatteryIcon != null) notchBatteryIcon.syncChargePulse();
    boolean animate = active && screenInteractive && motion();
    syncHomeDecoration();
    syncPlayerTrainMotion();
    if (libraryShelf != null) libraryShelf.setMotionEnabled(animate && page.equals("library") && !expanding);
    updateMediaVisualizer();
    updateMediaWave();
    syncDisplayRefresh();
  }

  private boolean ownsPlayerVolume() {
    return active && screenInteractive && hasWindowFocus() && betaLayer != null
        && betaLayer.isAttachedToWindow() && betaLayer.isShown() && !betaSheetInFlight()
        && !LauncherDialog.isShowing(this);
  }

  private void hidePlayerVolume() {
    if (playerVolumeMeter != null) playerVolumeMeter.hideNow();
  }

  private boolean adjustPlayerVolume(boolean raise) {
    AudioManager manager = getSystemService(AudioManager.class);
    if (manager == null || !ownsPlayerVolume()) return false;
    try {
      // Don't steal telephone, communication or fixed/remote playback keys.
      if (manager.isVolumeFixed() || manager.getMode() != AudioManager.MODE_NORMAL) return false;
      MediaController session = controller;
      if (session != null) {
        MediaController.PlaybackInfo route = session.getPlaybackInfo();
        if (route != null && route.getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE)
          return false;
      }
      // The audio service still enforces route limits, DND and the safe-volume policy.
      // No FLAG_SHOW_UI, ringer flags, app gain, extra SFX or haptics.
      manager.adjustStreamVolume(AudioManager.STREAM_MUSIC,
          raise ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
    } catch (RuntimeException unavailable) {
      return false;
    }
    try {
      int stream = AudioManager.STREAM_MUSIC;
      int level = PlayerVolumeKeys.percent(manager.getStreamMinVolume(stream),
          manager.getStreamMaxVolume(stream), manager.getStreamVolume(stream), manager.isStreamMute(stream));
      if (playerVolumeMeter == null) {
        playerVolumeMeter = new PlayerVolumeMeter(this, lightNavigation, well, fg, muted, edge, pixelStyle());
        FrameLayout.LayoutParams bounds = new FrameLayout.LayoutParams(dp(136), dp(36), Gravity.TOP | Gravity.END);
        bounds.topMargin = dp(8);
        bounds.setMarginEnd(dp(10));
        betaLayer.addView(playerVolumeMeter, bounds);
      }
      playerVolumeMeter.showLevel(level);
    } catch (RuntimeException unavailable) {
      // Adjustment was already issued; don't fall through to a second Android volume step.
      hidePlayerVolume();
    }
    return true;
  }

  private boolean dispatchPlayerVolume(KeyEvent event) {
    int code = event.getKeyCode();
    if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false;
    boolean raise = code == KeyEvent.KEYCODE_VOLUME_UP;
    PlayerVolumeKeys.Press press = playerVolumeKeys.direction(raise);
    int device = event.getDeviceId();
    long time = event.getDownTime();
    if (event.getAction() == KeyEvent.ACTION_UP) return press.finish(device, time);
    if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
    if (event.getRepeatCount() == 0) {
      boolean handled = adjustPlayerVolume(raise);
      if (handled && playerVolumeOwner == null) playerVolumeOwner = new Object();
      press.start(device, time, handled ? playerVolumeOwner : null);
      return handled;
    }
    Object owner = press.owner(device, time);
    if (owner == null) return false; // An OS-owned press remains OS-owned.
    if (owner == playerVolumeOwner) adjustPlayerVolume(raise);
    // Don't send an orphan repeat or up to Android if the player just closed.
    return true;
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent event) {
    if (dispatchPlayerVolume(event)) return true;
    if (event.getAction() == KeyEvent.ACTION_DOWN) noteInteractiveInput();
    return super.dispatchKeyEvent(event);
  }

  @Override
  public boolean dispatchGenericMotionEvent(MotionEvent event) {
    if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) noteInteractiveInput();
    return super.dispatchGenericMotionEvent(event);
  }

  private boolean betaTouchInside(View view, float x, float y, int heightLimit) {
    if (view == null || !view.isShown()) return false;
    view.getLocationOnScreen(betaTouchLocation);
    return x >= betaTouchLocation[0] && x < betaTouchLocation[0] + view.getWidth()
        && y >= betaTouchLocation[1] && y < betaTouchLocation[1] + Math.min(view.getHeight(), heightLimit);
  }

  private boolean canStartHomeVerticalSwipe(MotionEvent e) {
    return canStartHomeVerticalSwipe(e, false);
  }

  private boolean canStartHomeVerticalSwipe(MotionEvent e, boolean expandedPlayerOrigin) {
    return canStartHomeVerticalSwipe(e, expandedPlayerOrigin, false);
  }

  private boolean canStartHomeVerticalSwipe(MotionEvent e, boolean expandedPlayerOrigin,
      boolean lowerPortraitPlayerOrigin) {
    if (!page.equals("home") || editing || expanding || root == null || workspace == null
        || (scroll != null && scroll.getScrollY() != 0)) return false;
    android.view.accessibility.AccessibilityManager access =
        getSystemService(android.view.accessibility.AccessibilityManager.class);
    if (access != null && access.isTouchExplorationEnabled()) return false;
    int leftInset = dp(28), rightInset = leftInset;
    WindowInsets windowInsets = root.getRootWindowInsets();
    if (windowInsets != null) {
      android.graphics.Insets system = windowInsets.getSystemGestureInsets();
      leftInset = Math.max(leftInset, system.left);
      rightInset = Math.max(rightInset, system.right);
    }
    root.getLocationOnScreen(betaTouchLocation);
    int left = betaTouchLocation[0], width = root.getWidth();
    int bottomGesture = windowInsets == null ? 0 : windowInsets.getSystemGestureInsets().bottom;
    int safeBottom = betaTouchLocation[1] + root.getHeight() - Math.max(bottomGesture, root.getPaddingBottom());
    workspace.getLocationOnScreen(betaTouchLocation);
    int top = betaTouchLocation[1], height = workspace.getHeight();
    int verticalInset = MainPageSwipe.playerOriginInset(height, dp(9), dp(15),
        expandedPlayerOrigin);
    float x = e.getRawX(), y = e.getRawY();
    if (MainPageSwipe.containsHomeVerticalOrigin(x, y, left, width, top, height,
        leftInset, rightInset, verticalInset)) return true;
    return lowerPortraitPlayerOrigin && MainPageSwipe.containsLowerPlayerOrigin(x, y,
        left, width, top, height, Math.max(leftInset, root.getPaddingLeft()),
        Math.max(rightInset, root.getPaddingRight()), verticalInset, safeBottom)
        && !touchesHomeControl(workspace, x, y);
  }

  private boolean touchesHomeControl(View view, float x, float y) {
    if (!betaTouchInside(view, x, y, Integer.MAX_VALUE)) return false;
    if (view.isClickable() || view.isLongClickable()) return true;
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = group.getChildCount() - 1; i >= 0; i--)
        if (touchesHomeControl(group.getChildAt(i), x, y)) return true;
    }
    return false;
  }

  private boolean isLandscapePlayerGesture() {
    return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
  }

  private boolean betaDismissDisplayGap(View display, float x, float y) {
    if (display == null || !display.isShown() || betaLayer == null) return false;
    betaLayer.getLocationOnScreen(betaTouchLocation);
    int safeTop = betaTouchLocation[1] + betaLayer.getPaddingTop();
    display.getLocationOnScreen(betaTouchLocation);
    return MainPageSwipe.containsPlayerDisplayGap(x, y, betaTouchLocation[0], display.getWidth(),
        safeTop, betaTouchLocation[1]);
  }

  private boolean canDismissBetaInLandscape(float x, float y) {
    if (betaLayer == null || betaPlayerView == null || !betaLayer.isShown()) return false;
    betaLayer.getLocationOnScreen(betaTouchLocation);
    WindowInsets windowInsets = betaLayer.getRootWindowInsets();
    android.graphics.Insets gestures = windowInsets == null ? android.graphics.Insets.NONE
        : windowInsets.getSystemGestureInsets();
    int left = Math.max(gestures.left, betaLayer.getPaddingLeft());
    int right = Math.max(gestures.right, betaLayer.getPaddingRight());
    int top = Math.max(gestures.top, betaLayer.getPaddingTop());
    int bottom = Math.max(gestures.bottom, betaLayer.getPaddingBottom());
    return MainPageSwipe.containsSafePlayerOrigin(x, y, betaTouchLocation[0], betaTouchLocation[1],
        betaLayer.getWidth(), betaLayer.getHeight(), left, top, right, bottom)
        && !betaPlayerView.blocksLandscapeDismissAt(x, y);
  }

  private void disarmBetaSwipe() {
    betaSwipeArmed = false;
    betaSwipeOwner = null;
  }

  private boolean handleBetaSwipe(MotionEvent e) {
    int action = e.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN) {
      disarmBetaSwipe();
      betaSwipeConsumed = false;
      if (!betaEnabled() || LauncherDialog.isShowing(this)) return false;
      android.view.accessibility.AccessibilityManager access =
          getSystemService(android.view.accessibility.AccessibilityManager.class);
      if (access != null && access.isTouchExplorationEnabled()) return false;
      betaSwipeHiding = betaLayer != null;
      betaSwipeX = e.getRawX();
      betaSwipeY = e.getRawY();
      View dismissSurface = betaPlayerView == null ? null : betaPlayerView.dismissGestureSurface();
      boolean landscape = isLandscapePlayerGesture();
      betaSwipeArmed = betaSwipeHiding
          ? !betaClosing && (landscape ? canDismissBetaInLandscape(betaSwipeX, betaSwipeY)
              : betaTouchInside(dismissSurface, betaSwipeX, betaSwipeY, Integer.MAX_VALUE)
                  || betaTouchInside(betaLayer, betaSwipeX, betaSwipeY,
                      betaLayer.getPaddingTop() + dp(24))
                  || betaDismissDisplayGap(dismissSurface, betaSwipeX, betaSwipeY))
          : canStartHomeVerticalSwipe(e, landscape, !landscape);
      if (betaSwipeArmed) betaSwipeOwner = betaSwipeHiding ? betaLayer : workspace;
      return false;
    }
    boolean released = action == MotionEvent.ACTION_UP;
    if (action == MotionEvent.ACTION_CANCEL || (betaSwipeConsumed && released)) {
      boolean consumed = betaSwipeConsumed;
      disarmBetaSwipe();
      betaSwipeConsumed = false;
      return consumed;
    }
    if (betaSwipeConsumed) return true;
    if (e.getPointerCount() != 1 || action == MotionEvent.ACTION_POINTER_DOWN
        || action == MotionEvent.ACTION_POINTER_UP) {
      disarmBetaSwipe();
      return false;
    }
    if (!betaSwipeArmed || (action != MotionEvent.ACTION_MOVE && !released)) return false;
    boolean sameSurface = betaSwipeHiding ? betaLayer == betaSwipeOwner && !betaClosing
        : workspace == betaSwipeOwner && betaLayer == null && favoriteGripOwner == null
            && !swallowSectionGesture && page.equals("home") && !editing && !expanding;
    if (!sameSurface || !betaEnabled() || LauncherDialog.isShowing(this)) {
      disarmBetaSwipe();
      return false;
    }
    float dx = e.getRawX() - betaSwipeX, dy = e.getRawY() - betaSwipeY;
    int threshold = dp(MainPageSwipe.playerSwipeTravel(isLandscapePlayerGesture(), betaSwipeHiding));
    // A fast swipe can first cross the threshold in the final sample.
    if (MainPageSwipe.qualifiesHomeVertical(dx, dy, threshold, betaSwipeHiding)) {
      cancelChildTouch(e);
      clearWorkspaceGesture();
      disarmBetaSwipe();
      betaSwipeConsumed = !released;
      if (betaSwipeHiding) {
        closeBetaPlayer(true);
        sound("back");
      } else summonBetaPlayer();
      return true;
    }
    if (released || (Math.abs(dx) > dp(30) && Math.abs(dx) > Math.abs(dy))) disarmBetaSwipe();
    return false;
  }

  @Override
  public boolean dispatchTouchEvent(MotionEvent e) {
    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) searchRestoreTouch++;
    int action = e.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE
        || action == MotionEvent.ACTION_UP) noteInteractiveInput();
    if (action == MotionEvent.ACTION_DOWN) {
      touchInProgress = true;
      ++drawerInteraction;
    }
    else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
      touchInProgress = false;
      scheduleReleaseNotes();
      if (appCatalogUiDirty && page.equals("apps")) handler.post(this::renderAppCatalogIfNeeded);
    }
    if (handleBetaSwipe(e)) return true;
    // The quick wheel owns its gestures; do not turn them into Home or Kana swipes.
    if (betaLayer != null && betaLayer.isAttachedToWindow()) return super.dispatchTouchEvent(e);
    if (action == MotionEvent.ACTION_DOWN) {
      swallowSectionGesture = false;
      clearWorkspaceGesture();
      if (favoriteGripOwner != null) favoriteGripOwner.clear();
      favoriteGripOwner = null;
      if (favoriteInlineOrder != null && favoriteInlineOrder.begin(e)) {
        favoriteGripOwner = favoriteInlineOrder;
        return true;
      }
    } else if (favoriteGripOwner != null) {
      favoriteGripOwner.touch(e);
      if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) favoriteGripOwner = null;
      return true;
    }
    if (LauncherDialog.isShowing(this)) {
      clearWorkspaceGesture();
      if (swallowSectionGesture) return finishSwallowedTouch(action);
      return super.dispatchTouchEvent(e);
    }

    if (action == MotionEvent.ACTION_DOWN) {
      downX = e.getX();
      downY = e.getY();
      prepareSearchDismiss(e);
      searchPullWorkspace = canStartHomeVerticalSwipe(e) ? workspace : null;
      if (MainPageSwipe.isMainPage(page) && !editing && !expanding && canStartSectionSwipe(e)) {
        swipeStartPage = page;
        swipeWorkspace = workspace;
        animateSwipePreview = motion();
      }
    } else if (action == MotionEvent.ACTION_POINTER_DOWN || e.getPointerCount() > 1) {
      // A gesture with more than one finger never commits a page switch.
      clearWorkspaceGesture();
    } else if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
      float dx = e.getX() - downX, dy = e.getY() - downY;
      if (searchSwipeTarget != null && searchSwipeTarget == scroll && page.equals("search")
          && !expanding) {
        if (!swallowSectionGesture
            && (MainPageSwipe.axis(dx, dy, dp(18)) == MainPageSwipe.Axis.HORIZONTAL
                || dy >= dp(18)
                || (!searchSwipeFromHeader && searchResultsScrollable()))) {
          searchSwipeTarget = null;
        } else if (swallowSectionGesture || MainPageSwipe.isUpwardSearchSwipe(dx, dy, dp(18))) {
          if (!swallowSectionGesture) {
            cancelChildTouch(e);
            swallowSectionGesture = true;
          }
          if (action == MotionEvent.ACTION_UP) {
            // The heading is near the top edge, so it cannot travel as far as a full list swipe.
            boolean dismiss = MainPageSwipe.isUpwardSearchSwipe(dx, dy, dp(searchSwipeFromHeader ? 28 : 72));
            clearWorkspaceGesture();
            swallowSectionGesture = false;
            if (dismiss) go(previous, "back");
          }
          return true;
        }
      }
      if (swipeStartPage != null
          && swipeStartPage.equals(page) && swipeWorkspace == workspace && !editing && !expanding) {
        if (swipeAxis == MainPageSwipe.Axis.UNDECIDED)
          swipeAxis = MainPageSwipe.axis(dx, dy, dp(14));
        // Brief, clearly horizontal drag feedback; keep vertical scrolling and system edges.
        if (swipeAxis == MainPageSwipe.Axis.HORIZONTAL
            && (swallowSectionGesture || MainPageSwipe.qualifies(dx, dy, dp(MainPageSwipe.CLAIM_DP)))) {
          boolean horizontalDragClaimed = swallowSectionGesture;
          if (!swallowSectionGesture) {
            cancelChildTouch(e);
            swallowSectionGesture = true;
            searchPullWorkspace = null;
          }
          if (action == MotionEvent.ACTION_UP) {
            String target = MainPageSwipe.releaseTarget(swipeStartPage, dx, dy, dp(MainPageSwipe.COMMIT_DP),
                horizontalDragClaimed);
            finishSwipePreview(target == null);
            clearWorkspaceGesture();
            swallowSectionGesture = false;
            if (target != null) go(target, "navigate", true);
          } else if (animateSwipePreview && body != null) {
            View motionTarget = mainPageMotionTarget(page);
            if (swipePreview != motionTarget) {
              swipePreview = motionTarget;
              swipePreview.animate().cancel();
              swipeGrabAt = dx;
              swipeGrabOffset = swipePreview.getTranslationX();
              swipeGrabbedTransition = Math.abs(swipeGrabOffset) > .5f;
            }
            boolean hasNeighbor = MainPageSwipe.target(swipeStartPage, dx) != null;
            swipePreview.setTranslationX(swipeGrabbedTransition
                ? MainPageSwipe.grabbedPreviewOffset(dx, swipeGrabAt, swipeGrabOffset, dp(22),
                    dp(40), hasNeighbor)
                : MainPageSwipe.previewOffset(dx, dp(40), hasNeighbor));
          }
          return true;
        }
      }
      // Fast swipes can cross the threshold on the last sample, at release.
      if (searchPullWorkspace != null && searchPullWorkspace == workspace
          && page.equals("home") && !editing && !expanding
          && MainPageSwipe.qualifiesHomeVertical(dx, dy, dp(86), true)) {
        cancelChildTouch(e);
        clearWorkspaceGesture();
        swallowSectionGesture = action != MotionEvent.ACTION_UP;
        markSearchGestureTipHandled();
        go("search", "open");
        return true;
      }
    }
    if (action == MotionEvent.ACTION_CANCEL) finishSwipePreview(true);
    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) clearWorkspaceGesture();
    if (swallowSectionGesture) return finishSwallowedTouch(action);
    return super.dispatchTouchEvent(e);
  }

  private boolean searchResultsScrollable() {
    return scroll != null && (scroll.canScrollVertically(1) || scroll.canScrollVertically(-1));
  }

  private void prepareSearchDismiss(MotionEvent e) {
    if (!page.equals("search") || expanding || scroll == null || root == null || body == null
        || betaTouchInside(searchKanaPanel, e.getRawX(), e.getRawY(), Integer.MAX_VALUE))
      return;
    android.view.accessibility.AccessibilityManager manager =
        getSystemService(android.view.accessibility.AccessibilityManager.class);
    if (manager != null && manager.isTouchExplorationEnabled()) return;

    int[] where = new int[2];
    scroll.getLocationOnScreen(where);
    float x = e.getRawX(), y = e.getRawY();
    boolean overResults = y >= where[1] + dp(4) && y < where[1] + scroll.getHeight();
    boolean overHeader = false;
    if (landscapeSearchControls != null) {
      landscapeSearchControls.getLocationOnScreen(where);
      overHeader = x >= where[0] && x < where[0] + landscapeSearchControls.getWidth()
          && y >= where[1] && y < where[1] + landscapeSearchControls.getHeight();
    }
    if (!overResults && !overHeader) return;
    root.getLocationOnScreen(where);
    int left = dp(28), right = left;
    if (root.getRootWindowInsets() != null) {
      android.graphics.Insets insets = root.getRootWindowInsets().getSystemGestureInsets();
      left = Math.max(left, insets.left);
      right = Math.max(right, insets.right);
      if (y >= where[1] + root.getHeight() - insets.bottom) return;
    }
    if (x <= where[0] + left || x >= where[0] + root.getWidth() - right) return;

    View field = searchEditor();
    if (field == null) return;
    if (overHeader && field.getParent() instanceof View) field = (View) field.getParent();
    field.getLocationOnScreen(where);
    searchSwipeFromHeader = overHeader || scroll.getScrollY() == 0 && y < where[1];
    boolean insideField = x >= where[0] && x < where[0] + field.getWidth()
        && y >= where[1] && y < where[1] + field.getHeight();
    if (!insideField && (searchSwipeFromHeader || !searchResultsScrollable()))
      searchSwipeTarget = scroll;
  }

  private boolean canStartSectionSwipe(MotionEvent e) {
    if (root == null || workspace == null) return false;
    android.view.accessibility.AccessibilityManager manager =
        getSystemService(android.view.accessibility.AccessibilityManager.class);
    if (manager != null && manager.isTouchExplorationEnabled()) return false;
    int[] where = betaTouchLocation;
    boolean landscape = landscapeSectionNavigation();
    int leftEdge = dp(28), rightEdge = leftEdge;
    WindowInsets windowInsets = root.getRootWindowInsets();
    if (windowInsets != null) {
      android.graphics.Insets system = windowInsets.getSystemGestureInsets();
      leftEdge = Math.max(leftEdge, system.left);
      rightEdge = Math.max(rightEdge, system.right);
    }
    if (landscape) {
      leftEdge = Math.max(leftEdge, root.getPaddingLeft());
      rightEdge = Math.max(rightEdge, root.getPaddingRight());
    }
    root.getLocationOnScreen(where);
    int left = where[0], width = root.getWidth();
    workspace.getLocationOnScreen(where);
    int height = workspace.getHeight();
    int inset = MainPageSwipe.playerOriginInset(height, dp(9), dp(15), landscape);
    float x = e.getRawX(), y = e.getRawY();
    if (!MainPageSwipe.containsHomeVerticalOrigin(x, y, left, width, where[1], height,
        leftEdge, rightEdge, inset)) return false;
    if (betaTouchInside(kanaRail, x, y, Integer.MAX_VALUE)) return false;
    // The Taiko app carousel owns horizontal drags started anywhere in its pane.
    if (landscape && betaTouchInside(horizontalAppSelector, x, y, Integer.MAX_VALUE)) return false;
    if (page.equals("vocab") && body != null && betaTouchInside(
        body.findViewWithTag(SAVED_WORD_SEARCH_FIELD), x, y, Integer.MAX_VALUE)) return false;
    return true;
  }

  private View mainPageMotionTarget(String section) {
    // Move both panes as one screen without moving the navigation or the media.
    return workspace != null && landscapeSectionNavigation() && MainPageSwipe.isMainPage(section)
        ? workspace : body;
  }

  private void finishSwipePreview(boolean settle) {
    View preview = swipePreview;
    swipePreview = null;
    if (preview == null) return;
    if (settle && preview == mainPageMotionTarget(page) && motion())
      preview.animate().translationX(0f).translationY(0f).alpha(1f)
          .setDuration(MainPageSwipe.RETURN_MS)
          .setInterpolator(PAGE_SLIDE).start();
    else resetViewMotion(preview);
  }

  private void clearWorkspaceGesture() {
    finishSwipePreview(false);
    animateSwipePreview = false;
    swipeGrabbedTransition = false;
    searchPullWorkspace = null;
    searchSwipeTarget = null;
    searchSwipeFromHeader = false;
    swipeStartPage = null;
    swipeWorkspace = null;
    swipeAxis = MainPageSwipe.Axis.UNDECIDED;
  }

  private boolean finishSwallowedTouch(int action) {
    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
      swallowSectionGesture = false;
    return true;
  }

  private void cancelChildTouch(MotionEvent e) {
    MotionEvent cancel = MotionEvent.obtain(e);
    cancel.setAction(MotionEvent.ACTION_CANCEL);
    super.dispatchTouchEvent(cancel);
    cancel.recycle();
  }
}
