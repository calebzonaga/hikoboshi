#!/usr/bin/env python3
import os,sys,socket,subprocess,time,signal,secrets,re,hashlib,json,shutil
from pathlib import Path
from xml.etree import ElementTree as ET
from collections import Counter
root=Path(os.environ['HIKO_QA_ROOT']).resolve()
sdk=Path(os.environ['ANDROID_HOME']).resolve(); adb=sdk/'platform-tools/adb'; bt=sdk/'build-tools/35.0.0'
emu=sdk/'emulator/emulator'; pkg='dev.kotoba.launcher.next'
oldcert='7586f198afc85144eadfa121d24da8ac31b5cf2d01aca6ec5db872391f4532cd'
newcert='f4a4213ae4ae6eed2f444f70066d390b66a33a4c014fcdb9c0e7a1773e08def2'
oldsha='79efcee558412e1c92a684cee348bb6398df9d7e0e37d3e7e921765a72971885'
def digest(p): return hashlib.sha256(p.read_bytes()).hexdigest()
def static(path,sha,code,version,cert):
 assert path.is_file() and not path.is_symlink() and digest(path)==sha
 out=subprocess.check_output([str(bt/'apksigner'),'verify','--print-certs',str(path)],text=True)
 assert re.findall(r'^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]+)$',out,re.M)==[cert]
 badging=subprocess.check_output([str(bt/'aapt2'),'dump','badging',str(path)],text=True)
 assert any(x.startswith(f"package: name='{pkg}' versionCode='{code}' versionName='{version}'") for x in badging.splitlines())
 subprocess.run([str(bt/'zipalign'),'-c','4',str(path)],check=True)
def wait_candidate():
 for _ in range(600):
  f=root/'candidate-ready.json'
  if f.is_file() and not f.is_symlink():
   data=json.loads(f.read_text())
   assert data['source_sha']=='0f620203fc32a22b4a34068edabd5a76ab8afb61'
   p=root/'next.apk'
   assert p.stat().st_size==data['size']
   static(p,data['sha256'],100,'0.2.98',newcert)
   return p,data
  time.sleep(2)
 raise RuntimeError('verified candidate never arrived')
def terminate(p,group=False):
 if p is None or p.poll() is not None:return
 if group:os.killpg(p.pid,signal.SIGTERM)
 else:p.terminate()
 try:p.wait(timeout=15)
 except subprocess.TimeoutExpired:
  if group:os.killpg(p.pid,signal.SIGKILL)
  else:p.kill()
  p.wait(timeout=10)
def check_port(port):
 for fam,addr in [(socket.AF_INET,('127.0.0.1',port)),(socket.AF_INET6,('::1',port))]:
  with socket.socket(fam,socket.SOCK_STREAM) as s:
   if fam==socket.AF_INET6:s.setsockopt(socket.IPPROTO_IPV6,socket.IPV6_V6ONLY,1)
   s.bind(addr)
