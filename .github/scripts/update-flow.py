"""Exercise actual release UI and encrypted history only on a fresh CI emulator."""
import os
from pathlib import Path
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


PACKAGE = "org.aloeil.app"
api, work = sys.argv[1:]


def adb(*args):
    return subprocess.check_output(
        ["adb", "-s", "emulator-5580", *args], text=True, timeout=90
    ).strip()


def shell(*args):
    return adb("shell", *args)


def verify_device():
    if (os.environ.get("GITHUB_ACTIONS") != "true" or
            os.environ.get("RUNNER_ENVIRONMENT") != "github-hosted" or
            api not in {"26", "35"} or
            "1" not in {shell("getprop", "ro.kernel.qemu"), shell("getprop", "ro.boot.qemu")} or
            shell("getprop", "ro.build.version.sdk") != api or
            adb("emu", "avd", "name").splitlines()[0] != "aloeil" + api):
        raise SystemExit("A fresh hosted test emulator is required")


def open_app():
    shell("am", "force-stop", PACKAGE)
    shell("am", "start", "-W", "-n", PACKAGE + "/.MainActivity")


def install(name, code):
    verify_device()
    print(f"API {api} installing {name}", flush=True)
    result = adb("install", "-r", str(Path(work) / (name + "-test.apk")))
    if "Success" not in result or not re.search(
            rf"\bversionCode={code}\b", shell("dumpsys", "package", PACKAGE)):
        raise SystemExit(f"Unexpected install result for {name}")
    open_app()


def find(label, tap=False):
    print(f"API {api} checking {label!r}", flush=True)
    # A heading and a button can have the same text. Prefer the actionable node.
    for attempt in range(9):
        path = "/sdcard/aloeil-ui.xml"
        result = shell("uiautomator", "dump", path)
        if "dumped to" not in result.lower():
            time.sleep(1)
            continue
        tree = ET.fromstring(adb("exec-out", "cat", path))
        matches = [n for n in tree.iter("node")
                   if n.get("package") == PACKAGE and n.get("enabled") == "true"
                   and label in (n.get("text"), n.get("content-desc"))]
        if matches:
            if tap:
                target = next((n for n in matches if n.get("clickable") == "true"), matches[-1])
                x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", target.get("bounds")))
                shell("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            return
        if attempt in (3, 6):
            shell("input", "swipe", "540", "1820", "540", "700", "350")
        time.sleep(0.6)
    raise SystemExit(f"API {api} could not reach {label!r}")


def add(eye, state):
    for label in ("Start a sitting", eye, "Continue", state, "Continue", "Save reading"):
        find(label, tap=True)
    find("Saved on this phone")
    find("Finish sitting", tap=True)
    find("Finish", tap=True)
    find("Sitting finished")


def history(*labels):
    find("Reading history", tap=True)
    for label in labels:
        find(label)


verify_device()
if shell("pm", "list", "packages", PACKAGE):
    raise SystemExit("Refusing to touch an existing installation")
shell("input", "keyevent", "82")
shell("wm", "size", "1080x2400")
shell("wm", "density", "260")
for scale in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    shell("settings", "put", "global", scale, "0")

first = "Left eye: Below device range"
second = "Right eye: Above device range"
install("baseline", 1)
add("Left eye", "Below device range")
history(first)
install("candidate", 3)
history(first)
open_app()
add("Right eye", "Above device range")
open_app()
history(first, second)
install("fallback", 4)
history(first, second)
print(f"API {api} passed synthetic save, in-place update, restart and old-code readback")
