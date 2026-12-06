#!/usr/bin/env python3
"""Run only against the reserved disposable API29 guest. Args: SDK adb port serial debugQA oldOfficial futureOfficial output."""
import hashlib, pathlib, re, subprocess, sys, tempfile, time, xml.etree.ElementTree as ET

adb, port, serial, debug, old, future, out = sys.argv[1:]
assert port == "5037" and serial == "emulator-5554", "Not the reserved guest"
PKG="dev.kotoba.launcher.next"
ACT=PKG+"/dev.kotoba.launcher.MainActivity"
G="/data/local/tmp/hikoboshi-ticket-fixture"
FUTURE="e73eecda7708df5e832340d5077ddbfa25b06a3c2175ee4d47efa97f528f6691"
fixture=pathlib.Path(future).read_bytes()
assert hashlib.sha256(fixture).hexdigest()==FUTURE
out=pathlib.Path(out)
out.mkdir(parents=True,exist_ok=True)

def a(*args, timeout=120):
    return subprocess.check_output([adb,"-P",port,"-s",serial,*map(str,args)],
                                   stderr=subprocess.STDOUT,timeout=timeout).decode(errors="replace").strip()
def sh(cmd):
    return a("shell",cmd)
def run(cmd):
    return sh("run-as "+PKG+" sh -c "+repr(cmd))
def upload(path, name):
    a("push",str(path),G+"/"+name)
    sh("chmod 0644 "+G+"/"+name)
def put(path, internal):
    upload(path,"incoming")
    sh("cat "+G+"/incoming | run-as "+PKG+" sh -c "+repr("cat > "+internal))
class Node(ET.Element):
    def __bool__(self): return True

def wait(tag, predicate, attempts=6):
    last=""
    for i in range(attempts):
        try:
            print(sh("uiautomator dump "+G+"/window.xml"),flush=True)
            last=a("exec-out","cat",G+"/window.xml")
            (out/(tag+f"-{i}.xml")).write_text(last)
            nodes=list(ET.fromstring(last, parser=ET.XMLParser(target=ET.TreeBuilder(element_factory=Node))).iter("node"))
            if predicate(nodes): return nodes
        except (subprocess.SubprocessError,ET.ParseError): pass
        time.sleep(1)
    raise AssertionError(tag+" not reached, see captured XML")
def find(nodes, pattern, package=PKG, clickable=False):
    for n in nodes:
        labels=n.get("text","")+" "+n.get("content-desc","")
        if n.get("package")==package and (not clickable or n.get("clickable")=="true") and re.search(pattern,labels,re.I):
            return n
def touch(node):
    x1,y1,x2,y2=map(int,re.findall(r"\d+",node.get("bounds","")))
    assert x2>x1 and y2>y1
    sh(f"input tap {(x1+x2)//2} {(y1+y2)//2}")
def tap_until(tag, pattern, package=PKG, attempts=6):
    x=wait(tag,lambda ns:find(ns,pattern,package,True) is not None, attempts)
    touch(find(x,pattern,package,True))
def scroll_inside():
    root=ET.fromstring(a("exec-out","cat",G+"/window.xml"))
    rects=[list(map(int, re.findall(r"\d+",n.get("bounds",""))))
           for n in root.iter("node") if n.get("scrollable")=="true" and n.get("package")==PKG]
    x1,y1,x2,y2=max(rects,key=lambda r:(r[2]-r[0])*(r[3]-r[1]))
    x=(x1+x2)//2
    h=y2-y1
    sh(f"input swipe {x} {y1+int(.87*h)} {x} {y1+int(.23*h)} 340")
    time.sleep(.4)

assert a("get-serialno")==serial
assert sh("getprop ro.kernel.qemu")=="1"
assert sh("getprop ro.build.version.sdk")=="35"
assert a("emu","avd","name").splitlines()[0].strip()=="HikoboshiUpdater43"
sh("input keyevent KEYCODE_WAKEUP")
sh("wm dismiss-keyguard")
# Fresh reserved guest only: remove an older fixture APK only if explicitly marked debuggable.
try: existing=sh("pm path "+PKG)
except subprocess.CalledProcessError: existing=""
if existing:
    assert "DEBUGGABLE" in sh("dumpsys package "+PKG), "Refusing to remove the official app"
    assert a("uninstall",PKG).splitlines()[-1]=="Success"