class Guest:
 def __init__(self,role,console):
  self.role=role; self.console=console; self.serial=f'emulator-{console}'
  self.nonce='hiko-co95-'+secrets.token_hex(12)
  self.d=root/(role+'-'+self.nonce[-12:]); self.d.mkdir(mode=0o700)
  self.env={k:v for k,v in os.environ.items() if k not in ('ADB_SERVER_SOCKET','ANDROID_ADB_SERVER_ADDRESS','ANDROID_ADB_SERVER_PORT','ANDROID_SERIAL')}
  self.env.update(HOME=str(self.d/'home'),ANDROID_AVD_HOME=str(self.d/'avd'),ANDROID_HOME=str(sdk),ANDROID_SDK_ROOT=str(sdk))
  Path(self.env['HOME']).mkdir(); avd=Path(self.env['ANDROID_AVD_HOME']); avd.mkdir()
  name='hiko_'+role; avpath=avd/(name+'.avd');avpath.mkdir()
  (avd/(name+'.ini')).write_text(f'avd.ini.encoding=UTF-8\npath={avpath}\ntarget=android-29\n')
  (avpath/'config.ini').write_text(f'''AvdId={name}
abi.type=x86_64
disk.dataPartition.size=1610612736
hw.accelerometer=yes
hw.camera.back=emulated
hw.camera.front=none
hw.cpu.arch=x86_64
hw.cpu.ncore=4
hw.gpu.enabled=yes
hw.keyboard=yes
hw.lcd.density=160
hw.lcd.height=780
hw.lcd.width=360
hw.mainKeys=no
hw.ramSize=3072
image.sysdir.1=system-images/android-29/default/x86_64/
tag.id=default
tag.display=Default
''')
  data=avpath/'userdata-qemu.img'
  with data.open('wb') as f:f.truncate(1536*1024*1024)
  subprocess.run([str(sdk/'emulator/bin64/mkfs.ext4'),'-F','-q','-L','userdata',str(data)],check=True)
  self.server=None;self.emulator=None
  self.logs=[open(self.d/'adb.log','wb'),open(self.d/'emu.log','wb')]
  self.sock=socket.socket(socket.AF_INET,socket.SOCK_STREAM);self.sock.bind(('127.0.0.1',0));self.sock.listen(16)
  self.port=self.sock.getsockname()[1];self.inode=os.fstat(self.sock.fileno()).st_ino;fd=self.sock.fileno()
  self.server=subprocess.Popen([str(adb),'-L',f'acceptfd:{fd}','nodaemon','server'],env=self.env,pass_fds=(fd,),stdout=self.logs[0],stderr=self.logs[0])
  self.sock.close()
  try:
   end=time.monotonic()+10
   while True:
    try:self.guard();break
    except (OSError,AssertionError):
     if time.monotonic()>end or self.server.poll() is not None:raise
     time.sleep(.2)
   check_port(console);check_port(console+1)
   self.env['ANDROID_ADB_SERVER_PORT']=str(self.port)
   self.env['ADB_SERVER_SOCKET']=f'tcp:127.0.0.1:{self.port}'
   self.emulator=subprocess.Popen([str(emu),'@'+name,'-port',str(console),'-no-window','-no-audio','-no-boot-anim','-gpu','swiftshader_indirect','-no-snapshot','-no-metrics','-accel','on','-camera-back','emulated','-camera-front','none','-prop','qemu.hikoqa='+self.nonce],env=self.env,start_new_session=True,stdout=self.logs[1],stderr=self.logs[1])
   print(role,'owned server',self.port,'emulator PID',self.emulator.pid,'nonce',self.nonce,flush=True)
  except BaseException:self.close();raise
 def guard(self):
  assert self.server is not None and self.server.poll() is None
  fdroot=Path('/proc')/str(self.server.pid)/'fd'
  assert any(os.readlink(x)==f'socket:[{self.inode}]' for x in fdroot.iterdir() if x.exists() or x.is_symlink())
  with socket.create_connection(('127.0.0.1',self.port),timeout=2) as c:
   c.sendall(b'000chost:version')
   def read(n):
    out=b''
    while len(out)<n:
     more=c.recv(n-len(out)); assert more;out+=more
    return out
   assert read(4)==b'OKAY';count=int(read(4),16);assert count==4 and read(count)==b'0029'
  assert self.server.poll() is None
 def a(self,*args,timeout=90,check=True):
  self.guard();assert self.emulator is not None and self.emulator.poll() is None
  p=subprocess.run([str(adb),'-H','127.0.0.1','-P',str(self.port),'-s',self.serial,*map(str,args)],env=self.env,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=timeout,check=False)
  self.guard()
  if check and p.returncode:
   raise RuntimeError('ADB command failed '+str(args[:3])+' '+(p.stdout+p.stderr).decode(errors='replace')[-500:])
  return p
 def shell(self,*args,timeout=90):return self.a('shell','-T',*args,timeout=timeout).stdout.decode(errors='replace').replace('\r','')
 def prove(self):
  values=self.shell('getprop qemu.hikoqa; getprop ro.kernel.qemu; getprop ro.build.version.sdk; getprop ro.build.type; getprop sys.boot_completed',timeout=10).splitlines()
  assert values==[self.nonce,'1','29','userdebug','1'],values
 def boot(self):
  deadline=time.monotonic()+520;counts=Counter()
  while time.monotonic()<deadline:
   assert self.emulator.poll() is None,'emulator exited'
   try:
    p=self.a('shell','-T','getprop','sys.boot_completed',timeout=min(5,deadline-time.monotonic()),check=False)
    if p.returncode==0 and p.stdout.rstrip(b'\r\n')==b'1' and time.monotonic()<deadline:break
    counts['transport' if p.returncode else 'not-ready']+=1
   except subprocess.TimeoutExpired:counts['timeout']+=1
   remaining=deadline-time.monotonic()
   if remaining>0:time.sleep(min(2,remaining))
  else:raise RuntimeError(f'boot deadline {counts}')
  self.prove();print(self.role,'boot PASS',dict(counts),flush=True)
  time.sleep(25)
  stable=None; consecutive=0;deadline=time.monotonic()+95
  while time.monotonic()<deadline:
   self.prove()
   p=self.shell('pidof system_server; service check package; cmd package list packages --user 0',timeout=15).splitlines()
   if len(p)>3 and p[0].isdigit() and p[1]=='Service package: found' and p.count('package:android')==1 and 'package:'+pkg not in p:
    consecutive=consecutive+1 if p[0]==stable else 1;stable=p[0]
    if consecutive>=3:break
   else:stable=None;consecutive=0
   time.sleep(5)
  else:raise RuntimeError('package service not stable')
  self.prove()
  self.shell('input keyevent KEYCODE_WAKEUP')
  self.shell('wm dismiss-keyguard')
  self.shell('settings put system accelerometer_rotation 0')
  self.shell('settings put system user_rotation 0')
  for k in ('window_animation_scale','transition_animation_scale','animator_duration_scale'):self.shell('settings','put','global',k,'0')
  print(self.role,'stable package service PASS',flush=True)
 def install(self,path):
  self.prove();p=self.a('install','--no-streaming',str(path),timeout=180)
  assert b'Success' in p.stdout+p.stderr
 def identity(self,path,code,label):
  self.prove();paths=self.shell('pm','path',pkg).splitlines();assert len(paths)==1
  apkpath=paths[0].removeprefix('package:');assert apkpath.startswith('/data/app/') and apkpath.endswith('/base.apk')
  dest=self.d/(label+'.apk');self.a('pull',apkpath,str(dest),timeout=120)
  assert digest(dest)==digest(path)
  meta=self.shell('dumpsys','package',pkg); (self.d/(label+'-package.txt')).write_text(meta)
  assert re.search(rf'\bversionCode={code}\s',meta)
  install=re.findall(r'^\s*firstInstallTime=(.+)$',meta,re.M);uid=re.findall(r'^\s*userId=(\d+)\s*$',meta,re.M)
  assert len(install)==len(uid)==1
  return install[0],uid[0]
 def launch(self,clear=True):
  self.prove()
  if clear:self.a('logcat','-b','crash','-c')
  report=self.shell('am','start','-W','-n',pkg+'/dev.kotoba.launcher.MainActivity',timeout=120)
  assert 'Status: ok' in report,report
  for _ in range(25):
   win=self.shell('dumpsys','window','windows')
   (self.d/'window.txt').write_text(win)
   if pkg+'/dev.kotoba.launcher.MainActivity' in win and 'mHasSurface=true' in win and 'mDrawState=HAS_DRAWN' in win:break
   time.sleep(2)
  else:raise RuntimeError('no drawn application')
  self.crash('launch')
 def crash(self,label):
  self.prove();p=self.a('logcat','-b','crash','-d',timeout=30)
  report=p.stdout.decode(errors='replace');(self.d/(label+'-crash.txt')).write_text(report)
  assert 'FATAL EXCEPTION' not in report,report[-1000:]
 def state(self,action):
  self.prove();self.guard()
  result=subprocess.run([sys.executable,str(root/'frozen/native/signed-state.py'),action,self.serial,self.nonce,str(adb),str(self.port)],env=self.env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=180)
  (self.d/('state-'+action+'-'+str(time.monotonic_ns())+'.txt')).write_bytes(result.stdout)
  self.prove();assert result.returncode==0,result.stdout.decode(errors='replace')[-1000:]
  print(result.stdout.decode().strip(),flush=True)
 def instrument(self,probe,marker,mode=None):
  self.prove();self.a('logcat','-b','crash','-c')
  args=['shell','am','instrument','-w','-r']+(['-e','mode',mode] if mode else [])+['hiko.qa/dev.kotoba.qa.'+probe]
  p=self.a(*args,timeout=240,check=False)
  out=(p.stdout+p.stderr).decode(errors='replace');(self.d/(probe+('-'+mode if mode else '')+'.log')).write_text(out)
  self.crash(probe+('-'+mode if mode else ''))
  assert p.returncode==0 and out.count('INSTRUMENTATION_RESULT: '+marker)==1 and re.findall(r'^INSTRUMENTATION_CODE: (-?\d+)\s*$',out,re.M)==['-1'],out[-2000:]
  print(self.role,marker,flush=True)
 def close(self):
  terminate(self.emulator,True);terminate(self.server)
  for l in self.logs:l.close()
  print(self.role,'owned child processes stopped',flush=True)
