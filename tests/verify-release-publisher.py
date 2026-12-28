#!/usr/bin/env python3
"""Host-only release-policy and authenticated draft byte verification fixtures."""
import importlib.util
import json
from pathlib import Path
import tempfile
from unittest.mock import patch

source = Path(__file__).resolve().parents[1] / "scripts/publish_github_release.py"
spec = importlib.util.spec_from_file_location("publisher", source)
publisher = importlib.util.module_from_spec(spec)
spec.loader.exec_module(publisher)

assert publisher.LEGACY_CERTIFICATE != publisher.CERTIFICATE
assert publisher.certificate_for("v0.2.97") == publisher.LEGACY_CERTIFICATE
for tag in ("v0.2.98", "v0.2.99", "v0.2.100", "v1.0.0"):
    assert publisher.certificate_for(tag) == publisher.CERTIFICATE
assert "uninstall it first" in publisher.install_guidance("v0.2.98")
assert "deletes its local app data" in publisher.install_guidance("v0.2.98")
assert "0.2.98 or later" in publisher.install_guidance("v0.2.99")
assert "without uninstalling" in publisher.install_guidance("v0.2.97")

with tempfile.TemporaryDirectory() as folder:
    folder=Path(folder)
    a=folder/"Hikoboshi-0.2.98-standalone.apk"
    b=folder/"SHA256SUMS"
    a.write_bytes(b"fixture-apk")
    b.write_bytes(b"fixture-sha")
    assets=[{"name":a.name,"id":1,"size":a.stat().st_size,"state":"uploaded"},
            {"name":b.name,"id":2,"size":b.stat().st_size,"state":"uploaded"}]
    good={"tag_name":"v0.2.98","draft":True,"prerelease":False,"assets":assets}
    content={1:a.read_bytes(),2:b.read_bytes()}
    def run_case(entries, remotes, expect, paginate=False):
        filler=[{"tag_name":f"v0.1.{i}"} for i in range(100)]
        def listing(*args):
            assert args[:2]==("gh","api") and "releases?per_page=100&page=" in args[2]
            page=int(args[2].split("page=")[-1])
            return json.dumps(filler if paginate and page==1 else entries if page==(2 if paginate else 1) else [])
        def blob(args):
            assert args[-2:]==["-H","Accept: application/octet-stream"]
            return remotes[int(args[2].rsplit("/",1)[1])]
        with patch.object(publisher,"run",listing),patch.object(publisher.subprocess,"check_output",blob):
            try: publisher.verify_draft("v0.2.98",a,b)
            except ValueError: assert not expect
            else: assert expect
    run_case([good],content,True)
    run_case([good],content,True,True)
    run_case([good],{**content,1:b"X"*len(content[1])},False)
    run_case([good],{**content,2:b"X"*len(content[2])},False)
    for wrong in ({**good,"draft":False},{**good,"prerelease":True},{**good,"tag_name":"v0.2.97"},
                  {**good,"assets":[assets[0]]},{**good,"assets":[assets[0],assets[0]]},
                  {**good,"assets":[assets[0],{**assets[1],"id":1}]},
                  {**good,"assets":[assets[0],{**assets[1],"state":"new"}]},
                  {**good,"assets":[assets[0],{**assets[1],"size":999}]},
                  {**good,"assets":[assets[0],assets[1],{**assets[0],"id":3}]}):
        run_case([wrong],content,False)
    run_case([good,good],content,False)
    run_case([],content,False)
print("Publisher reset lineage, install guidance, pagination and exact draft asset byte gates passed.")