assert a("install","--no-streaming",debug).splitlines()[-1]=="Success"
assert "DEBUGGABLE" in sh("dumpsys package "+PKG)
print("Installed disposable QA app",flush=True)
sh("mkdir -p "+G)
run("mkdir -p cache/official-update shared_prefs files")
put(old,"files/qa-official-installed.apk")
sh("cmd connectivity airplane-mode enable")
sh("svc wifi disable")
assert sh("settings get global airplane_mode_on")=="1"
assert sh("settings get global wifi_on")=="0"
print("Guest airplane mode on; Wi-Fi off",flush=True)
a("logcat","-b","crash","-c")

with tempfile.TemporaryDirectory() as temp:
    td=pathlib.Path(temp)
    def pref(name, body):
        f=td/name
        f.write_text('<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>'+body+'</map>')
        put(f,"shared_prefs/"+name)
    pref("first_open_setup.xml",'<int name="state" value="2" />')
    pref("local_release_notes.xml",'<long name="shown_version" value="43" />')
    pref("kotoba.xml",'<boolean name="motion" value="false" /><boolean name="search_gesture_tip_handled" value="true" />')
    apkpath="cache/official-update/"+FUTURE+".apk"
    for name, tag, contents, verified, expect_kept in [
        ("valid","v0.2.42",fixture,True,True),
        ("bad-sha","v0.2.42",fixture[:-1]+bytes([fixture[-1]^1]),False,False),
        ("wrong-track","v0.2.42-beta.1",fixture,False,True)
    ]:
        sh("am force-stop "+PKG)
        local=td/"candidate"
        local.write_bytes(contents)
        put(local,apkpath)
        pref("official_updates.xml",f'<boolean name="auto" value="false" /><string name="track">stable</string><string name="verified_ticket">{tag}|{FUTURE}|{len(fixture)}</string>')
        sh("am start -n "+ACT)
        # If the console uses different labels, this still saves full UI XML evidence.
        home=wait(name+"-home",lambda ns:find(ns,r"設定|Settings",clickable=True) or find(ns,r"Got it",clickable=True))
        if find(home,r"Got it",clickable=True):
            touch(find(home,r"Got it",clickable=True))
        tap_until(name+"-settings",r"設定|Settings")
        # Data may be lower than the viewport on the compact AVD.
        for _ in range(4):
            try:
                tap_until(name+"-data",r"^データ( ·|$)|Data and backups",attempts=2)
                break
            except AssertionError:
                scroll_inside()
        else: raise AssertionError("Data settings not found")
        for _ in range(4):
            try:
                ns=wait(name+"-update",lambda xs:find(xs,r"更新をインストール|Install verified update",clickable=True)
                        if verified else find(xs,r"更新を確認|Check for updates",clickable=True),attempts=2)
                break
            except AssertionError:
                scroll_inside()
        else: raise AssertionError("Update controls not found")
        assert (find(ns,r"更新をインストール|Install verified update",clickable=True) is not None) == verified, name
        assert ("verified_ticket" in run("cat shared_prefs/official_updates.xml")) == expect_kept, name
        print("PASS verified-state",name,flush=True)
        if verified:
            focus=sh("dumpsys activity activities")
            assert "mResumedActivity" not in focus or PKG in focus.split("mResumedActivity")[-1].splitlines()[0], "An installer launched automatically"
            touch(find(ns,r"更新をインストール|Install verified update",clickable=True))
            n=wait("explicit-installer",lambda xs:find(xs,r"インストールの許可|権限を開く")
                    or find(xs,r"install|update",package="com.google.android.packageinstaller")
                    or find(xs,r"install|update",package="com.android.packageinstaller"))
            if find(n,r"権限を開く",clickable=True):
                touch(find(n,r"権限を開く",clickable=True))
                wait("android-installer-access",lambda xs:find(xs,r"Allow from this source|Install unknown apps",package="com.android.settings"))
                sh("input keyevent KEYCODE_BACK")
                wait("permission-roundtrip",lambda xs:find(xs,r"更新をインストール|Install verified update",clickable=True))
            # Deliberately do not approve an install over the different QA debug signer.
            sh("am force-stop "+PKG)
        print("PASS",name,flush=True)
crashes=a("logcat","-b","crash","-d")
(out/"crash.log").write_text(crashes)
assert PKG not in crashes
print("PASS no launcher crashes")
