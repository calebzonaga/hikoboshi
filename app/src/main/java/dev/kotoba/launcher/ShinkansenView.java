package dev.kotoba.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/** Original miniature railway panorama, composed on a fixed pixel-art grid. */
final class ShinkansenView extends View {
  private static final int HEIGHT = 64, LOOP = 960;
  private static final int PIXEL_HEIGHT = 40, PIXEL_LOOP = LOOP * PIXEL_HEIGHT / HEIGHT;
  private static final float GRID = (float) PIXEL_HEIGHT / HEIGHT;
  private static final float SPEED = 34f, TIE = 10f;
  private static final int TRACK_TOP = 31, TRACK_PERIOD = 25; // Four 6.25-pixel sleeper intervals.
  private static final int STATIC_STEP_MS = 140, STATIC_WIDTH = 192, STATIC_COUNT = 8;
  private static final long STATIC_CYCLE_MS = (long) STATIC_STEP_MS * STATIC_COUNT;
  private static final long CYCLE_MS = Math.round(LOOP * 1000f / SPEED);
  // Keep both cities warm, not every combination of city, time and display theme.
  private static final android.util.LruCache<Integer, Bitmap> PANORAMAS =
      new android.util.LruCache<>(2);
  private static final android.util.LruCache<Integer, Bitmap> TRACKS =
      new android.util.LruCache<>(2);
  private static Bitmap staticAtlas;
  private static boolean staticAtlasLight;
  private static final Bitmap[] TRAIN_ART = new Bitmap[TrainRoster.Model.values().length];

  // Derived sprites only; the view keeps the route, weather, mode and progression clock.
  static void releaseCachedArtwork() {
    PANORAMAS.evictAll();
    TRACKS.evictAll();
    staticAtlas = null;
    java.util.Arrays.fill(TRAIN_ART, null);
    TrainWeatherOverlay.releaseRasterCache();
  }

  private final Paint ink = new Paint();
  private final RectF trainDestination = new RectF();
  private final android.graphics.Rect noiseSource = new android.graphics.Rect();
  private final RectF noiseTarget = new RectF();
  private final boolean oled, lightStatic;
  private TrainRoster.Model model = TrainRoster.Model.BLUE_BULLET;
  private final TrainWeatherOverlay weatherOverlay = new TrainWeatherOverlay();
  private HomeWeather.Condition weather;
  private boolean tokyo = true, night, staticMode;
  private int sampleWidth, panoramaOffset, sleeperOffset, trainX, trainY;
  private float pixelScale, paneTop, worldWidth, bodyScale;
  private long lastDrawnPhase = Long.MIN_VALUE;
  private long readyFrame;
  private boolean frameReady;
  private boolean express;
  private int lastDrawnWindStep = -1, lastDrawnCloudOffset = -1;
  private final Runnable frame = () -> {
    framePending = false;
    if (!canRun()) return;
    long now = SystemClock.uptimeMillis();
    readyFrame = currentFrame(now);
    frameReady = readyFrame != lastDrawnPhase;
    if (frameReady || windStep(now) != lastDrawnWindStep
        || cloudOffset(now) != lastDrawnCloudOffset) invalidate();
    scheduleFrame(now);
  };
  private boolean motion, aggregatedVisible, framePending;
  private final TrainMotionClock travel = new TrainMotionClock(CYCLE_MS);
  private final TrainMotionClock clouds = new TrainMotionClock(TrainCloudMotion.cycleMs(PIXEL_LOOP));
  private long staticResumedAt = -1, staticElapsed;

  ShinkansenView(Context context, boolean oledBlack, boolean lightAppearance) {
    super(context);
    oled = oledBlack;
    lightStatic = lightAppearance;
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    ink.setAntiAlias(false);
    ink.setFilterBitmap(false);
  }

