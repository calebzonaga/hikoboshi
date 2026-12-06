import base64, hashlib, json, urllib.request
from pathlib import Path
repo='https://api.github.com/repos/calebzonaga/hikoboshi'
out=Path('qa-evidence');out.mkdir(exist_ok=True)
def get(url):
 req=urllib.request.Request(url,headers={'User-Agent':'Hikoboshi-release-qa','Accept':'application/vnd.github+json'})
 with urllib.request.urlopen(req,timeout=60) as f:return f.read()
csha='965ba6353a3055b801986b46628ef7c88042554bd3213193437cfc6daa50b2cf'
oldsha='b7ffb7559220d77624275ddf7015efa80cb1074feee07b4560b928973dccc912'
parts=['09cfa43c5f69cec75da7e223ac09852fe68c5300','cbdf8d3a891d033b89ad7b55ddfb397ccd6a6882','ea068dc817d0cbefb7fdd2675e0b1543748ddc01','02103a6ab512d802a5ed561df7ba5ee69c41ce46']
b=b''
for oid in parts:
 d=json.loads(get(repo+'/git/blobs/'+oid));p=base64.b64decode(''.join(d['content'].split()),validate=True)
 assert len(p)==d['size'] and hashlib.sha1(f'blob {len(p)}\0'.encode()+p).hexdigest()==oid
 b+=p
assert len(b)==24693858 and hashlib.sha256(b).hexdigest()==csha
(out/'candidate.apk').write_bytes(b)
o=get('https://github.com/calebzonaga/hikoboshi/releases/download/v0.2.32/Hikoboshi-0.2.32-standalone.apk')
assert len(o)==24607675 and hashlib.sha256(o).hexdigest()==oldsha
(out/'baseline.apk').write_bytes(o)
print('Verified both exact signed APK digests.')
