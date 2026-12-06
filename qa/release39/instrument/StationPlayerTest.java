package qa.hikoboshi.layout39;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class StationPlayerTest extends Instrumentation {
    private static final String PKG = "dev.kotoba.launcher.next";
    private static final Pattern PLATFORM = Pattern.compile("Platform (\\d+) ·");
    private UiAutomation ui;
    private File evidence;

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context app = getTargetContext();
            check(PKG.equals(app.getPackageName()), "unexpected target");
            evidence = new File(app.getFilesDir(), "layout39-proof");
            check(evidence.isDirectory() || evidence.mkdirs(), "evidence directory");
            app.getSharedPreferences("first_open_setup", 0).edit().putInt("state", 2).commit();
            app.getSharedPreferences("local_release_notes", 0).edit().putLong("shown_version", 41).commit();
            app.getSharedPreferences("kotoba", 0).edit()
                .putString("trainStationModel", "blue_bullet").putBoolean("now_playing_beta", false).commit();
            ui = getUiAutomation();
            Intent entry = new Intent().setClassName(PKG, "dev.kotoba.launcher.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity activity = startActivitySync(entry);
            waitNode(isTrain(), "Home train");
            rotate(activity, UiAutomation.ROTATION_FREEZE_90, true);
            waitNode(isTrain(), "landscape Home train");
            SystemClock.sleep(850);
            // This executes the same real long-click listener TalkBack uses.
            act(isTrain(), AccessibilityNodeInfo.ACTION_LONG_CLICK, "Home train Examine");
            waitNode(isSign(), "station sign");
            capture("station-as-opened");
            AccessibilityNodeInfo sign = waitNode(isSign(), "station sign");
            AccessibilityNodeInfo board = waitNode(n -> desc(n).contains("Departures")
                || label(n).contains("発車案内"), "departures board");
            Rect left = rect(sign), right = rect(board);
            check(right.left >= left.right - 2, "landscape station not side by side: " + left + " / " + right);
            act(n -> platform(n) == 2, AccessibilityNodeInfo.ACTION_CLICK, "platform 2");
            waitNode(n -> platform(n) == 2 && desc(n).contains("Selected"), "new selected train");
            for (int i = 0; i < 14 && visiblePlatforms().stream().noneMatch(v -> v >= 17); i++) {
                act(n -> n.isScrollable() && rect(n).left >= right.left - 12,
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, "scroll departures independently");
                SystemClock.sleep(450);
            }
            Set<Integer> deep = visiblePlatforms();
            check(deep.stream().anyMatch(v -> v >= 17), "deep departure rows unavailable: " + deep);
            rotate(activity, UiAutomation.ROTATION_FREEZE_0, false);
            waitNode(isSign(), "station retained after rotation");
            SystemClock.sleep(400);
            Set<Integer> after = visiblePlatforms();
            check(after.stream().anyMatch(deep::contains) && !after.contains(1),
                "rotation lost departure scroll: " + deep + " / " + after);
            capture("station-portrait");
            act(button("閉じる", "Close"), AccessibilityNodeInfo.ACTION_CLICK, "close station");
            waitNode(isTrain(), "return to Home");
            System.out.println("PASS station: landscape, select, deep scroll, portrait rotation and close");

            act(button("設定", "Settings"), AccessibilityNodeInfo.ACTION_CLICK, "Home Settings");
            act(button("再生", "Playback"), AccessibilityNodeInfo.ACTION_CLICK, "Playback settings");
            act(button("再生プレーヤー（ベータ）", "Now Playing (Beta)"),
                AccessibilityNodeInfo.ACTION_CLICK, "enable player beta");
            act(button("再生プレーヤーを開く", "Open Now Playing (Beta)"),
                AccessibilityNodeInfo.ACTION_CLICK, "open player from Settings");
            Predicate<AccessibilityNodeInfo> player = n -> desc(n).equals("Now Playing beta");
            waitNode(player, "real Now Playing panel");
            waitNode(n -> desc(n).contains("Rotary navigation"), "wheel");
            capture("mp3-portrait");
            rotate(activity, UiAutomation.ROTATION_FREEZE_90, true);
            waitNode(player, "landscape Now Playing panel after rotation");
            capture("mp3-landscape");
            System.out.println("PASS MP3 beta entry and rotation with wheel and LCD");
            result.putString("stream", "\nPASS_EXACT_SOURCE_NATIVE_LAYOUT\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            try { capture("failure"); } catch (Throwable ignored) {}
            result.putString("stream", "\nFAIL: " + failure + "\n" + android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void rotate(Activity a, int mode, boolean landscape) {
        check(ui.setRotation(mode), "rotation rejected");
        long end = SystemClock.uptimeMillis() + 6500;
        while (SystemClock.uptimeMillis() < end) {
            android.content.res.Configuration c = a.getResources().getConfiguration();
            if (landscape ? c.orientation == 2 : c.orientation == 1) {
                SystemClock.sleep(900); return;
            }
            SystemClock.sleep(160);
        }
        throw new AssertionError("target activity did not rotate: landscape=" + landscape);
    }

    private List<AccessibilityNodeInfo> nodes() {
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        AccessibilityNodeInfo root = ui.getRootInActiveWindow();
        if (root == null) return nodes;
        ArrayDeque<AccessibilityNodeInfo> pending = new ArrayDeque<>();
        pending.push(root);
        while (!pending.isEmpty() && nodes.size() < 900) {
            AccessibilityNodeInfo n = pending.pop();
            if (n.isVisibleToUser() && PKG.contentEquals(text(n.getPackageName()))) nodes.add(n);
            for (int i = n.getChildCount() - 1; i >= 0; i--) {
                AccessibilityNodeInfo child = n.getChild(i);
                if (child != null) pending.push(child);
            }
        }
        return nodes;
    }

    private AccessibilityNodeInfo waitNode(Predicate<AccessibilityNodeInfo> match, String why) {
        long end = SystemClock.uptimeMillis() + 11000;
        while (SystemClock.uptimeMillis() < end) {
            for (AccessibilityNodeInfo n : nodes()) if (match.test(n)) return n;
            SystemClock.sleep(230);
        }
        throw new AssertionError("missing " + why);
    }

    private void act(Predicate<AccessibilityNodeInfo> match, int action, String why) {
        AccessibilityNodeInfo n = waitNode(x -> match.test(x)
          && x.getActionList().stream().anyMatch(a -> a.getId() == action), why);
        check(n.performAction(action), "action rejected: " + why);
    }

    private void capture(String name) throws Exception {
        if (ui == null || evidence == null) return;
        try (OutputStreamWriter writer = new OutputStreamWriter(
                new FileOutputStream(new File(evidence, name + ".txt")), StandardCharsets.UTF_8)) {
            for (AccessibilityNodeInfo n : nodes())
                writer.write(rect(n) + " | " + label(n) + " | " + desc(n) + " | " + n.getClassName() + "\n");
        }
        Bitmap screenshot = ui.takeScreenshot();
        if (screenshot != null) try (FileOutputStream out = new FileOutputStream(new File(evidence, name + ".png"))) {
            screenshot.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    private Set<Integer> visiblePlatforms() {
        Set<Integer> rows = new HashSet<>();
        for (AccessibilityNodeInfo n : nodes()) if (platform(n) != -1) rows.add(platform(n));
        return rows;
    }
    private static int platform(AccessibilityNodeInfo n) {
        Matcher match = PLATFORM.matcher(desc(n));
        return match.find() ? Integer.parseInt(match.group(1)) : -1;
    }
    private static Predicate<AccessibilityNodeInfo> isTrain() {
        return n -> desc(n).endsWith("Hold to open the train station.");
    }
    private static Predicate<AccessibilityNodeInfo> isSign() {
        return n -> desc(n).equals("彦星駅 · Hikoboshi Station") || label(n).equals("彦星駅");
    }
    private static Predicate<AccessibilityNodeInfo> button(String jp, String en) {
        return n -> n.isClickable() && (label(n).contains(jp) || desc(n).contains(jp) || desc(n).contains(en));
    }
    private static Rect rect(AccessibilityNodeInfo n) { Rect r = new Rect(); n.getBoundsInScreen(r); return r; }
    private static String text(CharSequence s) { return s == null ? "" : s.toString(); }
    private static String label(AccessibilityNodeInfo n) { return text(n.getText()); }
    private static String desc(AccessibilityNodeInfo n) { return text(n.getContentDescription()); }
    private static void check(boolean yes, String reason) { if (!yes) throw new AssertionError(reason); }
}
