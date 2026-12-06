package dev.kotoba.launcher;

import android.content.Context;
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
  }

  private static final double STEP = Math.PI / 7d;
  private static final int QUEUE = 0, IMPORT = 1, EXTERNAL = 2, CLOSE = 3;
  private static final long SEEK_STEP_MS = 10_000;
  private static final int EDGE = 8, GAP = 8;
  private final Listener listener;
  private final ActionFeedback.Detents detents = new ActionFeedback.Detents();
  private final boolean dark;
  private final LinearLayout console, glass, header, readout, track, trackText;
  private final FrameLayout wheelWell, album;
  private final ImageView cover;
  private final TextView albumGlyph;
  private Bitmap artwork;
  private final Wheel wheel;
  private final TextView caption, title, artist, time, center, previous, next, menu, confirm, close;
  private final WaveSeekBar progress;
  private final ListView choices;
  private final PlayerAdapter adapter;
  private List<String> tracks = Collections.emptyList();
  private int actualTrack = -1, focused = QUEUE, menuFocus = QUEUE;
  private long lastElapsedSecond = -1, lastDurationSecond = -2;
  private boolean menuOpen, queue, local, wide;
  private boolean canSeek, pixelStyle;
  private int measuredFace = -1, measuredGlass = -1, measuredScreenHeight = -1;
  private int background, well, foreground, muted, accent;
  private Typeface typeface;

  BetaPlayerView(Context context, boolean dark, Listener listener) {
    super(context);
    this.listener = listener;
    this.dark = dark;
    setOrientation(VERTICAL);
    ScrollView viewport = new ScrollView(context);
    viewport.setFillViewport(true);
    viewport.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
    viewport.setVerticalScrollBarEnabled(false);
    addView(viewport, new LayoutParams(-1, -1));

    console = new LinearLayout(context);
    console.setGravity(Gravity.CENTER_HORIZONTAL);
    console.setPadding(dp(EDGE), dp(EDGE), dp(EDGE), dp(EDGE));
    viewport.addView(console, new ScrollView.LayoutParams(-1, -2));
    glass = new LinearLayout(context);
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
    header.addView(caption, new LayoutParams(0, -2, 1));
    close = wheelButton("×", "閉じる · Close player", () -> emit(Action.CLOSE));
    LayoutParams closeParams = new LayoutParams(dp(48), dp(48));
    closeParams.setMarginStart(dp(5));
    header.addView(close, closeParams);
    readout = new LinearLayout(context);
    readout.setOrientation(VERTICAL);
    readout.setPadding(0, dp(4), 0, dp(4));
    glass.addView(readout, new LayoutParams(-1, 0, 1));
    track = new LinearLayout(context);
    track.setGravity(Gravity.CENTER_VERTICAL);
    track.setBaselineAligned(false);
    readout.addView(track, new LayoutParams(-1, 0, 1));
    album = new FrameLayout(context);
    album.setClipToOutline(true);
    album.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    track.addView(album);
    albumGlyph = text("音", 30);
    albumGlyph.setGravity(Gravity.CENTER);
    album.addView(albumGlyph, new FrameLayout.LayoutParams(-1, -1));
    cover = new ImageView(context);
    cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
    cover.setVisibility(GONE);
    album.addView(cover, new FrameLayout.LayoutParams(-1, -1));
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
    progress = new WaveSeekBar(context, dark ? 0xff5dc6ed : 0xff256a89, false);
    progress.setOnTouchListener((v, event) -> true);
    progress.setThumb(null);
    progress.setSplitTrack(false);
    progress.setMax(1000);
    progress.setFocusable(false);
    progress.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    readout.addView(progress, new LayoutParams(-1, dp(24)));
    time = text("", 12);
    time.setGravity(Gravity.END);
    readout.addView(time, new LayoutParams(-1, -2));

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

    wheelWell = new FrameLayout(context);
    console.addView(wheelWell, new LayoutParams(-1, -2));
    wheel = new Wheel(context);
    FrameLayout.LayoutParams wheelParams = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
    wheelWell.addView(wheel, wheelParams);
    center = wheelButton("▶", "再生 · Play", () -> emit(Action.PLAY_PAUSE));
    previous = wheelButton("◀◀", "前の曲 · Previous track", () -> emit(Action.PREVIOUS_TRACK));
    next = wheelButton("▶▶", "次の曲 · Next track", () -> emit(Action.NEXT_TRACK));
    menu = wheelButton("MENU", "メニュー · Open menu", this::toggleMenu);
    confirm = wheelButton("OK", "選択 · Select", this::selectFocused);
    menu.setTextSize(12);
    confirm.setTextSize(14);
    previous.setTextSize(14);
    next.setTextSize(14);
    configureSeekButton(previous, -SEEK_STEP_MS);
    configureSeekButton(next, SEEK_STEP_MS);
    putWheelButton(center, 64, Gravity.CENTER);
    // Transport placement indicates time direction, independent of the text direction.
    putWheelButton(previous, 52, Gravity.LEFT | Gravity.CENTER_VERTICAL);
    putWheelButton(next, 52, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
    putWheelButton(menu, 52, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    putWheelButton(confirm, 52, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
    setPalette(dark ? 0xff151c26 : 0xffe2eaf0, dark ? 0xff0b1019 : 0xfff0f4f7,
        dark ? 0xffeef6ff : 0xff243540, dark ? 0xffb0c1cc : 0xff445c69,
        dark ? 0xff5dc6ed : 0xff256a89);
    setTrack("", "", false, 0, 0, false);
    refreshFocus(false);
  }

  /** The dock-to-player transition lands at the wheel center; its only function is Play/Pause. */
  View playPauseControl() { return center; }

  View dismissGestureHeader() { return header; }

  void setTypeface(Typeface value) {
    if (value == typeface) return;
    typeface = value;
    for (TextView text : new TextView[] {caption, title, artist, time, albumGlyph, center, previous, next, menu, confirm, close})
      text.setTypeface(value);
    adapter.notifyDataSetChanged();
  }

  void setPixelStyle(boolean enabled) {
    pixelStyle = enabled;
    wheel.invalidate();
  }

  void setPalette(int background, int well, int foreground, int muted, int accent) {
    this.background = background;
    this.well = well;
    this.foreground = foreground;
    this.muted = muted;
    this.accent = accent;
    setBackgroundColor(background);
    ConsoleShellDrawable panel = ConsoleShellDrawable.roundedMenu(dp(13), dp(2), well, background, accent)
        .pixelControl(pixelStyle, getResources().getDisplayMetrics().density);
    if (dark) panel.neonOutline(accent, .46f);
    glass.setBackground(panel);
    album.setBackground(ConsoleShellDrawable.roundedMenu(dp(8), dp(1),
        background, well, blend(background, accent, .36f))
        .pixelControl(pixelStyle, getResources().getDisplayMetrics().density));
    albumGlyph.setTextColor(muted);
    title.setTextColor(foreground);
    caption.setTextColor(accent);
    artist.setTextColor(muted);
    time.setTextColor(muted);
    progress.setProgressTintList(ColorStateList.valueOf(accent));
    progress.setProgressBackgroundTintList(ColorStateList.valueOf(blend(well, muted, .26f)));
    for (TextView button : new TextView[] {center, previous, next, menu, confirm, close}) {
      ConsoleShellDrawable plate = ConsoleShellDrawable.bowed(dp(12), dp(1), background, well,
          blend(background, accent, button == center ? .66f : .36f))
          .pixelControl(pixelStyle, getResources().getDisplayMetrics().density);
      if (dark && button == center) plate.neonOutline(accent, .5f);
      button.setBackground(new ControlSurfaceDrawable(plate, dark ? accent : foreground, !dark));
      button.setTextColor(button == center ? accent : foreground);
    }
    wheel.invalidate();
    adapter.notifyDataSetChanged();
  }

  void setTrack(CharSequence trackTitle, CharSequence trackArtist, boolean isPlaying,
      long progressMs, long durationMs, boolean isLocal) {
    local = isLocal;
    updateText(title, TextUtils.isEmpty(trackTitle) ? "再生する項目なし · No track" : trackTitle);
    updateText(artist, TextUtils.isEmpty(trackArtist) ? (local ? "本体のMP3 · Local MP3" :
        "外部プレーヤー · External player") : trackArtist);
    updateText(center, isPlaying ? "Ⅱ" : "▶");
    String playLabel = isPlaying ? "一時停止 · Pause" : "再生 · Play";
    if (!TextUtils.equals(center.getContentDescription(), playLabel)) center.setContentDescription(playLabel);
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

  void setArtwork(Bitmap art) {
    if (artwork == art) return;
    artwork = art;
    cover.setImageBitmap(art);
    cover.setVisibility(art == null ? GONE : VISIBLE);
    albumGlyph.setVisibility(art == null ? VISIBLE : GONE);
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

  // Calibrate both surfaces to the safe short edge. Orientation only changes the
  // arrangement; very small windows can still scroll rather than shrinking targets.
  static int faceSize(int shortEdge, int padding) {
    return Math.min(272, Math.max(0, shortEdge - 2 * padding));
  }

  static int glassWidth(int available) {
    return Math.max(0, Math.min(304, available));
  }

  static int glassHeight(int shortEdge, int padding) {
    return Math.max(220, Math.min(304, shortEdge - 2 * padding));
  }

  static boolean horizontalFace(int width, int height, int face, int padding, int gap) {
    return height > 0 && width > height && width - 2 * padding - gap - face >= 200;
  }

  @Override protected void onMeasure(int widthSpec, int heightSpec) {
    int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
    float density = getResources().getDisplayMetrics().density;
    int innerWidth = Math.max(0, width - dp(2 * EDGE));
    int safeShortEdge = Math.round((height > 0 ? Math.min(width, height) : width) / density);
    int face = Math.min(innerWidth, dp(faceSize(safeShortEdge, EDGE)));
    int wheelSize = Math.min(innerWidth, Math.max(dp(180), face));
    int screenHeight = dp(glassHeight(safeShortEdge, EDGE));
    boolean nextWide = horizontalFace(Math.round(width / density), Math.round(height / density),
        Math.round(wheelSize / density), EDGE, GAP);
    int glassWidth = Math.min(dp(glassWidth(Math.round(innerWidth / density))),
        Math.max(0, innerWidth - (nextWide ? wheelSize + dp(GAP) : 0)));
    if (measuredFace != face || wide != nextWide || measuredGlass != glassWidth
        || measuredScreenHeight != screenHeight) {
      measuredFace = face;
      measuredGlass = glassWidth;
      measuredScreenHeight = screenHeight;
      wide = nextWide;
      console.setOrientation(wide ? HORIZONTAL : VERTICAL);
      console.setGravity(Gravity.CENTER);
      glass.setLayoutParams(new LayoutParams(glassWidth, screenHeight));
      LayoutParams wheelParams = new LayoutParams(wheelSize, wheelSize);
      if (wide) wheelParams.setMarginStart(dp(GAP));
      else wheelParams.topMargin = dp(GAP);
      wheelWell.setLayoutParams(wheelParams);
      wheel.setLayoutParams(new FrameLayout.LayoutParams(wheelSize, wheelSize, Gravity.CENTER));
      track.setOrientation(wide ? HORIZONTAL : VERTICAL);
      track.setGravity(wide ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL);
      if (wide) {
        album.setLayoutParams(new LayoutParams(Math.min(dp(176), Math.max(0, glassWidth - dp(24)) * 3 / 5), -1));
        trackText.setLayoutParams(new LayoutParams(0, -2, 1));
        trackText.setPaddingRelative(dp(8), 0, 0, 0);
      } else {
        album.setLayoutParams(new LayoutParams(Math.min(dp(198), Math.max(0, glassWidth - dp(24)) * 3 / 4), 0, 1));
        trackText.setLayoutParams(new LayoutParams(-1, -2));
        trackText.setPaddingRelative(0, dp(4), 0, 0);
      }
      title.setGravity(wide ? Gravity.START : Gravity.CENTER);
      artist.setGravity(wide ? Gravity.START : Gravity.CENTER);
    }
    super.onMeasure(widthSpec, heightSpec);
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
    if (!opening) focused = Math.floorMod(focused + direction, count);
    refreshFocus(announce);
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
    caption.setText(queue ? "曲一覧 · LOCAL TRACKS"
        : menuOpen ? "メニュー · PLAYER MENU" : "再生中 · NOW PLAYING β");
    caption.setContentDescription(queue ? "Local tracks" : menuOpen ? "Player menu" : "Now Playing beta");
    menu.setContentDescription(queue ? "メニューに戻る · Back to menu"
        : menuOpen ? "再生画面に戻る · Back to now playing" : "メニュー · Open menu");
    confirm.setContentDescription(menuOpen ? "選択 · Select: " + option(focused) : "選択 · Open menu");
    adapter.notifyDataSetChanged();
    if (focused < choices.getFirstVisiblePosition() || focused > choices.getLastVisiblePosition())
      choices.setSelection(focused);
    if (announce) wheel.announceForAccessibility(option(focused));
  }

  private TextView text(CharSequence value, int sp) {
    TextView view = new TextView(getContext());
    view.setText(value);
    view.setTextColor(foreground);
    view.setTextSize(sp);
    view.setTypeface(typeface);
    return view;
  }

  private TextView wheelButton(String title, String description, Runnable action) {
    TextView button = text(title, 20);
    button.setGravity(Gravity.CENTER);
    button.setContentDescription(description);
    button.setFocusable(true);
    button.setSoundEffectsEnabled(false);
    button.setHapticFeedbackEnabled(false);
    button.setOnClickListener(v -> action.run());
    return button;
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

  private void putWheelButton(TextView button, int size, int gravity) {
    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(size), dp(size), gravity);
    wheel.addView(button, params);
  }

  private final class PlayerAdapter extends BaseAdapter {
    @Override public int getCount() { return queue ? tracks.size() + 1 : CLOSE + 1; }
    @Override public String getItem(int index) { return option(index); }
    @Override public long getItemId(int index) { return index; }
    @Override public View getView(int index, View convert, ViewGroup parent) {
      TextView row = convert instanceof TextView ? (TextView) convert : text("", 14);
      row.setTypeface(typeface);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setPadding(dp(8), dp(4), dp(8), dp(4));
      row.setMinHeight(dp(48));
      row.setSingleLine(true);
      row.setEllipsize(TextUtils.TruncateAt.END);
      row.setAutoSizeTextTypeUniformWithConfiguration(11, 15, 1, TypedValue.COMPLEX_UNIT_SP);
      String value = option(index);
      boolean active = queue && index == actualTrack;
      row.setText((index == focused ? "›  " : "") + (active ? "✓  " : "") + value);
      row.setTextColor(index == focused ? accent : foreground);
      row.setBackgroundColor(index == focused ? blend(well, accent, dark ? .18f : .11f) : Color.TRANSPARENT);
      row.setContentDescription(value + (active ? " · Current track" : "")
          + (index == focused ? " · Highlighted" : ""));
      return row;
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
      setContentDescription("回転ホイール · Rotary navigation. Scroll to move the highlight, or activate to select.");
      setOnClickListener(v -> selectFocused());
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
      int segments = Math.max(24, (int) Math.ceil(radius * 2d * Math.PI / step));
      for (int i = 0; i <= segments; i++) {
        double angle = 2d * Math.PI * i / segments;
        float px = x + Math.round((float) (radius * Math.cos(angle)) / step) * step;
        float py = y + Math.round((float) (radius * Math.sin(angle)) / step) * step;
        if (i == 0) path.moveTo(px, py);
        else {
          // Each segment is a logical horizontal/vertical pixel step, not a smoothed chord.
          float previousY = y + Math.round((float) (radius * Math.sin(
              2d * Math.PI * (i - 1) / segments)) / step) * step;
          path.lineTo(px, previousY);
          path.lineTo(px, py);
        }
      }
      path.close();
      return path;
    }

    private void drawRim(Canvas canvas, int index, float x, float y, float radius) {
      if (pixelStyle) canvas.drawPath(pixelWheelPaths[index], ink);
      else canvas.drawCircle(x, y, radius, ink);
    }

    @Override protected void onDraw(Canvas canvas) {
      super.onDraw(canvas);
      float x = getWidth() / 2f, y = getHeight() / 2f, radius = Math.min(x, y) - dp(1);
      if (radius <= 0) return;
      int step = dp(3);
      if (pixelStyle && (pixelWheelPaths == null || pixelWheelWidth != getWidth()
          || pixelWheelHeight != getHeight() || pixelWheelStep != step)) {
        pixelWheelWidth = getWidth();
        pixelWheelHeight = getHeight();
        pixelWheelStep = step;
        pixelWheelPaths = new android.graphics.Path[] {pixelCircle(x, y, radius, step),
            pixelCircle(x, y, radius - dp(6), step), pixelCircle(x, y, radius - dp(4), step),
            pixelCircle(x, y, radius * .55f, step)};
      }
      ink.setAntiAlias(!pixelStyle);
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
          int index = event.findPointerIndex(pointer);
          if (!ring || index < 0) return false;
          float x = event.getX(index), y = event.getY(index);
          if (!dragging && !moved(x, y)) return true;
          dragging = true;
          if (!onRing(x, y)) { haveAngle = false; return true; }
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
        case MotionEvent.ACTION_UP:
          boolean consumed = ring || dragging;
          int up = event.findPointerIndex(pointer);
          boolean tap = ring && !dragging && up >= 0 && onRing(event.getX(up), event.getY(up))
              && !moved(event.getX(up), event.getY(up));
          if (dragging) announceForAccessibility(option(focused));
          end();
          if (tap) performClick();
          return consumed;
        case MotionEvent.ACTION_POINTER_DOWN:
        case MotionEvent.ACTION_CANCEL:
          end();
          return true;
        default:
          return ring;
      }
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
      float dx = x - getWidth() / 2f, dy = y - getHeight() / 2f;
      float distance = dx * dx + dy * dy, radius = getWidth() / 2f;
      return distance >= radius * radius * .13f && distance <= radius * radius * 1.13f;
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