def run():
 nextapk,meta=wait_candidate()
 clean=Guest('clean-reset-install',5582)
 try:
  clean.boot();clean.install(nextapk);before=clean.identity(nextapk,100,'new-installed')
  clean.install(root/'fixture.apk')
  time.sleep(30);clean.prove()
  clean.instrument('FreshReset98Probe','onboardReset=PASS City Reading Permissions Continue','onboard')
  clean.prove();clean.shell('am','force-stop',pkg)
  clean.instrument('FreshReset98Probe','freshReset=PASS persisted clean setup InitialNotesSuppressed','fresh-state')
  clean.prove();clean.shell('am','force-stop',pkg)
  clean.instrument('FreshReset98Probe','resetNotes=PASS synthetic previous marker ResetDisclosure Dismiss Marker','notes')
  clean.prove();clean.shell('am','force-stop',pkg)
  clean.instrument('SettingsA11y98Probe','a11y98=PASS Settings accessibility labels, headings, Back and Examine')
  clean.prove();clean.shell('am','force-stop',pkg)
  clean.instrument('FreshReset98Probe','coldReset=PASS persisted setup NotesNotRepeated','cold')
  after=clean.identity(nextapk,100,'new-after');assert before==after
  clean.crash('final')
  (root/'reset-native-pass.json').write_text(json.dumps({'candidate':meta,'nonce':clean.nonce,'status':'pass','fresh':True,'initial_notes_suppressed':True,'synthetic_update_notes':True,'settings':True,'cold_marker':True,'cert':newcert}))
  print('CLEAN RESET INSTALL, ONBOARDING, SYNTHETIC UPDATE NOTES, SETTINGS, COLD MARKER PASS',flush=True)
 finally:clean.close()
if __name__=='__main__':run()