  static Bitmap trainBitmap(TrainRoster.Model model) {
    Bitmap cached = TRAIN_ART[model.ordinal()];
    if (cached != null) return cached;
    Bitmap trainArt;
    if (model == TrainRoster.Model.BLUE_BULLET) {
      // Keep Auto and Blue Bullet on the original unaltered Canvas path.
      trainArt = Bitmap.createBitmap(TrainPixelSprites.WIDTH, TrainPixelSprites.HEIGHT,
          Bitmap.Config.ARGB_8888);
      Canvas art = new Canvas(trainArt);
      art.scale(GRID, GRID);
      bulletTrain(art, new Paint(), model);
    } else {
      int[] pixels;
      switch (model) {
        case COPPER_DIESEL: pixels = TrainPixelSprites.copperDiesel(model.bodyColor, model.stripeColor); break;
        case YELLOW_INSPECTION: pixels = TrainPixelSprites.yellowInspection(model.bodyColor, model.stripeColor); break;
        default: pixels = TrainFleetPixels.pixels(model);
      }
      trainArt = Bitmap.createBitmap(pixels, TrainPixelSprites.WIDTH, TrainPixelSprites.HEIGHT,
          Bitmap.Config.ARGB_8888);
    }
    trainArt.setDensity(Bitmap.DENSITY_NONE);
    TRAIN_ART[model.ordinal()] = trainArt;
    return trainArt;
  }

  void setTrainModel(TrainRoster.Model next) {
    if (model == next) return;
    model = next;
    // Reuse the current frame placement and animation clock. A hidden train need not redraw.
    if (!staticMode) invalidate();
  }

  private static void bulletTrain(Canvas art, Paint ink, TrainRoster.Model model) {
    // End car on the left, aerodynamic nose in the direction of travel on the right.
    Path carriage = new Path();
    carriage.moveTo(0, 12);
    carriage.quadTo(0, 8, 5, 7);
    carriage.lineTo(72, 7);
    carriage.cubicTo(82, 7, 84, 14, 96, 16);
    carriage.quadTo(101, 17, 101, 20);
    carriage.quadTo(100, 22, 95, 22);
    carriage.lineTo(5, 22);
    carriage.quadTo(0, 22, 0, 18);
    carriage.close();
    Path stripe = new Path();
    stripe.moveTo(0, 16);
    stripe.lineTo(80, 16);
    stripe.quadTo(90, 19, 98, 19);
    stripe.lineTo(99, 20);
    stripe.lineTo(0, 20);
    stripe.close();
    Path windshield = new Path();
    windshield.moveTo(76, 9);
    windshield.quadTo(81, 9, 87, 14);
    windshield.lineTo(78, 14);
    windshield.close();
    train(art, ink, carriage, stripe, windshield, model);
  }

  /** Region and light follow the selected clock; change the scenery without resetting its phase. */
  void setScene(boolean tokyo, boolean night) {
    if (this.tokyo == tokyo && this.night == night) return;
    frameReady = false;
    this.tokyo = tokyo;
    this.night = night;
    syncClock();
    if (!staticMode) invalidate();
  }

  void setWeather(HomeWeather.Condition condition) {
    if (weather == condition) return;
    weather = condition;
    weatherOverlay.setCondition(condition);
    if (!staticMode) invalidate();
  }

  void setStaticMode(boolean enabled) {
    if (staticMode == enabled) return;
    cancelFrame();
    staticMode = enabled;
    syncClock();
    invalidate();
  }

  void setExpress(boolean enabled) {
    if (express == enabled) return;
    // Re-anchor the simulation, not the draw schedule. Hidden/static views stay paused.
    express = enabled;
    travel.setExpress(enabled, SystemClock.uptimeMillis());
    if (!staticMode && canRun()) invalidate();
  }

  private int windStep(long now) {
    if (!express || staticMode || !canRun()) return -1;
    return TrainExpressStreaks.step(true, true, travel.positionAt(now));
  }

  void setMotionEnabled(boolean enabled) {
    if (motion == enabled) return;
    motion = enabled;
    syncClock();
    if (isAttachedToWindow() && aggregatedVisible) invalidate();
  }

