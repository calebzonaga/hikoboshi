from pathlib import Path
import hashlib, os, re, subprocess as sp, time
import xml.etree.ElementTree as ET
E=Path(os.environ['E']);P='dev.kotoba.launcher.next';F='qa.hikoboshi.mediafixture'
A=['adb','-s','emulator-5554']
i=0
def adb(*p):return sp.check_output(A+list(map(str,p)),stderr=sp.STDOUT,timeout=85).decode(errors='replace').strip()
def sh(*p):return adb('shell',*p)
def note(m):print(m,flush=True)
def wait(fn,m,n=12):
 err=None
 for _ in range(n):
  try:
   v=fn()
   if v:return v
  except (sp.SubprocessError,ET.ParseError) as e:err=e
  time.sleep(.7)
 raise AssertionError((m,err))
def nodes():
 global i
 i+=1
 sh('uiautomator','dump','/data/local/tmp/release33.xml')
 x=adb('exec-out','cat','/data/local/tmp/release33.xml')
 (E/f'ui-{i%12}.xml').write_text(x)
 ns=list(ET.fromstring(x).iter('node'))
 labels={n.get('text','') for n in ns if n.get('package')=='android'}
 if any('Hikoboshi' in t and ("isn't responding" in t or 'keeps stopping' in t) for t in labels):
  raise AssertionError(f'Hikoboshi app failed: {labels}')
 if labels & {"System UI isn't responding","Quickstep isn't responding","Pixel Launcher isn't responding"}:
  x=find(ns,'Close app','android',True)
  if x:tap(x[0]);note('Dismissed known emulator system UI dialog');return []
 return ns
def find(ns,term,pkg=P,click=False):
 return [n for n in ns if (not pkg or n.get('package')==pkg) and (not click or n.get('clickable')=='true') and term.casefold() in (n.get('text','')+' '+n.get('content-desc','')).casefold()]
