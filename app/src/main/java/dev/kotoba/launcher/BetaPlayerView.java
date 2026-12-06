package dev.kotoba.launcher;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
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
  interface Listener {
    void onAction(Action action);
    default void onTrackSelected(int index) {}
  }

  private static final double STEP = Math.PI / 7d;
  private static final int PLAY = 0, QUEUE = 1, IMPORT = 2, EXTERNAL = 3, CLOSE = 4;
  private final Listener listener;
  private final boolean dark;
  private final LinearLayout console, glass, readout;
  private final FrameLayout wheelWell, album;
  private final ImageView cover;
  private final TextView albumGlyph;
  private Bitmap artwork;
  private final Wheel wheel;
  private final TextView caption, title, artist, time, center, play, previous, next, menu;
  private final WaveSeekBar progress;
  private final ListView choices;
  private final PlayerAdapter adapter;
  private List<String> tracks = Collections.emptyList();
  private int actualTrack = -1, focused = PLAY, menuFocus = PLAY;
  private long lastElapsedSecond = -1, lastDurationSecond = -2;
  private boolean queue, playing, local, layoutKnown, wide;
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
    console.setPadding(dp(12), dp(12), dp(12), dp(12));
    viewport.addView(console, new ScrollView.LayoutParams(-1, -2));
    glass = new LinearLayout(context);
    glass.setOrientation(VERTICAL);
    glass.setPadding(dp(12), dp(10), dp(12), dp(8));
    glass.setForeground(new CrtOverlayDrawable(CrtFilterStyle.periodPixels(getResources().getDisplayMetrics().density)));
    console.addView(glass, new LayoutParams(-1, -2));

    caption = text("", 13);
    caption.setAccessibilityHeading(true);
    glass.addView(caption, new LayoutParams(-1, -2));
    readout = new LinearLayout(context);
    readout.setOrientation(VERTICAL);
    readout.setPadding(0, dp(4), 0, dp(4));
    glass.addView(readout, new LayoutParams(-1, -2));
    LinearLayout track = new LinearLayout(context);
    track.setGravity(Gravity.CENTER_VERTICAL);
    track.setBaselineAligned(false);
    readout.addView(track, new LayoutParams(-1, -2));
    album = new FrameLayout(context);
    album.setClipToOutline(true);
    album.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    track.addView(album, new LayoutParams(dp(58), dp(58)));
    albumGlyph = text("音", 20);
    albumGlyph.setGravity(Gravity.CENTER);
    album.addView(albumGlyph, new FrameLayout.LayoutParams(-1, -1));
    cover = new ImageView(context);
    cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
    cover.setVisibility(GONE);
    album.addView(cover, new FrameLayout.LayoutParams(-1, -1));
    LinearLayout trackText = new LinearLayout(context);
    trackText.setOrientation(VERTICAL);
    trackText.setPaddingRelative(dp(8), 0, 0, 0);
    track.addView(trackText, new LayoutParams(0, -2, 1));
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
    glass.addView(choices, new LayoutParams(-1, dp(144)));

    wheelWell = new FrameLayout(context);
    console.addView(wheelWell, new LayoutParams(-1, -2));
    wheel = new Wheel(context);
    FrameLayout.LayoutParams wheelParams = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
    wheelWell.addView(wheel, wheelParams);
    center = wheelButton("●", "Select highlighted item", this::selectFocused);
    previous = wheelButton("‹‹", "Previous track", () -> emit(Action.PREVIOUS_TRACK));
    next = wheelButton("››", "Next track", () -> emit(Action.NEXT_TRACK));
    play = wheelButton("▶", "Play or pause", () -> emit(Action.PLAY_PAUSE));
    menu = wheelButton("≡", "Toggle local track list", () -> setQueue(!queue));
    putWheelButton(center, 62, Gravity.CENTER);
    putWheelButton(previous, 48, Gravity.LEFT | Gravity.CENTER_VERTICAL);
    putWheelButton(next, 48, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
    putWheelButton(play, 48, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    putWheelButton(menu, 48, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
    setPalette(dark ? 0xff151c26 : 0xffe2eaf0, dark ? 0xff0b1019 : 0xfff0f4f7,
        dark ? 0xffeef6ff : 0xff243540, dark ? 0xffb0c1cc : 0xff445c69,
        dark ? 0xff5dc6ed : 0xff256a89);
    setTrack("", "", false, 0, 0, false);
    refreshFocus(false);
  }

  /** The dock-to-player transition lands at the wheel center; Play is its initial selection. */
  View playPauseControl() { return center; }

  void setTypeface(Typeface value) {
    if (value == typeface) return;
    typeface = value;
    for (TextView text : new TextView[] {caption, title, artist, time, albumGlyph, center, previous, next, play, menu})
      text.setTypeface(value);
    adapter.notifyDataSetChanged();
  }

  void setPalette(int background, int well, int foreground, int muted, int accent) {
    this.background = background;
    this.well = well;
    this.foreground = foreground;
    this.muted = muted;
    this.accent = accent;
    setBackgroundColor(background);
    ConsoleShellDrawable panel = ConsoleShellDrawable.roundedMenu(dp(13), dp(2), well, background, accent);
    if (dark) panel.neonOutline(accent, .46f);
    glass.setBackground(panel);
    album.setBackground(ConsoleShellDrawable.roundedMenu(dp(8), dp(1),
        background, well, blend(background, accent, .36f)));
    albumGlyph.setTextColor(muted);
    title.setTextColor(foreground);
    caption.setTextColor(accent);
    artist.setTextColor(muted);
    time.setTextColor(muted);
    progress.setProgressTintList(ColorStateList.valueOf(accent));
    progress.setProgressBackgroundTintList(ColorStateList.valueOf(blend(well, muted, .26f)));
    for (TextView button : new TextView[] {center, previous, next, play, menu}) {
      ConsoleShellDrawable plate = ConsoleShellDrawable.bowed(dp(12), dp(1), background, well,
          blend(background, accent, button == center ? .66f : .36f));
      if (dark && button == center) plate.neonOutline(accent, .5f);
      button.setBackground(new ControlSurfaceDrawable(plate, dark ? accent : foreground, !dark));
      button.setTextColor(button == center ? accent : foreground);
    }
    wheel.invalidate();
    adapter.notifyDataSetChanged();
  }

  void setTrack(CharSequence trackTitle, CharSequence trackArtist, boolean isPlaying,
      long progressMs, long durationMs, boolean isLocal) {
    boolean changePlayback = playing != isPlaying;
    playing = isPlaying;
    if (isLocal && !local) progress.setLiveWaveform(false, null);
    local = isLocal;
    updateText(title, TextUtils.isEmpty(trackTitle) ? "再生する項目なし · No track" : trackTitle);
    updateText(artist, TextUtils.isEmpty(trackArtist) ? (local ? "本体のMP3 · Local MP3" :
        "外部プレーヤー · External player") : trackArtist);
    updateText(play, playing ? "Ⅱ" : "▶");
    String playLabel = playing ? "一時停止 · Pause" : "再生 · Play";
    if (!TextUtils.equals(play.getContentDescription(), playLabel)) play.setContentDescription(playLabel);
    int position = durationMs <= 0 ? 0 : (int) (Math.max(0, Math.min(progressMs, durationMs)) * 1000d / durationMs);
    if (progress.getProgress() != position) progress.setProgress(position);
    long elapsed = Math.max(0, progressMs) / 1000, length = durationMs <= 0 ? -1 : durationMs / 1000;
    if (elapsed != lastElapsedSecond || length != lastDurationSecond) {
      lastElapsedSecond = elapsed;
      lastDurationSecond = length;
      time.setText(format(elapsed) + " / " + (length < 0 ? "–:––" : format(length)));
    }
    if (changePlayback && !queue) refreshFocus(false);
  }

  void setArtwork(Bitmap art) {
    if (artwork == art) return;
    artwork = art;
    cover.setImageBitmap(art);
    cover.setVisibility(art == null ? GONE : VISIBLE);
    albumGlyph.setVisibility(art == null ? VISIBLE : GONE);
  }

  void setLiveWaveform(float[] samples) {
    // Read only, and only with real external samples. The inset just shows playback
    // progress when nothing is connected or a local file is selected.
    boolean hasExternal = !local && samples != null && samples.length > 0;
    progress.setLiveWaveform(hasExternal, hasExternal ? samples : null);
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
    boolean nextWide = width >= dp(520) && (height == 0 || width > height);
    if (!layoutKnown || nextWide != wide) {
      layoutKnown = true;
      wide = nextWide;
      console.setOrientation(wide ? HORIZONTAL : VERTICAL);
      console.setGravity(wide ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL);
      glass.setLayoutParams(wide ? new LayoutParams(0, -2, 1) : new LayoutParams(-1, -2));
      LayoutParams wheelParams = wide ? new LayoutParams(dp(224), dp(226)) : new LayoutParams(-1, dp(226));
      if (wide) wheelParams.leftMargin = dp(8);
      else wheelParams.topMargin = dp(8);
      wheelWell.setLayoutParams(wheelParams);
    }
    super.onMeasure(widthSpec, heightSpec);
  }

  private void setQueue(boolean enabled) {
    if (enabled == queue) return;
    if (enabled) menuFocus = focused;
    queue = enabled;
    focused = enabled && actualTrack >= 0 ? actualTrack : enabled ? 0 : menuFocus;
    readout.setVisibility(queue ? GONE : VISIBLE);
    refreshFocus(false);
  }

  private void step(int direction, boolean announce) {
    focused = Math.floorMod(focused + direction, adapter.getCount());
    refreshFocus(announce);
  }

  private void choose(int index) {
    if (index < 0 || index >= adapter.getCount()) return;
    focused = index;
    if (queue) {
      if (index == tracks.size()) { setQueue(false); return; }
      refreshFocus(false);
      if (listener != null) listener.onTrackSelected(index);
      return;
    }
    switch (index) {
      case PLAY: emit(Action.PLAY_PAUSE); break;
      case QUEUE: setQueue(true); break;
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

  private void selectFocused() { choose(focused); }

  private String option(int index) {
    if (queue) return index == tracks.size() ? "‹ メニューに戻る · Back to menu" : String.valueOf(tracks.get(index));
    switch (index) {
      case PLAY: return playing ? "一時停止 · Pause" : "再生 · Play";
      case QUEUE: return "曲一覧 · Local tracks";
      case IMPORT: return "MP3を追加 · Add local MP3";
      case EXTERNAL: return "外部プレーヤー · Use external player";
      default: return "閉じる · Close";
    }
  }

  private void refreshFocus(boolean announce) {
    caption.setText(queue ? "曲一覧 · LOCAL TRACKS" : "再生中 · NOW PLAYING β");
    caption.setContentDescription(queue ? "Local tracks" : "Now Playing beta");
    updateText(center, !queue && focused == PLAY ? (playing ? "Ⅱ" : "▶") : "●");
    center.setContentDescription("選択 · Select: " + option(focused));
    menu.setContentDescription(queue ? "メニューに戻る · Back to menu" : "曲一覧 · Open local tracks");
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
    button.setOnClickListener(v -> action.run());
    return button;
  }

  private void putWheelButton(TextView button, int size, int gravity) {
    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(size), dp(size), gravity);
    wheel.addView(button, params);
  }

  private final class PlayerAdapter extends BaseAdapter {
    @Override public int getCount() { return queue ? tracks.size() + 1 : 5; }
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
      int size = dp(218);
      if (MeasureSpec.getMode(width) != MeasureSpec.UNSPECIFIED) size = Math.min(size, MeasureSpec.getSize(width));
      if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED) size = Math.min(size, MeasureSpec.getSize(height));
      int square = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
      super.onMeasure(square, square);
    }

    @Override protected void onDraw(Canvas canvas) {
      super.onDraw(canvas);
      float x = getWidth() / 2f, y = getHeight() / 2f, radius = Math.min(x, y) - dp(1);
      if (radius <= 0) return;
      ink.setStyle(Paint.Style.FILL);
      ink.setColor(well);
      canvas.drawCircle(x, y, radius, ink);
      ink.setColor(blend(well, background, .55f));
      canvas.drawCircle(x, y, radius - dp(6), ink);
      ink.setStyle(Paint.Style.STROKE);
      ink.setStrokeWidth(dp(1));
      ink.setColor(blend(well, accent, dark ? .52f : .27f));
      canvas.drawCircle(x, y, radius - dp(4), ink);
      canvas.drawCircle(x, y, radius * .55f, ink);
      ink.setStyle(Paint.Style.FILL);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
      switch (event.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          start(event);
          if (ring) getParent().requestDisallowInterceptTouchEvent(true);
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