  @Override protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    aggregatedVisible = isShown();
    syncClock();
  }

  void releaseWeatherArtwork() { weatherOverlay.releaseRaster(); }

  @Override protected void onDetachedFromWindow() {
    aggregatedVisible = false;
    syncClock();
    releaseWeatherArtwork();
    super.onDetachedFromWindow();
  }

  @Override public void onVisibilityAggregated(boolean visible) {
    super.onVisibilityAggregated(visible);
    aggregatedVisible = visible;
    syncClock();
  }

  @Override protected void onWindowVisibilityChanged(int visibility) {
    super.onWindowVisibilityChanged(visibility);
    syncClock();
  }

  private boolean canRun() {
    return motion && aggregatedVisible && isAttachedToWindow()
        && getWindowVisibility() == VISIBLE && sampleWidth > 0;
  }

  private void scheduleFrame(long now) {
    if (framePending) return;
    long wait = staticMode ? STATIC_STEP_MS - noiseTime(now) % STATIC_STEP_MS : 0;
    framePending = postDelayed(frame, wait + AmbientCadence.delayUntilNextFrame(now + wait));
  }

  private void cancelFrame() {
    frameReady = false;
    if (framePending) removeCallbacks(frame);
    framePending = false;
  }

  private void syncClock() {
    long now = SystemClock.uptimeMillis();
    boolean running = canRun();
    travel.setRunning(running && !staticMode, now);
    clouds.setRunning(running && !staticMode && !night, now);
    if ((!running || !staticMode) && staticResumedAt >= 0) {
      staticElapsed = noiseTime(now) % STATIC_CYCLE_MS;
      staticResumedAt = -1;
    }
    if (running) {
      if (staticMode) {
        if (staticResumedAt < 0) staticResumedAt = now;
      }
      scheduleFrame(now);
    } else {
      cancelFrame();
    }
  }

  private int cloudOffset(long now) {
    if (staticMode || night) return -1;
    int base = Math.round((tokyo ? 226f : 142f) * GRID - sampleWidth * .16f);
    return TrainCloudMotion.offset(clouds.positionAt(now), base, PIXEL_LOOP);
  }

  private long noiseTime(long now) {
    return staticResumedAt < 0 ? staticElapsed : staticElapsed + now - staticResumedAt;
  }

  private int staticFrameAt(long now) {
    return (int) (noiseTime(now) % STATIC_CYCLE_MS / STATIC_STEP_MS);
  }

  private long currentFrame(long now) {
    return staticMode ? -1L - staticFrameAt(now) : phaseAt(now);
  }

  @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
    super.onSizeChanged(width, height, oldWidth, oldHeight);
    if (width <= 0 || height <= 0) {
      sampleWidth = 0;
      syncClock();
      return;
    }
    float density = getResources().getDisplayMetrics().density;
    pixelScale = Math.min(density * 1.35f / GRID, height / (float) PIXEL_HEIGHT);
    sampleWidth = (int) Math.ceil(width / pixelScale);
    paneTop = Math.round((height - PIXEL_HEIGHT * pixelScale) * .5f);
    worldWidth = sampleWidth / GRID;
    bodyScale = Math.min(1f, worldWidth / 118f);
    lastDrawnPhase = Long.MIN_VALUE;
    frameReady = false;
    syncClock();
  }

  private long phaseAt(long now) {
    float distance = (float) travel.positionAt(now) * LOOP / CYCLE_MS;
    // Round only the pixels, not the clock: consistent motion beneath the stepped artwork.
    float startingPoint = tokyo ? 226f : 142f;
    panoramaOffset = Math.floorMod(
        Math.round((startingPoint + distance - worldWidth * .16f) * GRID), PIXEL_LOOP);
    sleeperOffset = Math.floorMod(Math.round(distance * 2.5f * GRID), TRACK_PERIOD);
    double phase = distance / LOOP * Math.PI * 2;
    float drift = (float) Math.sin(phase * 2) * Math.min(6, worldWidth * .025f);
    float bounce = (float) Math.sin(phase * 12) * .34f;
    trainX = Math.round(GRID * Math.max(0, (worldWidth - 101 * bodyScale) * .52f + drift));
    trainY = Math.round(GRID * (51 - 24 * bodyScale + bounce));
    return ((long) panoramaOffset << 48) | ((long) sleeperOffset << 40) | ((long) trainX << 8) | trainY;
  }

  @Override protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    if (sampleWidth == 0) return;
    syncClock();
    long now = SystemClock.uptimeMillis();
    lastDrawnPhase = frameReady ? readyFrame : currentFrame(now);
    frameReady = false;
    lastDrawnWindStep = windStep(now);
    lastDrawnCloudOffset = cloudOffset(now);

    // Only immutable raster artwork is sampled on screen; no frame bitmap is rewritten/uploaded.
    int save = canvas.save();
    canvas.translate(0, paneTop);
    canvas.scale(pixelScale, pixelScale);
    canvas.clipRect(0, 0, sampleWidth, PIXEL_HEIGHT);
    ink.setColor(0xffffffff);
    if (staticMode) {
      int top = (int) (-1L - lastDrawnPhase) * PIXEL_HEIGHT;
      noiseSource.set(0, top, STATIC_WIDTH, top + PIXEL_HEIGHT);
      Bitmap signal = staticPicture(lightStatic);
      for (int x = 0; x < sampleWidth; x += STATIC_WIDTH) {
        noiseTarget.set(x, 0, x + STATIC_WIDTH, PIXEL_HEIGHT);
        canvas.drawBitmap(signal, noiseSource, noiseTarget, ink);
      }
      canvas.restoreToCount(save);
      return;
    }
    Bitmap picture = landscape(tokyo, night, oled);
    Bitmap track = trackBitmap(tokyo, night, oled);
    Bitmap train = trainBitmap(model);
    canvas.drawColor(oled ? 0xff000000 : night ? 0xff172b43 : tokyo ? 0xff9ac9db : 0xffb1d3db);
    if (lastDrawnCloudOffset >= 0) drawClouds(canvas, lastDrawnCloudOffset);
    for (int x = -panoramaOffset; x < sampleWidth; x += PIXEL_LOOP)
      canvas.drawBitmap(picture, x, 0, ink);
    weatherOverlay.draw(canvas, sampleWidth, night, oled);
    for (int x = -sleeperOffset; x < sampleWidth; x += PIXEL_LOOP)
      canvas.drawBitmap(track, x, TRACK_TOP, ink);
    int trainWidth = Math.max(1, Math.round(train.getWidth() * bodyScale));
    int trainHeight = Math.max(1, Math.round(train.getHeight() * bodyScale));
    trainDestination.set(trainX, trainY, trainX + trainWidth, trainY + trainHeight);
    if (lastDrawnWindStep >= 0) {
      int tint = night || oled ? 0x00d4f2ff : 0x0028516c;
      for (int i = 0; i < TrainExpressStreaks.COUNT; i++) {
        int alpha = TrainExpressStreaks.alpha(i, lastDrawnWindStep);
        if (alpha == 0) continue;
        int x = TrainExpressStreaks.x(i, lastDrawnWindStep, sampleWidth);
        int y = TrainExpressStreaks.y(i, trainY);
        int length = TrainExpressStreaks.length(i, sampleWidth);
        // Long horizontal threads with a softer one-step tail read as wind, not weather.
        ink.setColor((alpha << 24) | tint);
        canvas.drawRect(x, y, x + length, y + 1, ink);
        ink.setColor(((alpha / 2) << 24) | tint);
        canvas.drawRect(x + length - 4, y + 1, x + length + 3, y + 2, ink);
      }
      ink.setColor(0xffffffff);
    }
    canvas.drawBitmap(train, null, trainDestination, ink);
    canvas.restoreToCount(save);
  }

  private void drawClouds(Canvas canvas, int offset) {
    ink.setColor(oled ? 0xff7894a1 : 0xffecf2eb);
    // Original three rectangles, now in a separate slow layer behind the hills and skyline.
    for (int tile = -offset; tile < sampleWidth; tile += PIXEL_LOOP) {
      for (int x = 56; x < 930; x += 158) {
        float left = tile + x * GRID;
        if (left + 26 * GRID <= 0 || left >= sampleWidth) continue;
        int y = 9 + x % 7;
        canvas.drawRect(left, (y + 4) * GRID, left + 26 * GRID, (y + 8) * GRID, ink);
        canvas.drawRect(left + 4 * GRID, (y + 2) * GRID, left + 21 * GRID, (y + 5) * GRID, ink);
        canvas.drawRect(left + 9 * GRID, y * GRID, left + 16 * GRID, (y + 3) * GRID, ink);
      }
    }
    ink.setColor(0xffffffff);
  }

  private static Bitmap staticPicture(boolean light) {
    if (staticAtlas != null && staticAtlasLight == light) return staticAtlas;
    int[] colors = TrainStaticArt.pixels(STATIC_WIDTH, PIXEL_HEIGHT, STATIC_COUNT, light);
    staticAtlas = Bitmap.createBitmap(colors, STATIC_WIDTH, PIXEL_HEIGHT * STATIC_COUNT,
        Bitmap.Config.ARGB_8888);
    staticAtlas.setDensity(Bitmap.DENSITY_NONE);
    staticAtlasLight = light;
    return staticAtlas;
  }

  private static int palette(boolean tokyo, boolean night, boolean oled) {
    return (tokyo ? 1 : 0) | (night ? 2 : 0) | (oled ? 4 : 0);
  }

  private static Bitmap trackBitmap(boolean tokyo, boolean night, boolean oled) {
    int variant = palette(tokyo, night, oled);
    Bitmap cached = TRACKS.get(variant);
    if (cached != null) return cached;
    Bitmap track = Bitmap.createBitmap(PIXEL_LOOP, PIXEL_HEIGHT - TRACK_TOP, Bitmap.Config.ARGB_8888);
    track.setDensity(Bitmap.DENSITY_NONE);
    Canvas c = new Canvas(track);
    Paint p = new Paint();
    int world = c.save();
    c.translate(0, -TRACK_TOP);
    c.scale(GRID, GRID);
    int ballast = oled ? 0xff000000 : night ? 0xff152636 : tokyo ? 0xff657a84 : 0xff82786c;
    rect(c, p, 0, 49, LOOP, 64, ballast);
    for (float x = 0; x < LOOP; x += TIE)
      rect(c, p, x, 52, x + 2, 56, night ? 0xff425a6c : 0xff68796f);
    rect(c, p, 0, 60, LOOP, 61, oled ? 0xff21313e : night ? 0xff2d465a : 0xff51646a);
    c.restoreToCount(world);
    // Paint the rails over the sleepers in bitmap coordinates. A fractional world-space
    // hairline can otherwise miss every pixel center on a small, unfiltered scene.
    drawRail(c, p, 51, night ? 0xff7794ad : 0xffc3cbc3);
    drawRail(c, p, 56, night ? 0xff56758d : 0xff9ca99f);
    TRACKS.put(variant, track);
    return track;
  }

  private static void drawRail(Canvas canvas, Paint paint, int worldY, int color) {
    int y = Math.round(worldY * GRID) - TRACK_TOP;
    rect(canvas, paint, 0, y, PIXEL_LOOP, y + 1, color);
  }

  private static void train(Canvas c, Paint ink, Path carriage, Path stripe, Path windshield,
      TrainRoster.Model model) {
    ink.setColor(0x82000000);
    c.drawOval(3, 21, 103, 27, ink);
    ink.setColor(0xff33445a);
    c.drawRoundRect(6, 18, 90, 24, 2, 2, ink);
    ink.setColor(model.bodyColor);
    c.drawPath(carriage, ink);
    ink.setColor(model.stripeColor);
    c.drawPath(stripe, ink);
    ink.setColor(0xff233f58);
    c.drawPath(windshield, ink);
    for (int x = 8; x < 72; x += 10)
      c.drawRoundRect(x, 10, x + 6, 14, 1, 1, ink);
    ink.setColor(0xffb5d6ec);
    c.drawRect(94, 17.2f, 99, 18.2f, ink);
    ink.setColor(0xff9db0bb);
    c.drawRect(29, 8, 29.6f, 20, ink);
    c.drawRect(63, 8, 63.6f, 20, ink);
  }

  private static Bitmap landscape(boolean tokyo, boolean night, boolean oled) {
    int palette = palette(tokyo, night, oled);
    Bitmap cached = PANORAMAS.get(palette);
    if (cached != null) return cached;
    Bitmap image = Bitmap.createBitmap(PIXEL_LOOP, PIXEL_HEIGHT, Bitmap.Config.ARGB_8888);
    image.setDensity(Bitmap.DENSITY_NONE);
    Canvas c = new Canvas(image);
    c.scale(GRID, GRID);
    Paint p = new Paint();
    int hill = night ? (oled ? 0xff172634 : 0xff28445c) : tokyo ? 0xff749a9b : 0xff7b9a78;
    int ground = night ? (oled ? 0xff263947 : 0xff3d5969) : tokyo ? 0xff657e73 : 0xff718367;
    rect(c, p, 0, 41, LOOP, HEIGHT, ground);
    drawSky(c, p, night, oled);
    if (!tokyo) {
      atlanta(c, p, night, oled, hill, ground);
      PANORAMAS.put(palette, image);
      return image;
    }
    polygon(c, p, hill, 0, 41, 25, 37, 58, 40, 98, 32, 150, 41, 196, 34, 230, 41,
        287, 35, 347, 40, 400, 33, 447, 38, 487, 32, 555, 41, 623, 34, 669, 40,
        713, 32, 765, 38, 810, 31, 867, 38, 923, 35, 960, 41, 960, 49, 0, 49);
    int light = night ? (oled ? 0xff637985 : 0xff95adbb) : 0xffd6eaeb;
    int window = night ? (oled ? 0xff917456 : 0xffcaa17b) : 0xffe7d2bb;
    // Tokyo skyline and a warm tower beacon.
    for (int i = 0; i < 12; i++) {
      int x = 15 + i * 16, top = 22 + i * 11 % 16;
      rect(c, p, x, top, x + 10, 49, i % 2 == 0 ? ground : hill);
      for (int j = top + 3; j < 46; j += 5) {
        rect(c, p, x + 2, j, x + 3, j + 1, window);
        if (j % 3 != 0) rect(c, p, x + 6, j, x + 7, j + 1, window);
      }
    }
    polygon(c, p, window, 95, 44, 101, 16, 102, 12, 103, 16, 109, 44,
        106, 44, 102, 24, 98, 44);
    rect(c, p, 98, 31, 106, 32, window);
    // Two slopes and a small snow cap make Fuji readable even at this size.
    polygon(c, p, night ? (oled ? 0xff294150 : 0xff486c85) : 0xff628ca5,
        228, 48, 263, 42, 284, 29, 314, 9, 337, 9, 357, 26, 378, 38, 416, 48);
    polygon(c, p, night ? (oled ? 0xffb1c7d0 : 0xffd1e1e5) : 0xffeff2eb,
        294, 22, 314, 9, 337, 9, 355, 24, 344, 21, 338, 25, 327, 20, 320, 23,
        315, 20, 307, 24, 306, 20);
    rect(c, p, 389, 20, 414, 21, light);
    rect(c, p, 253, 18, 278, 19, light);
    // Sea, distant island and a tiny shoreline lighthouse.
    rect(c, p, 461, 38, 667, 49,
        night ? (oled ? 0xff14384a : 0xff286478) : 0xff6da7b6);
    polygon(c, p, hill, 486, 38, 513, 33, 526, 35, 542, 31, 558, 38);
    for (int i = 0; i < 10; i++) {
      int x = 467 + i * 19, y = 41 + i * 3 % 6;
      rect(c, p, x, y, x + 4 + i % 6, y + 1, light);
    }
    rect(c, p, 630, 31, 635, 46, oled ? 0xff80909b : 0xffb7c5ca);
    rect(c, p, 629, 28, 636, 32, window);
    polygon(c, p, hill, 628, 28, 632, 24, 637, 28);
    // Village rooftops and a low orchard lead back into the skyline.
    for (int i = 0; i < 7; i++) {
      int x = 700 + i * 24, y = 35 + i * 5 % 7;
      rect(c, p, x + 2, y, x + 13, 49, ground);
      polygon(c, p, oled ? 0xff6b5254 : 0xff866b72,
          x - 1, y + 1, x + 8, y - 5, x + 17, y + 1);
      rect(c, p, x + 5, y + 4, x + 8, y + 7, window);
    }
    for (int x = 866; x < 944; x += 12) {
      rect(c, p, x + 2, 43, x + 3, 49, ground);
      p.setColor(oled ? 0xff314b42 : 0xff527a68);
      c.drawCircle(x + 2, 42, 3, p);
    }
    // Sakura avenues near Fuji, shoreline and villages, with smaller trees in the distance.
    int[] smaller = {207, 229, 249, 282, 305, 344, 373, 395, 413, 442, 664, 685,
        708, 735, 754, 782, 809, 837, 869, 910, 932};
    for (int i = 0; i < smaller.length; i++)
      sakura(c, p, smaller[i], 47 - i % 3, .43f + i % 5 * .075f, night, oled, false);
    int[] avenues = {190, 240, 264, 293, 357, 382, 430, 452, 671, 702, 729, 773,
        802, 840, 873, 908, 930};
    for (int i = 0; i < avenues.length; i++)
      sakura(c, p, avenues[i], 49, .73f + i % 4 * .12f, night, oled, i % 3 == 1);
    PANORAMAS.put(palette, image);
    return image;
  }


  private static void drawSky(Canvas c, Paint p, boolean night, boolean oled) {
    if (night) {
      int stars = oled ? 0xff7f9ea9 : 0xffa9c1ce;
      for (int i = 1; i < 39; i++) {
        int x = 10 + i * 23, y = 3 + i * 11 % 20;
        rect(c, p, x, y, x + (i % 6 == 0 ? 3 : 2), y + 2, stars);
      }
      for (int x = 178; x < 934; x += 312) {
        rect(c, p, x, 7, x + 7, 14, oled ? 0xffacb7b5 : 0xffccd5cd);
        rect(c, p, x + 4, 6, x + 8, 11, oled ? 0xff000000 : 0xff172b43);
      }
    } else {
      rect(c, p, 268, 8, 278, 16, oled ? 0xffd3ae6d : 0xfff4d694);
      rect(c, p, 270, 6, 276, 8, oled ? 0xffd3ae6d : 0xfff4d694);
      rect(c, p, 270, 16, 276, 18, oled ? 0xffd3ae6d : 0xfff4d694);
    }
  }

  private static void atlanta(Canvas c, Paint p, boolean night, boolean oled, int hill, int ground) {
    int skyline = night ? (oled ? 0xff263944 : 0xff35475b) : 0xff6a8593;
    int glass = night ? 0xffb69573 : 0xffd5e6e7;
    int brick = night ? 0xff85614e : 0xffb97558;
    int water = night ? (oled ? 0xff153745 : 0xff275465) : 0xff71aab0;
    polygon(c, p, hill, 0, 41, 46, 37, 106, 40, 168, 34, 210, 41, 268, 34,
        317, 26, 356, 28, 404, 33, 449, 30, 493, 36, 530, 41, 581, 37, 618, 40,
        664, 36, 722, 39, 780, 33, 828, 40, 879, 34, 921, 35, 960, 41, 960, 49, 0, 49);
    // Midtown and Downtown silhouettes, with Atlanta's familiar slender pointed tower.
    int[] tops = {30, 32, 26, 24, 35, 28, 17, 28, 26, 35, 22, 31, 30};
    for (int i = 0; i < tops.length; i++) {
      int x = 15 + i * 15, top = tops[i];
      rect(c, p, x, top, x + (i % 3 == 0 ? 12 : 10), 49, i % 2 == 0 ? skyline : ground);
      for (int y = top + 3; y < 45; y += 5)
        rect(c, p, x + 2, y, x + (i % 3 == 0 ? 7 : 4), y + 1, glass);
    }
    polygon(c, p, skyline, 103, 48, 103, 18, 105, 14, 107, 12, 108, 7, 109, 12,
        112, 15, 113, 19, 113, 48);
    rect(c, p, 105, 21, 111, 23, glass);
    // Red clay and the river cut interrupt the pine canopy.
    polygon(c, p, brick, 527, 49, 557, 39, 590, 40, 641, 35, 691, 40, 715, 49);
    polygon(c, p, water, 550, 49, 577, 42, 607, 43, 655, 38, 677, 43, 699, 49);
    for (int i = 0; i < 6; i++)
      rect(c, p, 570 + i * 18, 46 + i % 2, 578 + i * 18, 47 + i % 2, glass);
    // An old brick mill and a few low gabled homes.
    rect(c, p, 721, 34, 746, 49, brick);
    polygon(c, p, skyline, 718, 35, 733, 27, 750, 35);
    rect(c, p, 740, 21, 744, 34, brick);
    rect(c, p, 728, 38, 732, 42, glass);
    for (int i = 0; i < 5; i++) {
      int x = 770 + i * 25, y = 42 - i % 3;
      rect(c, p, x, y, x + 12, 49, ground);
      polygon(c, p, brick, x - 2, y, x + 6, y - 5, x + 14, y);
      rect(c, p, x + 3, y + 2, x + 6, y + 5, glass);
    }
    for (int i = 0; i < 33; i++) {
      int x = 19 + i * 28;
      if ((x > 25 && x < 180) || (x > 564 && x < 690) || (x > 719 && x < 748)) continue;
      pine(c, p, x, 48, .50f + ((i * 7) % 8) * .075f, night);
    }
    for (int i = 0; i < 14; i++) {
      int x = 201 + i * 24;
      pine(c, p, x, 49, .74f + ((i * 5) % 9) * .078f, night);
    }
    pine(c, p, 688, 49, 1.1f, night);
    pine(c, p, 915, 49, 1.22f, night);
  }

  private static void pine(Canvas c, Paint p, int x, int y, float size, boolean night) {
    int save = c.save();
    c.translate(x, y);
    c.scale(size, size);
    int dark = night ? 0xff244638 : 0xff456d4f;
    int light = night ? 0xff477559 : 0xff729b5b;
    rect(c, p, -1.45f, -11, 1.45f, 0, night ? 0xff77544c : 0xffaf7854);
    polygon(c, p, dark, 0, -23, 6, -14, 3, -14, 9, -8, 6, -8,
        11, -3, -11, -3, -6, -8, -9, -8, -3, -14, -6, -14);
    polygon(c, p, light, 0, -21, 2, -15, -2, -15, 4, -10, -5, -10, 4, -5, -7, -5);
    c.restoreToCount(save);
  }

  private static void sakura(Canvas c, Paint p, int x, int y, float size, boolean night,
      boolean oled, boolean petals) {
    int save = c.save();
    c.translate(x, y);
    c.scale(size, size);
    int wood = night && oled ? 0xff865d67 : 0xff8d665e;
    int outline = night ? (oled ? 0xff773d5f : 0xffa75078) : 0xffb35d87;
    int blossom = night ? (oled ? 0xffd387a4 : 0xffea98b4) : 0xfff2a5c1;
    int petal = night ? (oled ? 0xfff1b7c6 : 0xffffc2ce) : 0xffffd7de;
    rect(c, p, -1.5f, -10, 1.5f, 0, wood);
    polygon(c, p, wood, -1, -6, -8, -13, -7, -15, 1, -8, 7, -15, 8, -13, 1, -6);
    polygon(c, p, outline, -14, -15, -12, -15, -12, -19, -8, -19, -8, -21,
        -3, -21, -3, -23, 4, -23, 4, -21, 8, -21, 8, -19, 13, -19, 13, -16,
        15, -16, 15, -12, 12, -12, 12, -10, 6, -10, 6, -9, 1, -9, 1, -11,
        -5, -11, -5, -9, -10, -9, -10, -11, -14, -11);
    rect(c, p, -10, -17, -3, -12, blossom);
    rect(c, p, -6, -19, 4, -14, blossom);
    rect(c, p, -1, -21, 4, -16, blossom);
    rect(c, p, 5, -17, 12, -12, blossom);
    rect(c, p, -8, -17, -4.5f, -15, petal);
    rect(c, p, -2, -20, 2, -18, petal);
    rect(c, p, 7, -16, 10, -14, petal);
    // A couple sparse falling petals remain part of the panorama, not extra frame work.
    if (petals) {
      rect(c, p, 15, -9, 17, -7, blossom);
      rect(c, p, 19, -5, 21, -3, petal);
    }
    c.restoreToCount(save);
  }

  private static void rect(Canvas c, Paint paint, float l, float t, float r, float b, int color) {
    paint.setColor(color);
    c.drawRect(l, t, r, b, paint);
  }

  private static void polygon(Canvas c, Paint paint, int color, float... vertices) {
    Path path = new Path();
    path.moveTo(vertices[0], vertices[1]);
    for (int i = 2; i < vertices.length; i += 2) path.lineTo(vertices[i], vertices[i + 1]);
    path.close();
    paint.setColor(color);
    c.drawPath(path, paint);
  }
}