def tap(n):
 x0,y0,x1,y1=map(int,re.findall(r'\d+',n.get('bounds')));assert x1>x0 and y1>y0
 sh('input','tap',(x0+x1)//2,(y0+y1)//2)
def see(t,pkg=P):return wait(lambda:find(nodes(),t,pkg),t)
def hit(t,pkg=P):
 def pick():
  ns=nodes()
  return find(ns,t,pkg,True) or find(ns,t,pkg)
 tap(wait(pick,t)[0])
def either(*terms):
 def match():
  n=nodes()
  return next((a for t in terms if (a:=find(n,t,P,True) or find(n,t))),[])
 return wait(match,terms)
def dump(name):
 (E/(name+'.png')).write_bytes(sp.check_output(A+['exec-out','screencap','-p'],timeout=15))
def launch():
 sh('am','start','-n',f'{P}/dev.kotoba.launcher.MainActivity')
def first():
 return re.search(r'firstInstallTime=([^\n]+)',sh('dumpsys','package',P)).group(1)
def seed(path,s):
 d=f'/data/user/0/{P}'
 owner=sh('stat','-c','%u:%g',d)
 tmp=E/'seed.xml';tmp.write_text('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>'+s+'</map>')
 adb('push',tmp,'/data/local/tmp/t33-seed.xml')
 sh(f'mkdir -p {d}/shared_prefs; chown {owner} {d}/shared_prefs; chmod 771 {d}/shared_prefs; cp /data/local/tmp/t33-seed.xml {d}/shared_prefs/{path}.xml; chown {owner} {d}/shared_prefs/{path}.xml; chmod 660 {d}/shared_prefs/{path}.xml; restorecon -RF {d}/shared_prefs')
def media():
 s=sh('dumpsys','media_session')
 (E/'media-session.txt').write_text(s);return s
def rotate(n):
 sh('settings','put','system','accelerometer_rotation','0')
 sh('settings','put','system','user_rotation',n)
 time.sleep(1)
def row(*terms):
 for _ in range(8):
  ns=nodes()
  for t in terms:
   if hits:=find(ns,t,P,True) or find(ns,t):
    tap(hits[0]);return
  sh('input','swipe',153,660,153,330,350)
 raise AssertionError(terms)
assert adb('emu','avd','name').splitlines()[0].strip()=='Release33HostedQA'
assert sh('getprop','ro.kernel.qemu')=='1'
assert sh('getprop','ro.build.version.sdk')=='29' and sh('id','-u')=='0'
for k in ('window_animation_scale','transition_animation_scale','animator_duration_scale'):
 sh('settings','put','global',k,'0')
rotate(0)
assert 'Success' in adb('install','--no-streaming',E/'baseline.apk')
assert 'versionCode=34 ' in sh('dumpsys','package',P)
t=first()
seed('first_open_setup','<int name="state" value="2" />')
seed('local_release_notes','<long name="shown_version" value="34" />')
seed('kotoba','<string name="qa_release33_retention">seed-keep-33</string>')
assert 'Success' in adb('install','--no-streaming','-r',E/'candidate.apk')
assert 'versionCode=35 ' in sh('dumpsys','package',P) and first()==t
assert 'seed-keep-33' in sh('cat',f'/data/user/0/{P}/shared_prefs/kotoba.xml')
p=sh('pm','path',P).splitlines()[0].removeprefix('package:')
assert sh('sha256sum',p).split()[0]==hashlib.sha256((E/'candidate.apk').read_bytes()).hexdigest()
note('PASS exact signed 34→35 upgrade retained install timestamp and existing preference')
launch();see('Got it');see('Now Playing (Beta)');hit('Got it')
note('PASS English release notes')
# Enter settings on a settled launcher before starting the external app.
see('ご挨拶')
time.sleep(1)
for attempt in range(4):
 n=nodes()
 if find(n,'画面配置') or find(n,'外観') or find(n,'言語設定'):break
 controls=find(n,'設定 · Settings',P,True)
 assert controls,'Home Settings control is missing'
 tap(controls[0])
 time.sleep(1)
else:
 dump('settings-entry-failed')
 raise AssertionError('Home Settings control did not open after four real taps')
row('再生バー・表示効果','Playback','再生')
see('再生プレーヤー（ベータ）')
pref=sh('cat',f'/data/user/0/{P}/shared_prefs/kotoba.xml')
assert not re.search(r'<boolean name="now_playing_beta" value="true"',pref)
assert not find(nodes(),'Open Now Playing (Beta)')
tap(either('再生プレーヤー（ベータ）','Now Playing (Beta)')[0])
wait(lambda:re.search(r'<boolean name="now_playing_beta" value="true"',sh('cat',f'/data/user/0/{P}/shared_prefs/kotoba.xml')),'beta actually on')
note('PASS default-off player beta can be enabled through Settings')
for _ in range(2):
 sh('input','keyevent','KEYCODE_BACK');time.sleep(.55)
see('ご挨拶')
assert 'Success' in adb('install','--no-streaming',E/'fixture.apk')
sh('cmd','notification','allow_listener',f'{P}/dev.kotoba.launcher.MediaAccess')
sh('am','start','-n',f'{F}/.PlayerActivity','--es','command','play')
wait(lambda:'Fixture Track 01' in media(),'fixture MediaSession')
launch();see('Fixture Track 01')
time.sleep(1.3)
dock=False
for attempt in range(4):
 n=nodes()
 if find(n,'NOW PLAYING'):dock=True;break
 hits=find(n,'Open player beta',P,True)
 if hits:tap(hits[attempt%len(hits)])
 time.sleep(.9)
if not dock and find(nodes(),'NOW PLAYING'):dock=True
if dock:
 note('PASS the Home dock opens Now Playing')
else:
 dump('dock-entry-diagnostic')
 note('Dock did not open in this harness; trying the explicit Settings entry')
 for attempt in range(4):
  n=nodes()
  if find(n,'外観') or find(n,'画面配置') or find(n,'言語設定'):break
  hits=find(n,'設定 · Settings',P,True)
  if hits:tap(hits[0])
  time.sleep(.85)
 else:raise AssertionError('No Settings entry after returning from synthetic external app')
 row('再生バー・表示効果','Playback','再生')
 tap(either('再生プレーヤーを開く','Open Now Playing (Beta)')[0])
see('NOW PLAYING');see('Fixture Track 01');dump('portrait')
hit('一時停止 · Pause')
wait(lambda:'callback-pause' in sh('logcat','-d','-s','HikoMediaFixture'),'external pause callback')
hit('再生 · Play')
wait(lambda:'callback-play' in sh('logcat','-d','-s','HikoMediaFixture'),'external play callback')
note('PASS beta off by default; opt-in enabled external pause and play')
rotate(1)
see('NOW PLAYING');see('Fixture Track 01');dump('landscape')
wm=sh('dumpsys','input')
assert re.search(r'SurfaceOrientation:\s*1\b',wm), 'landscape rotation check'
note('PASS Now Playing and external track display in portrait and landscape')
rotate(0);see('NOW PLAYING')
adb('push',E/'QA-Beta-Tone.mp3','/sdcard/Download/QA-Beta-Tone.mp3')
sh('am','broadcast','-a','android.intent.action.MEDIA_SCANNER_SCAN_FILE','-d','file:///sdcard/Download/QA-Beta-Tone.mp3')
hit('Add local MP3')
for _ in range(8):
 n=nodes()
 if h:=find(n,'QA-Beta-Tone',None):tap(h[0]);break
 if h:=find(n,'Show roots',None) or find(n,'Open navigation drawer',None):tap(h[0]);hit('Downloads',None)
 elif h:=find(n,'Downloads',None):tap(h[0])
 time.sleep(.45)
else:raise AssertionError('The Android picker did not show the synthetic Downloads file')
n=nodes()
if not find(n,'NOW PLAYING'):
 for label in ('Open','Select','Done'):
  if h:=[x for x in find(n,label,None,True) if 'documentsui' in x.get('package','')]:
   tap(h[-1]);break
see('NOW PLAYING')
assert 'HikoboshiLocalMp3' not in media()
hit('再生 · Play')
def local_playing():
 s=media()
 if 'HikoboshiLocalMp3' not in s:return False
 r=s.split('HikoboshiLocalMp3',1)[-1][:5500]
 return 'QA-Beta-Tone' in r and re.search(r'state=PlaybackState\s*\{?state=3',r)
wait(local_playing,'synthetic local MP3 is playing in Hikoboshi')
note('PASS Android file picker and native playback of local MP3')
assert not re.search(r'Process: '+re.escape(P)+r'(?:\s|,)',sh('logcat','-b','crash','-d'))
assert dock, 'Playback can work via Settings but Home dock entry is not proven'
note('PASS signed Android runtime release gate')
