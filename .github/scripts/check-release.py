"""Check the packaged manifest and bind the unsigned APK to the CI checkout."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET


def output(*args):
    return subprocess.check_output(args, text=True).strip()


def require(condition, message):
    if not condition:
        raise SystemExit(message)


apk = Path("candidate/app-release-unsigned.apk")
tools = Path(os.environ["ANDROID_HOME"]) / "build-tools/35.0.0"
subprocess.run([tools / "zipalign", "-c", "-P", "16", "4", apk], check=True)
xml = output("apkanalyzer", "manifest", "print", apk)
manifest = ET.fromstring(xml)
a = "{http://schemas.android.com/apk/res/android}"
app = manifest.find("application")
sdk = manifest.find("uses-sdk")
require(manifest.get("package") == "org.aloeil.app", "Wrong package")
require(manifest.get(a + "versionCode") == "2" and
        manifest.get(a + "versionName") == "0.1.1", "Wrong update version")
require(sdk.get(a + "minSdkVersion") == "26" and
        sdk.get(a + "targetSdkVersion") == "35", "Unexpected SDK range")
require(app.get(a + "allowBackup") == "false", "Backup must be disabled")
for flag in ("debuggable", "testOnly"):
    require(app.get(a + flag, "false") == "false", "Unexpected " + flag)
require(manifest.find("instrumentation") is None, "Unexpected instrumentation")
permissions = {e.get(a + "name") for e in manifest if e.tag.startswith("uses-permission")}
require(permissions <= {"android.permission.RECEIVE_BOOT_COMPLETED",
                        "org.aloeil.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"},
        "Unexpected release permission")
providers = app.findall("provider")
require(all(p.get(a + "exported") == "false" for p in providers), "Exported provider")
require(any(p.get(a + "name") == "org.aloeil.app.AloeilFileProvider" and
            p.get(a + "authorities") == "org.aloeil.app.fileprovider" and
            p.get(a + "grantUriPermissions") == "true" for p in providers),
        "Missing private file provider")
require("SyntheticCsvProvider" not in xml, "Test provider in release")
require(any(s.get(a + "name") == "org.aloeil.app.CsvShareCleanupJobService" and
            s.get(a + "permission") == "android.permission.BIND_JOB_SERVICE"
            for s in app.findall("service")), "Missing job service protection")

checkout = output("git", "rev-parse", "HEAD")
require(checkout == os.environ["GITHUB_SHA"], "Unexpected checkout")
digest = hashlib.sha256(apk.read_bytes()).hexdigest()
apk.with_suffix(".apk.sha256").write_text(f"{digest}  {apk.name}\n")
apk.with_name("manifest.xml").write_text(xml + "\n")
pr = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text()).get("pull_request")
record = {
    "checkout": checkout,
    "tree": output("git", "rev-parse", "HEAD^{tree}"),
    "head": pr["head"]["sha"] if pr else checkout,
    "base": pr["base"]["sha"] if pr else None,
    "run": os.environ["GITHUB_RUN_ID"],
    "attempt": os.environ["GITHUB_RUN_ATTEMPT"],
    "sha256": digest,
}
apk.with_name("provenance.json").write_text(json.dumps(record, indent=2) + "\n")
print(f"Verified unsigned release manifest and alignment, APK SHA-256 {digest}")
