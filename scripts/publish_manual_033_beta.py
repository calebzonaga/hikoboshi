"""Publish only the explicit v0.2.33 manual GitHub prerelease, never as latest."""
import json, os, subprocess, tempfile
from pathlib import Path
from hashlib import sha256
from publish_github_release import restore, verify

repo="calebzonaga/hikoboshi"
tag="v0.2.33-beta.1"
official="v0.2.32"
req={"commit":"453d2c0013becc703a732919c5817a217307e68b","apk_sha256":"965ba6353a3055b801986b46628ef7c88042554bd3213193437cfc6daa50b2cf","apk_size":24693858,"version_code":35,"chunks":["09cfa43c5f69cec75da7e223ac09852fe68c5300","cbdf8d3a891d033b89ad7b55ddfb397ccd6a6882","ea068dc817d0cbefb7fdd2675e0b1543748ddc01","02103a6ab512d802a5ed561df7ba5ee69c41ce46"]}
def gh(*args):
    return subprocess.check_output(["gh",*args],text=True).strip()
assert os.environ["GITHUB_REPOSITORY"]==repo
assert os.environ["GITHUB_REF"]=="refs/heads/qa/manual-0.2.33-beta-publish"
subprocess.run(["git","merge-base","--is-ancestor",req["commit"],"HEAD"],check=True)
assert gh("api",f"repos/{repo}/releases/latest","--jq",".tag_name")==official, "Stable feed changed"
assert subprocess.run(["gh","release","view",tag,"--repo",repo],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL).returncode!=0
with tempfile.TemporaryDirectory() as tmp:
    d=Path(tmp)
    apk=d/"Hikoboshi-0.2.33-standalone.apk"
    restore(apk,req)
    original=verify(apk,"v0.2.33",req)
    sha=d/"SHA256SUMS"
    sha.write_text(req["apk_sha256"]+"  "+apk.name+"\n",encoding="utf-8")
    notes=d/"notes.md"
    notes.write_text("**Manual beta. Not offered by the in-app updater.** The signed upgrade from 0.2.32 passed; full Now Playing playback verification is still in progress. Now Playing (Beta) is off by default.\n\n"+original+"\n",encoding="utf-8")
    gh("release","create",tag,"--repo",repo,"--target",req["commit"],"--draft","--prerelease","--latest=false","--title","Hikoboshi 0.2.33 Beta (manual download)","--notes-file",str(notes))
    gh("release","upload",tag,str(apk),str(sha),"--repo",repo)
    got=d/"verification";got.mkdir()
    gh("release","download",tag,"--repo",repo,"--dir",str(got))
    assert sha256((got/apk.name).read_bytes()).hexdigest()==req["apk_sha256"]
    assert (got/sha.name).read_bytes()==sha.read_bytes()
    before=json.loads(gh("release","view",tag,"--repo",repo,"--json","isDraft,isPrerelease"))
    assert before=={"isDraft":True,"isPrerelease":True}
    print(gh("release","edit",tag,"--repo",repo,"--draft=false","--prerelease","--latest=false"))
    after=json.loads(gh("release","view",tag,"--repo",repo,"--json","isDraft,isPrerelease,tagName,url"))
    assert not after["isDraft"] and after["isPrerelease"] and after["tagName"]==tag
    assert gh("api",f"repos/{repo}/releases/latest","--jq",".tag_name")==official
    print("Exact signed prerelease verified; stable updater still v0.2.32.",after["url"])
