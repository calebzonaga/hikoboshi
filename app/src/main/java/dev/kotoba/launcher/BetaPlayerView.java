package dev.kotoba.launcher;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A local console-style player face. Audio, file access and route ownership live with its host. */
final class BetaPlayerView extends LinearLayout {
  enum Action { PREVIOUS_TRACK, PLAY_PAUSE, NEXT_TRACK, PICK_MP3, USE_EXTERNAL, CLOSE }
  enum Feedback { DETENT, OPEN, BACK }
  interface Listener {
    void onAction(Action action);
    default void onTrackSelected(int index) {}
    default void onSeekBy(long deltaMs) {}
    default void onFeedback(Feedback feedback) {}
    default boolean onExamine(View anchor, String japanese, String reading, String meaning) { return false; }
  }

  private static final double STEP = Math.PI / 7d;
  private static final int QUEUE = 0, IMPORT = 1, EXTERNAL = 2, CLOSE = 3;
  private static final long SEEK_STEP_MS = 10_000;
  private static final String NO_TRACK = "再生する項目なし · No track";
  private static final String LOCAL_TRACK = "本体のMP3 · Local MP3";
  private static final String EXTERNAL_TRACK = "外部プレーヤー · External player";
  private static final int EDGE = BetaPlayerLayout.EDGE, GAP = BetaPlayerLayout.GAP;
  private final Listener listener;
  private final ActionFeedback.Detents detents = new ActionFeedback.Detents();
  private final boolean dark;
  private final LinearLayout console, glass, header, readout, track, trackText, controls;
  private final PlayerViewport viewport;
  private final FrameLayout wheelWell, album, actions;
  private final boolean wheelOnRight;
  private final ImageView cover;
  private final TextView albumGlyph;
  private Bitmap artwork;
  private boolean artworkPixelated;
  private ConsoleShellDrawable albumShell;
  private ShinkansenView scenicTrain;
  private final FrameLayout scenicRail;
  private boolean wideScenicRail;
  private int scenicLaneWidth, scenicGlassWash;
  private final android.graphics.Rect scenicVisible = new android.graphics.Rect();
  private boolean scenicMotion, portraitAlbum, wideArtwork, scenicRailFits;
  private final Wheel wheel;
  private final TextView caption, title, artist, time, playPause, previous, next, menu, confirm;
  private final WaveSeekBar progress;
  private final ListView choices;
  private final PlayerAdapter adapter;
  private List<String> tracks = Collections.emptyList();
  private int actualTrack = -1, focused = QUEUE, menuFocus = QUEUE;
  private long lastElapsedSecond = -1, lastDurationSecond = -2;
  private boolean menuOpen, queue, local;
  // null = no loaded or queued track; empty = present without that metadata.
  private String examinedTitle, examinedArtist;
  private boolean canSeek, pixelStyle;
  private int measuredWidth = -1, measuredHeight = -1, measuredTurn = -1;
  private final android.graphics.Point physicalDisplay = new android.graphics.Point();
  private int background, well, foreground, muted, accent;
  private static final int LCD_TOP = 0xffcee1c0, LCD_BOTTOM = 0xffb8cda9;
  private static final int LCD_INK = 0xff1f2f24, LCD_MUTED = 0xff384a38, LCD_ACCENT = 0xff214e38;

  private boolean oledScreen() { return dark && background == Color.BLACK && well == Color.BLACK; }
  private int screenTop() {
    return oledScreen() ? blend(0xff0b171e, accent, .06f) : dark ? well : LCD_TOP;
  }
  private int screenBottom() {
    return oledScreen() ? blend(0xff040a10, accent, .025f) : dark ? background : LCD_BOTTOM;
  }
  private int screenInk() { return dark ? foreground : LCD_INK; }
  private int screenMuted() { return dark ? muted : LCD_MUTED; }
  private int screenAccent() { return dark ? accent : LCD_ACCENT; }
  private Typeface typeface;

