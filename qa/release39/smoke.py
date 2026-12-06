"""Exercise Hikoboshi's real station and MP3 UI; never target a non-disposable device."""
from pathlib import Path
import hashlib
import os
import re
import subprocess
import struct
import time
import xml.etree.ElementTree as ET

P = "dev.kotoba.launcher.next"
E = Path(os.environ["E"])
A = ["adb", "-s", "emulator-5554"]


def adb(*args):
    return subprocess.check_output(A + [str(x) for x in args], timeout=20).decode(errors="replace").strip()


def sh(*args):
    return adb("shell", *args)


def wait(fn, description, maximum=30):
    end = time.monotonic() + maximum
    while time.monotonic() < end:
        try:
            result = fn()
        except (subprocess.SubprocessError, ET.ParseError):
            result = None
        if result:
            return result
        time.sleep(.4)
    raise AssertionError(f"Timed out: {description}")


def items():
    sh("rm", "-f", "/data/local/tmp/hiko039.xml")
    sh("uiautomator", "dump", "/data/local/tmp/hiko039.xml")
    xml = adb("exec-out", "cat", "/data/local/tmp/hiko039.xml")
    (E / "last-window.xml").write_text(xml, encoding="utf-8")
    root = ET.fromstring(xml)
    rows = list(root.iter("node"))
    for n in rows:
        if "isn't responding" in n.get("text", "") or "keeps stopping" in n.get("text", ""):
            raise AssertionError(n.get("text", ""))
    return [n for n in rows if n.get("package") == P]


def find(nodes, predicate):
    return next((n for n in nodes if predicate(n)), None)


def description(n):
    return n.get("content-desc", "")


def locate(predicate, label):
    return wait(lambda: find(items(), predicate), label)


def click_label(jp, en):
    matches = lambda n: n.get("clickable") == "true" and (
        n.get("text", "").startswith(jp) or en in description(n))
    click(locate(matches, f"{jp} / {en}"))


def bounds(n):
    return tuple(map(int, re.findall(r"\d+", n.get("bounds", ""))))


def center(n):
    x0, y0, x1, y1 = bounds(n)
    assert x1 > x0 and y1 > y0
    return (x0 + x1) // 2, (y0 + y1) // 2


def click(n):
    sh("input", "tap", *center(n))


def screenshot(name):
    png = subprocess.check_output(A + ["exec-out", "screencap", "-p"], timeout=20)
    assert png.startswith(b"\x89PNG\r\n\x1a\n")
    (E / f"{name}.png").write_bytes(png)
    (E / f"{name}.txt").write_text(sh("dumpsys", "window"))


def rotation(n):
    sh("settings", "put", "system", "accelerometer_rotation", 0)
    sh("settings", "put", "system", "user_rotation", n)
    sh("wm", "user-rotation", "lock", n)

    def screenshot_orientation():
        frame = subprocess.check_output(A + ["exec-out", "screencap", "-p"], timeout=20)
        if not frame.startswith(b"\x89PNG\r\n\x1a\n"):
            return False
        w, h = struct.unpack(">II", frame[16:24])
        return (w > h) == bool(n % 2)

    wait(screenshot_orientation, f"Android renders the requested orientation {n}")
    time.sleep(.8)


def seed(name, xml):
    directory = f"/data/user/0/{P}/shared_prefs"
    owner = sh("stat", "-c", "%u:%g", f"/data/user/0/{P}")
    path = E / "synthetic-prefs.xml"
    path.write_text('<?xml version="1.0" encoding="utf-8"?>\n<map>' + xml + '</map>')
    adb("push", path, "/data/local/tmp/hiko039-prefs.xml")
    sh(f"mkdir -p {directory}; chown {owner} {directory}; chmod 771 {directory}; "
       f"cp /data/local/tmp/hiko039-prefs.xml {directory}/{name}.xml; "
       f"chown {owner} {directory}/{name}.xml; chmod 660 {directory}/{name}.xml; "
       f"restorecon -RF {directory}")
    path.unlink()


