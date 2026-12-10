"""Standalone changes the manifest package, but existing Java classes keep their namespace."""
from pathlib import Path
from xml.etree import ElementTree as ET

base = Path(__file__).resolve().parents[1]
root = ET.parse(base / "app/src/main/AndroidManifest.xml").getroot()
a = "{http://schemas.android.com/apk/res/android}"
launch_class = "dev.kotoba.launcher.PocketCamera"
declared = [el for el in root.findall("./application/activity") if el.get(a + "name") == launch_class]
assert len(declared) == 1 and declared[0].get(a + "exported") == "false"
assert (base / "app/src/main/java/dev/kotoba/launcher/PocketCamera.java").is_file()
assert not any((el.get(a + "name") or "").endswith("PocketCamera") and el not in declared
               for el in root.findall("./application/activity"))
print("Pocket Cam resolves to the Java class in the standalone package and is not exported.")