  BetaPlayerView(Context context, boolean dark, boolean wheelOnRight, Listener listener) {
    super(context);
    this.wheelOnRight = wheelOnRight;
    this.listener = listener;
    this.dark = dark;
    setOrientation(VERTICAL);
    viewport = new PlayerViewport(context);
    viewport.setFillViewport(true);
    viewport.setOnScrollChangeListener((v, x, y, oldX, oldY) -> refreshScenicMotion());
    viewport.setVerticalScrollBarEnabled(false);
    addView(viewport, new LayoutParams(-1, -1));

    console = new LinearLayout(context);
    console.setGravity(Gravity.CENTER_HORIZONTAL);
    console.setPadding(dp(EDGE), dp(EDGE), dp(EDGE), dp(EDGE));
    viewport.addView(console, new ScrollView.LayoutParams(-1, -2));
    glass = new LinearLayout(context) {
      @Override public void onDrawForeground(Canvas canvas) {
        if (getBackground() instanceof ConsoleShellDrawable
            && getForeground() instanceof CrtOverlayDrawable) {
          // A rectangular View foreground must not spill past the rounded LCD.
          int saved = canvas.save();
          if (((ConsoleShellDrawable) getBackground()).clipInsetFace(canvas))
            super.onDrawForeground(canvas);
          canvas.restoreToCount(saved);
        } else {
          super.onDrawForeground(canvas);
        }
      }
    };
    glass.setOrientation(VERTICAL);
    glass.setPadding(dp(12), dp(10), dp(12), dp(8));
    glass.setForeground(new CrtOverlayDrawable(CrtFilterStyle.periodPixels(getResources().getDisplayMetrics().density)));
    console.addView(glass, new LayoutParams(-1, -2));

    header = new LinearLayout(context);
    header.setGravity(Gravity.CENTER_VERTICAL);
    glass.addView(header, new LayoutParams(-1, dp(48)));
    caption = text("", 13);
    caption.setSingleLine(true);
    caption.setEllipsize(TextUtils.TruncateAt.END);
    caption.setAccessibilityHeading(true);
    header.addView(caption, new LayoutParams(0, -2, 1f));
    readout = new LinearLayout(context);
    readout.setOrientation(VERTICAL);
    readout.setPadding(0, dp(4), 0, dp(4));
    glass.addView(readout, new LayoutParams(-1, 0, 1));
    track = new LinearLayout(context);
    track.setGravity(Gravity.CENTER_VERTICAL);
    track.setBaselineAligned(false);
    readout.addView(track, new LayoutParams(-1, 0, 1));
    album = new FrameLayout(context) {
      @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (wideArtwork) {
          int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED
              ? 0 : MeasureSpec.getSize(heightSpec);
          int size = BetaPlayerLayout.landscapeArtworkSide(MeasureSpec.getSize(widthSpec), height);
          super.onMeasure(exactAlbumSide(size), exactAlbumSide(size));
          return;
        }
        super.onMeasure(widthSpec, heightSpec);
        if (!portraitAlbum) return;
        int availableWidth = getMeasuredWidth(), availableHeight = getMeasuredHeight();
        if (artwork == null) {
          int size = Math.min(dp(56), Math.min(availableWidth, availableHeight));
          albumGlyph.measure(exactAlbumSide(size), exactAlbumSide(size));
        } else {
          double fit = BetaAlbumAspect.fitScale(artwork.getWidth(), artwork.getHeight(),
              availableWidth, availableHeight);
          cover.measure(exactAlbumSide((int) Math.round(artwork.getWidth() * fit)),
              exactAlbumSide((int) Math.round(artwork.getHeight() * fit)));
        }
      }
    };
    album.setClipToOutline(true);
    album.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    track.addView(album);
    albumGlyph = text("音", 30);
    albumGlyph.setGravity(Gravity.CENTER);
    album.addView(albumGlyph, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    cover = new ImageView(context);
    cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
    cover.setVisibility(GONE);
    album.addView(cover, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    trackText = new LinearLayout(context);
    trackText.setOrientation(VERTICAL);
    trackText.setPaddingRelative(dp(8), 0, 0, 0);
    track.addView(trackText);
    title = text("", 22);
    title.setMaxLines(2);
    title.setEllipsize(TextUtils.TruncateAt.END);
    title.setAccessibilityHeading(true);
    trackText.addView(title, new LayoutParams(-1, -2));
    artist = text("", 13);
    artist.setSingleLine();
    artist.setEllipsize(TextUtils.TruncateAt.END);
    trackText.addView(artist, new LayoutParams(-1, -2));
    scenicRail = new FrameLayout(context) {
      @Override protected void onMeasure(int widthSpec, int heightSpec) {
        float density = getResources().getDisplayMetrics().density;
        int limit = (int) (MeasureSpec.getSize(widthSpec) / density);
        int width = dp(BetaAlbumAspect.scenicRailWidth(limit, wideScenicRail));
        super.onMeasure(exactAlbumSide(width), width > 0 ? heightSpec : exactAlbumSide(0));
      }

      @Override protected void dispatchDraw(Canvas canvas) {
        if (!(getBackground() instanceof ConsoleShellDrawable)) { super.dispatchDraw(canvas); return; }
        int save = canvas.save();
        if (((ConsoleShellDrawable) getBackground()).clipInsetFace(canvas)) {
          super.dispatchDraw(canvas);
          // One static tint inside the inset, leaving scenery detail and cadence intact.
          canvas.drawColor(scenicGlassWash);
        }
        canvas.restoreToCount(save);
      }
    };
    scenicRail.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    scenicRail.setVisibility(GONE);
    trackText.addView(scenicRail, new LayoutParams(-2, 0));
    progress = new WaveSeekBar(context, dark ? 0xff5dc6ed : LCD_ACCENT, false);
    progress.setOnTouchListener((v, event) -> true);
    progress.setThumb(null);
    // This is a read-only display, not a touch control. The themed SeekBar
    // background can still draw a pressed halo even when its thumb is absent.
    if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE)
      progress.setBackground(null);
    progress.setSplitTrack(false);
    progress.setMax(1000);
    progress.setFocusable(false);
    progress.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    readout.addView(progress, new LayoutParams(-1, dp(24)));
    time = text("", 12);
    time.setGravity(Gravity.END);
    readout.addView(time, new LayoutParams(-1, -2));
    // Examine only the readout and authored menu copy. The hardware controls
    // keep their current touch and long-press behavior, including transport seek.
    bindReadoutExamine(caption, this::examineCaption);
    bindReadoutExamine(title, this::examineTrackTitle);
    bindReadoutExamine(artist, this::examineTrackArtist);
    bindReadoutExamine(time, this::examineTime);

    choices = new ListView(context);
    choices.setDividerHeight(0);
    choices.setCacheColorHint(Color.TRANSPARENT);
    choices.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
    choices.setVerticalFadingEdgeEnabled(false);
    choices.setItemsCanFocus(false);
    choices.setFocusable(true);
    choices.setSoundEffectsEnabled(false);
    choices.setHapticFeedbackEnabled(false);
    choices.setOnKeyListener((v, key, event) -> {
      if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
      if (key == KeyEvent.KEYCODE_DPAD_DOWN) { step(1, true); return true; }
      if (key == KeyEvent.KEYCODE_DPAD_UP) { step(-1, true); return true; }
      if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
        choose(focused);
        return true;
      }
      return false;
    });
    adapter = new PlayerAdapter();
    choices.setAdapter(adapter);
    choices.setOnItemClickListener((parent, row, position, id) -> choose(position));
    choices.setOnItemLongClickListener((parent, row, position, id) -> examineMenuRow(row, position));
    choices.setOnTouchListener((v, event) -> {
      if (event.getActionMasked() == MotionEvent.ACTION_DOWN
          && (choices.canScrollVertically(1) || choices.canScrollVertically(-1)))
        choices.requestDisallowInterceptTouchEvent(true);
      else if (event.getActionMasked() == MotionEvent.ACTION_UP
          || event.getActionMasked() == MotionEvent.ACTION_CANCEL)
        choices.requestDisallowInterceptTouchEvent(false);
      return false;
    });
    glass.addView(choices, new LayoutParams(-1, 0, 1));