assert adb("emu", "avd", "name").splitlines()[0] == "HikoboshiLayout39"
assert sh("getprop", "ro.kernel.qemu") == "1" and sh("id", "-u") == "0"
assert re.search(r"versionCode=41\b", sh("dumpsys", "package", P))
apk = sh("pm", "path", P).splitlines()[0].removeprefix("package:")
assert sh("sha256sum", apk).split()[0] == hashlib.sha256(
    Path("build/direct/kotoba-next.apk").read_bytes()).hexdigest()
sh("am", "force-stop", P)
seed("first_open_setup", '<int name="state" value="2" />')
seed("local_release_notes", '<long name="shown_version" value="41" />')
seed("kotoba", '<string name="trainStationModel">blue_bullet</string>')
for k in ("window_animation_scale", "transition_animation_scale"):
    sh("settings", "put", "global", k, "0")

sh("am", "start", "-n", P + "/dev.kotoba.launcher.MainActivity")
locate(lambda n: description(n).endswith("Hold to open the train station."), "foreground Home before rotating")
rotation(1)
train = locate(lambda n: description(n).endswith("Hold to open the train station."),
               "Home train card")
x, y = center(train)
sh("input", "swipe", x, y, x, y, 670)
sign = lambda n: description(n) == "彦星駅 · Hikoboshi Station"
board = lambda n: description(n) == "発車案内 · Departures"
sx = bounds(locate(sign, "station sign"))
screenshot("station-open-before-selection")
heading = find(items(), board)
rows = [n for n in items() if re.search(r"Platform \d+ · ", description(n))]
assert heading is not None and rows, (
    "Departures heading or rows missing", [description(n) for n in items() if description(n)])
bx = bounds(heading)
assert bx[0] >= sx[2] and abs(sx[1] - bx[1]) < 40, (sx, bx)
platform = lambda i: lambda n: f"Platform {i} · " in description(n)
click(locate(platform(2), "platform 2"))
locate(lambda n: platform(2)(n) and "Selected" in description(n), "train selected without closing station")
screenshot("station-landscape")

def page():
    return {int(m.group(1)) for n in items()
            if (m := re.search(r"Platform (\d+) · ", description(n)))}

for _ in range(14):
    if max(page(), default=0) >= 17:
        break
    ns = items()
    scroll = next((n for n in ns if n.get("scrollable") == "true"
                   and bounds(n)[0] >= bx[0] - 10), None)
    assert scroll is not None, "departure list must scroll independently"
    x0, y0, x1, y1 = bounds(scroll)
    x = (x0 + x1) // 2
    sh("input", "swipe", x, y1 - 14, x, y0 + 14, 410)
assert max(page(), default=0) >= 17
before = page()
rotation(0)
locate(sign, "station retained in portrait")
after = page()
assert before & after and min(after) > 1, (before, after)
screenshot("station-portrait")
rotation(3)
locate(sign, "station retained in opposite landscape")
assert after & page()
assert 'trainStationModel' in sh("cat", f"/data/user/0/{P}/shared_prefs/kotoba.xml")
click_label("閉じる", "Close station")
locate(lambda n: description(n).endswith("Hold to open the train station."), "closed station back to Home")
print("PASS station entry, landscape side-by-side, selection, deep scroll, rotation and close", flush=True)

rotation(0)
click_label("設定", "Settings")
click_label("再生", "Playback")
click_label("再生プレーヤー（ベータ）", "Now Playing (Beta)")
click_label("再生プレーヤーを開く", "Open Now Playing (Beta)")
player = lambda n: description(n) == "Now Playing beta"
locate(player, "exact MP3 now-playing panel, not a settings label")
locate(lambda n: "Rotary navigation" in description(n), "player wheel")
screenshot("mp3-portrait")
rotation(1)
locate(player, "MP3 stays open in landscape")
screenshot("mp3-landscape")
sh("wm", "size", "320x700")
locate(player, "MP3 stays open in compact landscape")
screenshot("mp3-compact-landscape")
assert not re.search(r"Process: " + re.escape(P) + r"(?:\s|,)", sh("logcat", "-b", "crash", "-d"))
print("PASS MP3 entry, wheel, portrait, landscape and compact landscape", flush=True)