    controls = new LinearLayout(context);
    controls.setOrientation(VERTICAL);
    controls.setGravity(Gravity.CENTER);
    controls.setLayoutDirection(LAYOUT_DIRECTION_LTR);
    console.addView(controls, new LayoutParams(-1, -2));
    wheelWell = new FrameLayout(context);
    controls.addView(wheelWell, new LayoutParams(-1, -2));
    wheel = new Wheel(context);
    FrameLayout.LayoutParams wheelParams = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
    wheelWell.addView(wheel, wheelParams);
    playPause = wheelButton("▶", "再生 · Play", () -> emit(Action.PLAY_PAUSE), PlayerPixelIcon.PLAY);
    previous = wheelButton("◀◀", "前の曲 · Previous track", () -> emit(Action.PREVIOUS_TRACK),
        PlayerPixelIcon.PREVIOUS);
    next = wheelButton("▶▶", "次の曲 · Next track", () -> emit(Action.NEXT_TRACK),
        PlayerPixelIcon.NEXT);
    menu = wheelButton("MENU", "メニュー · Open menu", this::toggleMenu);
    confirm = wheelButton("OK", "選択 · Select", this::selectFocused);
    menu.setTextSize(12);
    confirm.setTextSize(14);
    previous.setTextSize(14);
    next.setTextSize(14);
    configureSeekButton(previous, -SEEK_STEP_MS);
    configureSeekButton(next, SEEK_STEP_MS);
    // OK is the wheel hub. The ring scrolls and the other hardware buttons stay separate.
    int hubSize = dp(BetaPlayerLayout.HUB_TARGET);
    wheel.addView(confirm, new FrameLayout.LayoutParams(hubSize, hubSize, Gravity.CENTER));
    actions = new FrameLayout(context);
    actions.setLayoutDirection(LAYOUT_DIRECTION_LTR);
    controls.addView(actions, new LayoutParams(dp(BetaPlayerLayout.ACTION_WIDTH),
        dp(BetaPlayerLayout.ACTION_HEIGHT)));
    actions.addView(menu);
    actions.addView(previous);
    actions.addView(next);
    actions.addView(playPause);
    setPalette(dark ? 0xff151c26 : 0xffe2eaf0, dark ? 0xff0b1019 : 0xfff0f4f7,
        dark ? 0xffeef6ff : 0xff243540, dark ? 0xffb0c1cc : 0xff445c69,
        dark ? 0xff5dc6ed : 0xff256a89);
    setTrack("", "", false, 0, 0, false, null, null);
    refreshFocus(false);
  }

  // Menus own their scroll gestures; the heading remains a consistent exit surface.
  View dismissGestureSurface() { return menuOpen || queue ? header : glass; }

  private final int[] dismissHitLocation = new int[2];

  /** Actual controls block the broader landscape gesture, not their empty surrounding bezel. */
  boolean blocksLandscapeDismissAt(float rawX, float rawY) {
    if (dismissHit(choices, rawX, rawY) || dismissHit(playPause, rawX, rawY)
        || dismissHit(previous, rawX, rawY) || dismissHit(next, rawX, rawY)
        || dismissHit(menu, rawX, rawY) || dismissHit(confirm, rawX, rawY)) return true;
    return dismissHit(wheel, rawX, rawY)
        && wheel.onRing(rawX - dismissHitLocation[0], rawY - dismissHitLocation[1]);
  }

  private boolean dismissHit(View view, float rawX, float rawY) {
    if (!view.isShown()) return false;
    view.getLocationOnScreen(dismissHitLocation);
    return MainPageSwipe.containsTabOrigin(rawX, rawY, dismissHitLocation[0],
        dismissHitLocation[1], view.getWidth(), view.getHeight());
  }

  void setTypeface(Typeface value) {
    if (value == typeface) return;
    typeface = value;
    for (TextView text : new TextView[] {caption, title, artist, time, albumGlyph, playPause, previous, next, menu, confirm})
      text.setTypeface(value);
    adapter.notifyDataSetChanged();
  }

  void setPixelStyle(boolean enabled) {
    pixelStyle = enabled;
    wheel.updateRimPaint(enabled);
    wheel.invalidate();
    playPause.invalidate();
    previous.invalidate();
    next.invalidate();
    progress.setPlayerPixelRail(pixelStyle, screenAccent(), blend(screenTop(), screenMuted(), .26f));
  }

  void setPalette(int background, int well, int foreground, int muted, int accent) {
    this.background = background;
    this.well = well;
    this.foreground = foreground;
    this.muted = muted;
    this.accent = accent;
    setBackgroundColor(background);
    ConsoleShellDrawable panel = ConsoleShellDrawable.roundedMenu(dp(13), dp(2), screenTop(), screenBottom(), screenAccent())
        .pixelControl(pixelStyle, getResources().getDisplayMetrics().density);
    if (dark) panel.neonOutline(accent, oledScreen() ? .64f : .46f);
    glass.setBackground(panel);
    albumShell = ConsoleShellDrawable.roundedMenu(dp(8), dp(1),
        screenBottom(), screenTop(), blend(screenBottom(), screenAccent(), .36f))
        .pixelControl(pixelStyle, getResources().getDisplayMetrics().density);
    applyAlbumFrame();
    int railFace = blend(screenBottom(), screenTop(), .32f);
    scenicGlassWash = (screenAccent() & 0x00ffffff) | (dark ? 0x13000000 : 0x1b000000);
    scenicRail.setBackground(ConsoleShellDrawable.roundedMenu(dp(4), dp(1), railFace, railFace,
        blend(railFace, screenAccent(), .32f))
        .pixelControl(pixelStyle, getResources().getDisplayMetrics().density));
    albumGlyph.setTextColor(screenMuted());
    title.setTextColor(screenInk());
    caption.setTextColor(screenAccent());
    artist.setTextColor(screenMuted());
    time.setTextColor(screenMuted());
    progress.setProgressTintList(ColorStateList.valueOf(screenAccent()));
    int railTint = blend(screenTop(), screenMuted(), .26f);
    progress.setProgressBackgroundTintList(ColorStateList.valueOf(railTint));
    progress.setPlayerPixelRail(pixelStyle, screenAccent(), railTint);
    for (TextView button : new TextView[] {playPause, previous, next, menu, confirm}) {
      boolean primary = button == playPause;
      boolean secondary = !primary && button != confirm;
      int rim = blend(background, accent, primary ? .72f : secondary ? .26f : .36f);
      ConsoleShellDrawable plate = (button == confirm
          ? ConsoleShellDrawable.roundedMenu(dp(26), dp(1), background, well, rim)
          : secondary ? ConsoleShellDrawable.bowedRecess(dp(12), dp(1), background, well, rim)
          : ConsoleShellDrawable.bowed(dp(12), dp(1), background, well, rim))
          .pixelControl(pixelStyle, getResources().getDisplayMetrics().density);
      if (dark && primary) plate.neonOutline(accent, .5f);
      ControlSurfaceDrawable feedback = new ControlSurfaceDrawable(
          plate, dark ? accent : foreground, !dark);
      // Inset only the visual face; keep the existing controls and touch targets.
      button.setBackground(secondary
          ? new android.graphics.drawable.InsetDrawable(feedback, dp(2)) : feedback);
      button.setTextColor(button == playPause ? accent : foreground);
    }
    wheel.invalidate();
    adapter.notifyDataSetChanged();
  }

  void setTrack(CharSequence trackTitle, CharSequence trackArtist, boolean isPlaying,
      long progressMs, long durationMs, boolean isLocal, String actualTitle, String actualArtist) {
    local = isLocal;
    examinedTitle = actualTitle;
    examinedArtist = actualArtist;
    updateText(title, TextUtils.isEmpty(trackTitle) ? NO_TRACK : trackTitle);
    updateText(artist, TextUtils.isEmpty(trackArtist) ? (local ? LOCAL_TRACK : EXTERNAL_TRACK) : trackArtist);
    updateText(playPause, isPlaying ? "Ⅱ" : "▶");
    String playLabel = isPlaying ? "一時停止 · Pause" : "再生 · Play";
    if (!TextUtils.equals(playPause.getContentDescription(), playLabel)) playPause.setContentDescription(playLabel);
    boolean seekable = durationMs > 0;
    if (canSeek != seekable) {
      canSeek = seekable;
      previous.setLongClickable(canSeek);
      next.setLongClickable(canSeek);
    }
    int position = durationMs <= 0 ? 0 : (int) (Math.max(0, Math.min(progressMs, durationMs)) * 1000d / durationMs);
    if (progress.getProgress() != position) progress.setProgress(position);
    long elapsed = Math.max(0, progressMs) / 1000, length = durationMs <= 0 ? -1 : durationMs / 1000;
    if (elapsed != lastElapsedSecond || length != lastDurationSecond) {
      lastElapsedSecond = elapsed;
      lastDurationSecond = length;
      time.setText(format(elapsed) + " / " + (length < 0 ? "–:––" : format(length)));
    }
  }

  void setArtwork(Bitmap art) { setArtwork(art, false); }

  void setArtwork(Bitmap art, boolean pixelated) {
    if (artwork == art && artworkPixelated == pixelated) return;
    artwork = art;
    artworkPixelated = pixelated;
    if (art == null) cover.setImageDrawable(null);
    else {
      android.graphics.drawable.BitmapDrawable image = new android.graphics.drawable.BitmapDrawable(getResources(), art);
      image.setFilterBitmap(!pixelated);
      cover.setImageDrawable(image);
    }
    cover.setVisibility(art == null ? GONE : VISIBLE);
    albumGlyph.setVisibility(art == null ? VISIBLE : GONE);
    if (portraitAlbum) album.requestLayout();
  }

  void setScenicTrain(ShinkansenView train) {
    if (scenicTrain == train) return;
    if (scenicTrain != null) scenicTrain.setMotionEnabled(false);
    scenicRail.removeAllViews();
    scenicTrain = train;
    if (train == null) {
      scenicRailFits = false;
      updateScenicRailVisibility();
      return;
    }
    train.addOnLayoutChangeListener((v, l, t, r, b, pl, pt, pr, pb) -> refreshScenicMotion());
    FrameLayout.LayoutParams stage = new FrameLayout.LayoutParams(-1, -1);
    stage.setMargins(dp(1), dp(1), dp(1), dp(1));
    scenicRail.addView(train, stage);
    if (measuredWidth >= 0)
      mountScenicTrain(wideScenicRail, glass.getMeasuredWidth(), glass.getMeasuredHeight());
  }

  void setScenicTrainMotion(boolean animate) {
    scenicMotion = animate;
    refreshScenicMotion();
  }

  private void refreshScenicMotion() {
    if (scenicTrain != null)
      scenicTrain.setMotionEnabled(scenicMotion && scenicTrain.isShown()
          && scenicTrain.getLocalVisibleRect(scenicVisible));
  }

  private void mountScenicTrain(boolean landscape, int paneWidth, int paneHeight) {
    wideScenicRail = landscape;
    if (scenicTrain == null) return;
    float density = getResources().getDisplayMetrics().density;
    int height = BetaAlbumAspect.scenicRailWidth((int) (scenicLaneWidth / density), landscape) == 0
        ? 0 : dp(BetaAlbumAspect.scenicRailHeight(landscape, (int) (paneWidth / density),
            (int) (paneHeight / density), getResources().getConfiguration().fontScale));
    boolean inHeader = wideArtwork;
    LinearLayout railHost = inHeader ? header : trackText;
    if (scenicRail.getParent() != railHost) {
      ((ViewGroup) scenicRail.getParent()).removeView(scenicRail);
      railHost.addView(scenicRail, new LayoutParams(-2, 0));
    }
    LayoutParams strip = (LayoutParams) scenicRail.getLayoutParams();
    int width = inHeader ? dp(BetaPlayerLayout.landscapeSceneryWidth((int) (scenicLaneWidth / density))) : -2;
    if (inHeader) height = width > 0 ? Math.min(dp(18), height) : 0;
    int gravity = inHeader ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL;
    int gap = height > 0 ? dp(4) : 0;
    if (strip.width != width || strip.height != height || strip.gravity != gravity
        || strip.topMargin != (inHeader ? 0 : gap) || strip.getMarginStart() != (inHeader ? gap : 0)) {
      strip.width = width;
      strip.height = height;
      strip.gravity = gravity;
      strip.topMargin = inHeader ? 0 : gap;
      strip.setMarginStart(inHeader ? gap : 0);
      scenicRail.setLayoutParams(strip);
    }
    scenicRailFits = height > 0;
    updateScenicRailVisibility();
  }

  private void updateScenicRailVisibility() {
    scenicRail.setVisibility(!menuOpen && scenicRailFits ? VISIBLE : GONE);
    refreshScenicMotion();
  }

  private void moveReadoutTiming(boolean wide) {
    LinearLayout host = wide ? trackText : readout;
    if (progress.getParent() == host) return;
    ((ViewGroup) progress.getParent()).removeView(progress);
    ((ViewGroup) time.getParent()).removeView(time);
    host.addView(progress, new LayoutParams(-1, dp(24)));
    host.addView(time, new LayoutParams(-1, -2));
  }

  private static int exactAlbumSide(int pixels) {
    return MeasureSpec.makeMeasureSpec(Math.max(0, pixels), MeasureSpec.EXACTLY);
  }

  private void applyAlbumFrame() {
    // Portrait artwork draws its native aspect; no oversized album frame behind it.
    // Keep the original cropped shell and fallback in landscape.
    if (portraitAlbum) {
      album.setBackground(null);
      albumGlyph.setBackground(albumShell);
    } else {
      albumGlyph.setBackground(null);
      album.setBackground(albumShell);
    }
    album.setClipToOutline(!portraitAlbum);
    cover.setScaleType(portraitAlbum ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
  }

  void setLiveWaveform(float[] samples) {
    // A captured waveform is read-only; null/empty stays a plain progress bar.
    boolean available = samples != null && samples.length > 0;
    progress.setLiveWaveform(available, available ? samples : null);
  }

  void setWaveform(boolean decorative, boolean animate, boolean liveSelected, float[] samples) {
    progress.setWaveState(decorative, animate);
    progress.setLiveWaveform(liveSelected, samples);
  }

  void setLocalTracks(List<String> titles, int selectedIndex) {
    List<String> nextTracks = titles == null ? Collections.emptyList() : titles;
    int current = Math.max(-1, Math.min(selectedIndex, nextTracks.size() - 1));
    if (tracks.equals(nextTracks) && actualTrack == current) return;
    tracks = new ArrayList<>(nextTracks);
    actualTrack = current;
    if (queue) {
      focused = Math.min(focused, adapter.getCount() - 1);
      refreshFocus(false);
    }
  }

  @Override protected void onMeasure(int widthSpec, int heightSpec) {
    int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
    android.view.Display display = getDisplay();
    int rotation = display == null ? 0 : display.getRotation();
    boolean landscape = width > height;
    viewport.setSurfaceScroll(BetaPlayerLayout.surfaceCanScroll(width, height));
    boolean naturalLandscape = landscape == ((rotation & 1) == 0);
    int turn = (rotation - (naturalLandscape ? 1 : 0)) & 3;
    if (display == null) turn = landscape ? 1 : 0;
    if (measuredWidth != width || measuredHeight != height || measuredTurn != turn) {
      measuredWidth = width;
      measuredHeight = height;
      measuredTurn = turn;
      float density = getResources().getDisplayMetrics().density;
      if (display != null) display.getRealSize(physicalDisplay);
      else physicalDisplay.set(width, height);
      int deviceShort = (int) (Math.min(physicalDisplay.x, physicalDisplay.y) / density);
      int deviceLong = (int) (Math.max(physicalDisplay.x, physicalDisplay.y) / density);
      BetaPlayerLayout layout = BetaPlayerLayout.measure((int) (width / density), (int) (height / density),
          deviceShort, deviceLong, turn, wheelOnRight);
      int glassWidth = dp(layout.glassWidth), screenHeight = dp(layout.glassHeight);
      int wheelSize = dp(layout.wheel);
      boolean wide = layout.wide;
      console.setLayoutDirection(LAYOUT_DIRECTION_LTR);
      console.setOrientation(wide ? HORIZONTAL : VERTICAL);
      console.setGravity(Gravity.CENTER);
      if (layout.screenFirst) console.bringChildToFront(controls);
      else console.bringChildToFront(glass);
      glass.setLayoutParams(new LayoutParams(glassWidth, screenHeight));
      int actionWidth = dp(layout.actionsWidth);
      int deckWidth = layout.deckRow ? wheelSize + dp(GAP) + actionWidth : dp(layout.deckWidth);
      LayoutParams controlsParams = new LayoutParams(deckWidth, -2);
      if (wide) {
        if (layout.screenFirst) controlsParams.leftMargin = dp(GAP);
        else controlsParams.rightMargin = dp(GAP);
      } else {
        if (layout.screenFirst) controlsParams.topMargin = dp(GAP);
        else controlsParams.bottomMargin = dp(GAP);
      }
      controls.setLayoutParams(controlsParams);
      controls.setOrientation(layout.deckRow ? HORIZONTAL : VERTICAL);
      if (layout.wheelFirst) controls.bringChildToFront(actions);
      else controls.bringChildToFront(wheelWell);
      LayoutParams actionParams = new LayoutParams(actionWidth, dp(layout.actionsHeight));
      if (layout.deckRow) {
        if (layout.wheelFirst) actionParams.leftMargin = dp(GAP);
        else actionParams.rightMargin = dp(GAP);
      } else {
        if (layout.wheelFirst) actionParams.topMargin = dp(GAP);
        else actionParams.bottomMargin = dp(GAP);
      }
      actions.setLayoutParams(actionParams);
      placeConsoleButton(menu, layout.button(BetaPlayerLayout.TOP));
      placeConsoleButton(previous, layout.button(BetaPlayerLayout.LEFT));
      placeConsoleButton(next, layout.button(BetaPlayerLayout.RIGHT));
      placeConsoleButton(playPause, layout.button(BetaPlayerLayout.BOTTOM));
      wheelWell.setLayoutParams(new LayoutParams(wheelSize, wheelSize));
      wheel.setLayoutParams(new FrameLayout.LayoutParams(wheelSize, wheelSize, Gravity.CENTER));
      int hubSize = dp(layout.hubSize());
      confirm.setLayoutParams(new FrameLayout.LayoutParams(hubSize, hubSize, Gravity.CENTER));
      if (portraitAlbum != !landscape) {
        portraitAlbum = !landscape;
        applyAlbumFrame();
      }
      wideArtwork = wide;
      moveReadoutTiming(wide);
      track.setOrientation(wide ? HORIZONTAL : VERTICAL);
      track.setGravity(wide ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL);
      int trackWidth = Math.max(0, glassWidth - glass.getPaddingLeft() - glass.getPaddingRight());
      if (wide) {
        int laneReserve = BetaPlayerLayout.landscapeMetadataReserve(
            getResources().getConfiguration().fontScale);
        int albumWidth = BetaPlayerLayout.landscapeArtworkRoom(trackWidth, dp(laneReserve), dp(320));
        album.setLayoutParams(new LayoutParams(albumWidth, -2));
        trackText.setLayoutParams(new LayoutParams(0, -2, 1));
        trackText.setPaddingRelative(dp(8), 0, 0, 0);
      } else {
        int albumWidth = portraitAlbum ? Math.min(dp(320), Math.max(0, glassWidth - dp(32)))
            : Math.min(dp(278), Math.max(0, glassWidth - dp(24)) * 3 / 4);
        album.setLayoutParams(new LayoutParams(albumWidth, 0, 1));
        trackText.setLayoutParams(new LayoutParams(-1, -2));
        trackText.setPaddingRelative(0, dp(4), 0, 0);
      }
      scenicLaneWidth = wide ? trackWidth : BetaAlbumAspect.scenicLaneWidth(trackWidth, 0,
          trackText.getPaddingLeft() + trackText.getPaddingRight());
      mountScenicTrain(landscape, glassWidth, screenHeight);
      title.setGravity(wide ? Gravity.START : Gravity.CENTER);
      artist.setGravity(wide ? Gravity.START : Gravity.CENTER);
    }
    super.onMeasure(widthSpec, heightSpec);
  }

  /** In landscape this is a viewport, not a draggable sheet; its nested list still scrolls. */
  private static final class PlayerViewport extends ScrollView {
    private boolean surfaceScroll = true;

    PlayerViewport(Context context) {
      super(context);
      setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
    }

    void setSurfaceScroll(boolean allow) {
      if (surfaceScroll == allow) return;
      surfaceScroll = allow;
      setOverScrollMode(allow ? OVER_SCROLL_IF_CONTENT_SCROLLS : OVER_SCROLL_NEVER);
      if (!allow) super.scrollTo(0, 0);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
      return surfaceScroll && super.onInterceptTouchEvent(event);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
      return surfaceScroll && super.onTouchEvent(event);
    }

    @Override public boolean onGenericMotionEvent(MotionEvent event) {
      return surfaceScroll && super.onGenericMotionEvent(event);
    }

    @Override public boolean onStartNestedScroll(View child, View target, int axes) {
      return surfaceScroll && super.onStartNestedScroll(child, target, axes);
    }

    @Override public void fling(int velocityY) {
      if (surfaceScroll) super.fling(velocityY);
    }

    @Override public void scrollTo(int x, int y) {
      super.scrollTo(surfaceScroll ? x : 0, surfaceScroll ? y : 0);
    }
  }

  private void toggleMenu() {
    boolean returning = menuOpen || queue;
    if (queue) setQueue(false);
    else {
      menuOpen = !menuOpen;
      refreshFocus(false);
    }
    feedback(returning ? Feedback.BACK : Feedback.OPEN);
  }

  private void setQueue(boolean enabled) {
    if (enabled == queue) return;
    if (enabled) menuFocus = focused;
    queue = enabled;
    focused = enabled && actualTrack >= 0 ? actualTrack : enabled ? 0 : menuFocus;
    refreshFocus(false);
  }

  private void step(int direction, boolean announce) {
    if (direction == 0) return;
    boolean opening = !menuOpen;
    menuOpen = true;
    int count = adapter.getCount();
    if (!opening && count <= 1) return;
    if (opening) refreshFocus(announce);
    else {
      int old = focused;
      focused = Math.floorMod(focused + direction, count);
      if (old != focused) {
        adapter.rebindVisibleFocus(old);
        adapter.rebindVisibleFocus(focused);
      }
      refreshFocusTarget(announce);
    }
    if (detents.allows(true, SystemClock.uptimeMillis())) feedback(Feedback.DETENT);
  }

  private void choose(int index) {
    if (index < 0 || index >= adapter.getCount()) return;
    focused = index;
    if (queue) {
      if (index == tracks.size()) {
        setQueue(false);
        feedback(Feedback.BACK);
        return;
      }
      refreshFocus(false);
      if (listener != null) listener.onTrackSelected(index);
      return;
    }
    switch (index) {
      case QUEUE: setQueue(true); feedback(Feedback.OPEN); break;
      case IMPORT: emit(Action.PICK_MP3); break;
      case EXTERNAL: emit(Action.USE_EXTERNAL); break;
      case CLOSE: emit(Action.CLOSE); break;
      default: break;
    }
    if (!queue) refreshFocus(false);
  }

  private void bindReadoutExamine(TextView text, View.OnLongClickListener examine) {
    text.setHapticFeedbackEnabled(false);
    text.setOnLongClickListener(examine);
    text.setAccessibilityDelegate(new AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        info.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK);
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
            AccessibilityNodeInfo.ACTION_LONG_CLICK, "意味・詳細 · Examine"));
      }
    });
  }

  private boolean examineCaption(View anchor) {
    if (queue) return examine(anchor, "曲一覧", "きょくいちらん", "Your imported MP3 tracks.");
    if (menuOpen) return examine(anchor, "メニュー", "", "The player menu.");
    return examine(anchor, "再生中", "さいせいちゅう", "Now Playing shows the current track and its playback time.");
  }

  private boolean examineTrackTitle(View anchor) {
    if (examinedTitle == null)
      return examine(anchor, "再生する項目なし", "さいせいするこうもくなし", "No track is loaded.");
    return examine(anchor, "曲名", "きょくめい", examinedTitle.isEmpty()
        ? "Track title unavailable." : "Track title: " + AppNames.safeLabel(examinedTitle));
  }

  private boolean examineTrackArtist(View anchor) {
    if (examinedArtist == null)
      return examine(anchor, "再生する項目なし", "さいせいするこうもくなし", "No track is loaded.");
    if (examinedArtist.isEmpty()) {
      if (local) return examine(anchor, "本体のMP3", "ほんたいのエムピースリー", "An MP3 file on this device.");
      return examine(anchor, "外部プレーヤー", "がいぶプレーヤー", "Playback from another media app.");
    }
    return examine(anchor, "曲の情報", "きょくのじょうほう",
        "Artist: " + AppNames.safeLabel(examinedArtist));
  }

  private boolean examineTime(View anchor) {
    String elapsed = format(Math.max(0, lastElapsedSecond));
    String total = lastDurationSecond < 0 ? "unknown" : format(lastDurationSecond);
    return examine(anchor, "再生時間", "さいせいじかん", "Elapsed: " + elapsed + " · Total: " + total);
  }

  private boolean examineMenuRow(View anchor, int position) {
    if (!menuOpen || position < 0 || position >= adapter.getCount()) return false;
    if (queue) return position == tracks.size()
        ? examine(anchor, "メニューに戻る", "メニューにもどる", "Return to the player menu.")
        : examine(anchor, "曲名", "きょくめい", "Local track: " + AppNames.safeLabel(tracks.get(position)));
    switch (position) {
      case QUEUE: return examine(anchor, "曲一覧", "きょくいちらん", "Browse your imported MP3 tracks.");
      case IMPORT: return examine(anchor, "MP3を追加", "エムピースリーをついか", "Choose MP3 files from this device.");
      case EXTERNAL: return examine(anchor, "外部プレーヤー", "がいぶプレーヤー", "Switch back to playback from another media app.");
      case CLOSE: return examine(anchor, "閉じる", "とじる", "Close this player screen.");
      default: return false;
    }
  }

  private boolean examine(View anchor, String japanese, String reading, String meaning) {
    return listener != null && anchor.isAttachedToWindow() && anchor.isShown()
        && listener.onExamine(anchor, japanese, reading, meaning);
  }

  private void emit(Action action) {
    if (listener != null) listener.onAction(action);
  }

  private void feedback(Feedback feedback) {
    if (listener != null) listener.onFeedback(feedback);
  }

  private void selectFocused() {
    if (menuOpen) choose(focused);
    else toggleMenu();
  }

  private String option(int index) {
    if (queue) return index == tracks.size() ? "‹ メニューに戻る · Back to menu" : String.valueOf(tracks.get(index));
    switch (index) {
      case QUEUE: return "曲一覧 · Local tracks";
      case IMPORT: return "MP3を追加 · Add local MP3";
      case EXTERNAL: return "外部プレーヤー · Use external player";
      default: return "閉じる · Close";
    }
  }

  private void refreshFocus(boolean announce) {
    readout.setVisibility(menuOpen ? GONE : VISIBLE);
    choices.setVisibility(menuOpen ? VISIBLE : GONE);
    updateScenicRailVisibility();
    caption.setText(queue ? "曲一覧 · LOCAL TRACKS"
        : menuOpen ? "メニュー · PLAYER MENU" : "再生中 · NOW PLAYING β");
    caption.setContentDescription(queue ? "Local tracks" : menuOpen ? "Player menu" : "Now Playing beta");
    menu.setContentDescription(queue ? "メニューに戻る · Back to menu"
        : menuOpen ? "再生画面に戻る · Back to now playing" : "メニュー · Open menu");
    adapter.notifyDataSetChanged();
    refreshFocusTarget(announce);
  }

  private void refreshFocusTarget(boolean announce) {
    String optionText = menuOpen || announce ? option(focused) : "";
    CharSequence description = menuOpen ? "選択 · Select: " + optionText : "選択 · Open menu";
    if (!TextUtils.equals(confirm.getContentDescription(), description))
      confirm.setContentDescription(description);
    if (focused < choices.getFirstVisiblePosition() || focused > choices.getLastVisiblePosition())
      choices.setSelection(focused);
    if (announce) wheel.announceForAccessibility(optionText);
  }

  private TextView text(CharSequence value, int sp) {
    TextView view = new TextView(getContext());
    view.setText(value);
    view.setTextColor(foreground);
    view.setTextSize(sp);
    view.setTypeface(typeface);
    return view;
  }

  private void placeConsoleButton(TextView button, BetaPlayerLayout.ButtonBounds bounds) {
    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(bounds.width), dp(bounds.height),
        Gravity.TOP | Gravity.LEFT);
    params.leftMargin = dp(bounds.left);
    params.topMargin = dp(bounds.top);
    button.setLayoutParams(params);
  }

  private TextView wheelButton(String title, String description, Runnable action) {
    return wheelButton(title, description, action, null);
  }

  private TextView wheelButton(String title, String description, Runnable action, PlayerPixelIcon icon) {
    TextView button;
    if (icon == null) button = text(title, 20);
    else {
      button = new TransportButton(icon);
      button.setText(title);
      button.setTextColor(foreground);
      button.setTextSize(20);
      button.setTypeface(typeface);
    }
    button.setGravity(Gravity.CENTER);
    button.setContentDescription(description);
    button.setFocusable(true);
    button.setSoundEffectsEnabled(false);
    button.setHapticFeedbackEnabled(false);
    button.setOnClickListener(v -> action.run());
    return button;
  }

  private final class TransportButton extends TextView {
    private final PlayerPixelIcon icon;
    private final Paint glyphInk = new Paint(); // Square, unfiltered pixels.

    TransportButton(PlayerPixelIcon icon) {
      super(BetaPlayerView.this.getContext());
      this.icon = icon;
    }

    @Override protected void onDraw(Canvas canvas) {
      if (!pixelStyle) {
        super.onDraw(canvas);
        return;
      }
      PlayerPixelIcon glyph = icon == PlayerPixelIcon.PLAY && TextUtils.equals(getText(), "Ⅱ")
          ? PlayerPixelIcon.PAUSE : icon;
      int cell = glyph.cellSize(dp(2), getWidth(), getHeight());
      if (cell <= 0) return;
      int x = (getWidth() - glyph.width * cell) / 2;
      int y = (getHeight() - glyph.height() * cell) / 2;
      glyphInk.setColor(getCurrentTextColor());
      for (int row = 0; row < glyph.height(); row++) {
        int bits = glyph.row(row);
        for (int column = 0; column < glyph.width; column++) {
          if ((bits & (1 << column)) == 0) continue;
          int left = x + column * cell, top = y + row * cell;
          canvas.drawRect(left, top, left + cell, top + cell, glyphInk);
        }
      }
    }
  }

  private void configureSeekButton(TextView button, long delta) {
    String description = delta < 0 ? "10秒戻る · Rewind 10 seconds" : "10秒進む · Fast-forward 10 seconds";
    button.setOnLongClickListener(v -> {
      if (!canSeek || listener == null) return false;
      listener.onSeekBy(delta);
      return true;
    });
    button.setLongClickable(false);
    button.setAccessibilityDelegate(new AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        if (canSeek) {
          info.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK);
          info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
              AccessibilityNodeInfo.ACTION_LONG_CLICK, description));
        }
      }
    });
    button.setTooltipText(button.getContentDescription() + " · " + description);
  }

  private final class PlayerRow extends TextView {
    int boundIndex = -1;
    int boundRevision = -1;

    PlayerRow() {
      super(BetaPlayerView.this.getContext());
      setTextSize(14);
    }
  }

  private final class PlayerAdapter extends BaseAdapter {
    private int bindingRevision;

    @Override public int getCount() { return queue ? tracks.size() + 1 : CLOSE + 1; }
    @Override public String getItem(int index) { return option(index); }
    @Override public long getItemId(int index) { return index; }

    @Override public void notifyDataSetChanged() {
      bindingRevision++;
      super.notifyDataSetChanged();
    }

    void rebindVisibleFocus(int index) {
      int child = index - choices.getFirstVisiblePosition();
      if (child < 0 || child >= choices.getChildCount()) return;
      View target = choices.getChildAt(child);
      if (!(target instanceof PlayerRow)) return;
      PlayerRow row = (PlayerRow) target;
      // A structural update may have queued a layout, and a recycled child
      // can still be displaying the previous adapter mode or row position.
      if (row.boundRevision == bindingRevision && row.boundIndex == index)
        bindContent(row, index);
    }

    @Override public View getView(int index, View convert, ViewGroup parent) {
      PlayerRow row = convert instanceof PlayerRow ? (PlayerRow) convert : new PlayerRow();
      row.setTypeface(typeface);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setPadding(dp(8), dp(4), dp(8), dp(4));
      row.setMinHeight(dp(48));
      row.setSingleLine(true);
      row.setEllipsize(TextUtils.TruncateAt.END);
      row.setAutoSizeTextTypeUniformWithConfiguration(11, 15, 1, TypedValue.COMPLEX_UNIT_SP);
      row.boundIndex = index;
      row.boundRevision = bindingRevision;
      bindContent(row, index);
      return row;
    }

    private void bindContent(PlayerRow row, int index) {
      String value = option(index);
      boolean active = queue && index == actualTrack;
      row.setText((index == focused ? "›  " : "") + (active ? "✓  " : "") + value);
      row.setTextColor(index == focused ? screenAccent() : screenInk());
      row.setBackgroundColor(index == focused ? blend(screenTop(), screenAccent(), dark ? .18f : .11f) : Color.TRANSPARENT);
      row.setContentDescription(value + (active ? " · Current track" : "")
          + (index == focused ? " · Highlighted" : ""));
    }
  }

  private final class Wheel extends FrameLayout {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    private float downX, downY;
    private double lastAngle, turn;
    private boolean ring, dragging, haveAngle;
    private int pointer = -1;

    Wheel(Context context) {
      super(context);
      setWillNotDraw(false);
      setFocusable(true);
      setSoundEffectsEnabled(false);
      setHapticFeedbackEnabled(false);
      setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
      setContentDescription("回転ホイール · Rotary navigation. Scroll to move the highlight.");
      setAccessibilityDelegate(new AccessibilityDelegate() {
        @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
          super.onInitializeAccessibilityNodeInfo(host, info);
          info.setScrollable(adapter.getCount() > 1);
          info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
          info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        }

        @Override public boolean performAccessibilityAction(View host, int action, Bundle args) {
          if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
              || action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) {
            step(action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1, true);
            return true;
          }
          return super.performAccessibilityAction(host, action, args);
        }
      });
    }

    @Override protected void onMeasure(int width, int height) {
      int size = dp(272);
      if (MeasureSpec.getMode(width) != MeasureSpec.UNSPECIFIED) size = Math.min(size, MeasureSpec.getSize(width));
      if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED) size = Math.min(size, MeasureSpec.getSize(height));
      int square = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
      super.onMeasure(square, square);
    }

    private int pixelWheelWidth, pixelWheelHeight, pixelWheelStep;
    private android.graphics.Path[] pixelWheelPaths;

    private android.graphics.Path pixelCircle(float x, float y, float radius, int step) {
      android.graphics.Path path = new android.graphics.Path();
      if (radius <= 0) return path;
      // Sample the same circle as smooth mode, then trace it with the shared
      // fine tread. Quantization stays inside the original radius.
      android.graphics.Path circle = new android.graphics.Path();
      circle.addCircle(x, y, radius, android.graphics.Path.Direction.CW);
      PixelShellGeometry.trace(circle.approximate(.20f), x - radius, y - radius,
          x + radius, y + radius, step, path::moveTo, path::lineTo);
      path.close();
      return path;
    }

    void updateRimPaint(boolean pixel) {
      ink.setAntiAlias(!pixel);
    }

    private void drawRim(Canvas canvas, int index, float x, float y, float radius) {
      if (pixelStyle) canvas.drawPath(pixelWheelPaths[index], ink);
      else canvas.drawCircle(x, y, radius, ink);
    }

    @Override protected void onDraw(Canvas canvas) {
      super.onDraw(canvas);
      float x = getWidth() / 2f, y = getHeight() / 2f, radius = Math.min(x, y) - dp(1);
      if (radius <= 0) return;
      int step = PixelShellGeometry.designGrid(getResources().getDisplayMetrics().density);
      if (pixelStyle && (pixelWheelPaths == null || pixelWheelWidth != getWidth()
          || pixelWheelHeight != getHeight() || pixelWheelStep != step)) {
        pixelWheelWidth = getWidth();
        pixelWheelHeight = getHeight();
        pixelWheelStep = step;
        pixelWheelPaths = new android.graphics.Path[] {pixelCircle(x, y, radius, step),
            pixelCircle(x, y, radius - dp(6), step), pixelCircle(x, y, radius - dp(4), step),
            pixelCircle(x, y, radius * .55f, step)};
      }
      ink.setStyle(Paint.Style.FILL);
      ink.setColor(well);
      drawRim(canvas, 0, x, y, radius);
      ink.setColor(blend(well, background, .55f));
      drawRim(canvas, 1, x, y, radius - dp(6));
      ink.setStyle(Paint.Style.STROKE);
      ink.setStrokeWidth(dp(1));
      ink.setColor(blend(well, accent, dark ? .52f : .27f));
      drawRim(canvas, 2, x, y, radius - dp(4));
      drawRim(canvas, 3, x, y, radius * .55f);
      ink.setStyle(Paint.Style.FILL);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
      switch (event.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          start(event);
          if (ring && getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
          return false;
        case MotionEvent.ACTION_MOVE:
          int at = event.findPointerIndex(pointer);
          if (ring && at >= 0 && moved(event.getX(at), event.getY(at))) {
            dragging = true;
            return true;
          }
          return false;
        case MotionEvent.ACTION_POINTER_DOWN:
          boolean cancelRing = ring;
          end();
          return cancelRing;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          end();
          return false;
        default:
          return false;
      }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
      switch (event.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          start(event);
          return ring;
        case MotionEvent.ACTION_MOVE:
          return sampleRotation(event, false);
        case MotionEvent.ACTION_UP:
          // The final position can cross a detent after the last MOVE.
          sampleRotation(event, true);
          boolean consumed = ring || dragging;
          if (dragging) announceForAccessibility(option(focused));
          end();
          return consumed;
        case MotionEvent.ACTION_POINTER_DOWN:
        case MotionEvent.ACTION_CANCEL:
          end();
          return true;
        default:
          return ring;
      }
    }

    private boolean sampleRotation(MotionEvent event, boolean released) {
      int index = event.findPointerIndex(pointer);
      if (!ring || index < 0) return false;
      float x = event.getX(index), y = event.getY(index);
      if (!dragging && !moved(x, y)) return true;
      if (!onRing(x, y)) {
        if (!released) {
          dragging = true;
          haveAngle = false;
        }
        return true;
      }
      dragging = true;
      double angle = angle(x, y);
      if (haveAngle) turn += wrappedDelta(angle - lastAngle);
      haveAngle = true;
      lastAngle = angle;
      int ticks = (int) (turn / STEP);
      if (ticks != 0) {
        turn -= ticks * STEP;
        step(ticks, false);
      }
      return true;
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
      if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
          || keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_UP) {
        step(keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1, true);
        return true;
      }
      return super.onKeyDown(keyCode, event);
    }

    private void start(MotionEvent event) {
      pointer = event.getPointerId(0);
      downX = event.getX();
      downY = event.getY();
      ring = haveAngle = onRing(downX, downY);
      lastAngle = angle(downX, downY);
      dragging = false;
      turn = 0;
    }

    private boolean onRing(float x, float y) {
      return BetaPlayerLayout.ringPoint(x, y, getWidth(), getHeight(),
          confirm.getLeft(), confirm.getTop(), confirm.getRight(), confirm.getBottom());
    }

    private double angle(float x, float y) {
      return Math.atan2(y - getHeight() / 2f, x - getWidth() / 2f);
    }

    private boolean moved(float x, float y) {
      float dx = x - downX, dy = y - downY;
      return dx * dx + dy * dy >= slop * slop;
    }

    private void end() {
      ring = dragging = haveAngle = false;
      pointer = -1;
      turn = 0;
      if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
    }
  }

  static double wrappedDelta(double delta) {
    if (delta > Math.PI) return delta - 2 * Math.PI;
    if (delta < -Math.PI) return delta + 2 * Math.PI;
    return delta;
  }

  private static void updateText(TextView view, CharSequence title) {
    if (!TextUtils.equals(view.getText(), title)) view.setText(title);
  }

  private static String format(long seconds) {
    long minute = seconds / 60;
    long second = seconds % 60;
    return minute + (second < 10 ? ":0" : ":") + second;
  }

  private static int blend(int first, int second, float t) {
    return Color.rgb(Math.round(Color.red(first) * (1 - t) + Color.red(second) * t),
        Math.round(Color.green(first) * (1 - t) + Color.green(second) * t),
        Math.round(Color.blue(first) * (1 - t) + Color.blue(second) * t));
  }

  private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
