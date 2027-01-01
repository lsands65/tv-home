"""One emulated TV, reached over adb: what a person with the remote could do and see, and a stand-in for GitHub."""

import base64
import http.server
import os
import re
import struct
import subprocess
import threading
import time
import xml.etree.ElementTree as ET
import zlib
from pathlib import Path

PACKAGE = "dev.lsands.tvhome"
HOME = f"{PACKAGE}/.HomeActivity"
ANDROID = Path(os.environ["ANDROID_HOME"])
ADB = str(ANDROID / "platform-tools" / "adb")
PORT = 8787

# Paintings of one color each: a jpeg of 1920x1200, packed.
PINK = zlib.decompress(base64.b64decode(
    "eNrtzj1Lw1AUxvFzTIoODr0SmyEliFK4kMVZEKFCQaFFh04l6KAIHQri4mYddO5oFxeDCEFwcRGHDoL4DXxZ/CbX1M06CY7/39keHs457tV9Sn"
    "mzsdEQVREtRtyHrEs0F4SBicJKGFejBVtPbK1mt1dWl+u77f29nXba6R4PT7uHg6NOenZ/Pri8ym/zg/7jy8P18/Amz8ZLtBrHdsm2kqSV9dJe"
    "9mduJGbGv5vue7ooU0Y9o+5J5r9f/cEv4qA8mUqRVlQn235p3Da/2+8y62lxxzOyJhel5pYAAAAAAAAAAAAAAAAAAAAAAAAAwL87cW9fhE9Viw"
    "=="
))
GREEN = zlib.decompress(base64.b64decode(
    "eNrtzj1LA1EQheEZb0QFi1xZs8iGRZTAhW2sBREiBLQIWKQKixaKkCIgNpaxUCzTprFxEWEJ2NiIhYUg/gM/mvyT68bOWAmW7zPd4TAz/s2PpL"
    "zT2G6IqogWI/5TtiRaCMLARmEljKvRsqsnrlZzu+sba/X91uHBXittd04HZ53j/kk7Pb+/6F9d58P8qPf4+nDzMrjNs/ESrcaxW3XNJGlm3bSb"
    "/Zl/EjtbupvpGV2RKavGqn+Wxe9XfzBFHJQnUynSiupkuzQ9btvf7Q+ZN1rcMVY25XJuaSQAAAAAAAAAAAAAAAAAAAAAAAAA8O/8+xd2L1Vb"
))


def adb(*args, check=True, timeout=180):
    done = subprocess.run([ADB, *args], capture_output=True, text=True, errors="replace", timeout=timeout)
    if check and done.returncode != 0:
        raise AssertionError(f"adb {' '.join(args)}: {done.stdout}{done.stderr}")
    return done.stdout.strip()


def shell(command, **options):
    return adb("shell", command, **options)


def until(what, look, seconds=30, pause=1.0):
    """Waits for look() to give something, and returns that."""
    end = time.monotonic() + seconds
    while True:
        found = look()
        if found:
            return found
        if time.monotonic() > end:
            raise AssertionError(f"Waited {seconds} s for {what}. On screen: {in_front()}, {labels()[:25]}")
        time.sleep(pause)


def key(*names, pause=0.35):
    for name in names:
        shell(f"input keyevent KEYCODE_{name}")
        time.sleep(pause)


def hold_ok():
    shell("input keyevent --longpress KEYCODE_DPAD_CENTER")
    time.sleep(0.5)


def in_front():
    for line in shell("dumpsys activity activities").splitlines():
        if "ResumedActivity" in line:
            found = re.search(r"(\S+/\S+?)[ }]", line)
            if found:
                return found.group(1)
    return ""


def nodes():
    """Everything visible, as Android describes it to a screen reader."""
    for _ in range(4):
        said = shell("rm -f /sdcard/screen.xml; uiautomator dump /sdcard/screen.xml 2>&1", check=False)
        text = shell("cat /sdcard/screen.xml", check=False)
        if text.startswith("<?xml"):
            return [n for n in ET.fromstring(text).iter("node") if n.get("content-desc") or n.get("text")]
        print("Could not read the screen:", said[:300], flush=True)
        time.sleep(1)
    return []


def screen():
    """The same, as (label, selected)."""
    return [(n.get("content-desc") or n.get("text"), n.get("selected") == "true" and bool(n.get("content-desc"))) for n in nodes()]


def places(label):
    """Where everything with this label is: left, top, right, bottom."""
    return [tuple(map(int, re.findall(r"\d+", n.get("bounds")))) for n in nodes() if label in (n.get("content-desc"), n.get("text"))]


def labels():
    return [label for label, _ in screen()]


def selected():
    """The last one, because the settings lie over the dock, which keeps its own."""
    return next((label for label, on in reversed(screen()) if on), None)


def shows(part):
    return next((label for label in labels() if part in label), None)


def pixels(across=1, down=1):
    """Colors on screen as (red, green, blue), row by row, from evenly spread places. One place is the middle."""
    raw = subprocess.run([ADB, "exec-out", "screencap"], capture_output=True, timeout=60).stdout
    width, height = struct.unpack("<II", raw[:8])
    start = len(raw) - width * height * 4
    places = [(height * (2 * y + 1) // (2 * down) * width + width * (2 * x + 1) // (2 * across)) * 4
              for y in range(down) for x in range(across)]
    return [tuple(raw[start + at:start + at + 3]) for at in places]


def middle():
    """The color in the middle of the screen, as "pink", "green" or "other"."""
    red, green, blue = pixels()[0]
    if red > 120 and blue > 90 and green < 90:
        return "pink"
    return "green" if green > 110 and red < 90 and blue < 100 else "other"


def prepare():
    """The TV as it is after its first setup, with nothing on it that covers Home."""
    shell("settings put global device_provisioned 1")
    shell("settings put secure user_setup_complete 1")
    shell("settings put global hide_error_dialogs 1")
    shell("settings put global stay_on_while_plugged_in 7")
    shell("settings put secure screensaver_enabled 0")


def install(apk, *flags):
    said = adb("install", *flags, str(apk), check=False)
    if "Success" not in said:
        raise AssertionError(f"Could not install {apk}: {said}")


def only_home():
    """Google's launcher keeps the Home button whatever is chosen, so it is switched off, as on the first TV."""
    found = shell("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
    for package in sorted(set(re.findall(r"^\s*([\w.]+)/", found, re.M))):
        # The one in Settings only fills in while the TV starts.
        if package not in (PACKAGE, "com.android.tv.settings"):
            print("Switched off:", package, shell(f"pm disable-user --user 0 {package}", check=False), flush=True)


def allow_updates(allowed):
    shell(f"appops set {PACKAGE} REQUEST_INSTALL_PACKAGES {'allow' if allowed else 'default'}")


def fresh(apk):
    """TV Home as on the day it was put on the TV, the way docs/install-on-another-tv.md does it."""
    # Nobody removes the Home app from under their feet, and the emulator is left without a window by it.
    if shell(f"pm list packages {PACKAGE}"):
        leave()
    adb("uninstall", PACKAGE, check=False)
    install(apk, "-g")
    allow_updates(True)
    shell(f"cmd package set-home-activity {HOME}")
    only_home()
    adb("logcat", "-c", check=False)
    adb("logcat", "-b", "crash", "-c", check=False)
    go_home()


def go_home():
    key("HOME")
    until("TV Home in front", lambda: in_front().startswith(PACKAGE + "/"))


def leave():
    """Opens an app that fills the screen. The TV's own settings do not count: they can be a panel beside Home."""
    for package in ("com.google.android.youtube.tv", "com.android.vending"):
        if shell(f"pm list packages -e {package}"):
            shell(f"monkey -p {package} -c android.intent.category.LEANBACK_LAUNCHER 1", check=False)
            break
    until("another app in front", lambda: in_front() and not in_front().startswith(PACKAGE + "/"))
    # Gone from the screen, or closed by an update already.
    until("Home to be left", lambda: "mStopped=false" not in shell(f"dumpsys activity {PACKAGE}", check=False))


def version():
    return int(re.search(r"versionCode=(\d+)", shell(f"dumpsys package {PACKAGE}")).group(1))


def version_of(apk):
    tools = sorted((ANDROID / "build-tools").iterdir(), key=lambda p: [int(n) for n in re.findall(r"\d+", p.name)])[-1]
    said = subprocess.run([str(tools / "aapt2"), "dump", "badging", str(apk)], capture_output=True, text=True, check=True).stdout
    return int(re.search(r"versionCode='(\d+)'", said).group(1))


def crashes():
    return [line for line in adb("logcat", "-d", "-b", "crash", check=False).splitlines() if PACKAGE in line]


def dock_to(name):
    """Selects a tile of the dock with the remote."""
    until("the dock", lambda: selected() and shows("More apps"))
    for _ in range(12):
        if selected() == name:
            return
        key("DPAD_RIGHT")
    raise AssertionError(f"{name} is not on the dock: {labels()}")


def open_settings():
    go_home()
    dock_to("Settings")
    key("DPAD_CENTER")
    until("the settings", lambda: shows("Dock apps"))


def row(name):
    """Selects a line of the open settings page and returns all of it, value included."""
    key(*["DPAD_UP"] * 12, pause=0.05)
    for _ in range(14):
        now = selected()
        if now and now.startswith(name):
            return now
        key("DPAD_DOWN")
    raise AssertionError(f"There is no line {name}: {labels()}")


def open_updates():
    open_settings()
    row("Updates")
    key("DPAD_CENTER")
    until("the updates page", lambda: shows("Versions"))


def kept_on():
    """Whether an app on screen keeps the TV from going to sleep."""
    return "SCREEN_BRIGHT_WAKE_LOCK" in shell("dumpsys power")


def picture(folder, name):
    """What the TV shows, for people to look at."""
    folder.mkdir(parents=True, exist_ok=True)
    with open(folder / f"{name}.png", "wb") as file:
        subprocess.run([ADB, "exec-out", "screencap", "-p"], stdout=file, timeout=60)


def keep_proof(folder, name):
    """A picture and the log, for a test that failed."""
    picture(folder, name)
    log = adb("logcat", "-d", check=False)
    (folder / f"{name}.log").write_text(log)
    # The part that matters, where it can be read without downloading anything.
    wanted = [line for line in log.splitlines() if re.search(r" (Updater|Paintings|Saver|Scene) *:|E AndroidRuntime|PackageInstaller|ActivityTaskManager: (START|Displayed|Force finishing)|ANR in|lowmemorykiller", line)]
    found = pixels(8, 5)
    print("Colors on screen:", *["  ".join("%02x%02x%02x" % color for color in found[i:i + 8]) for i in range(0, 40, 8)], sep="\n", flush=True)
    focus = shell("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'", check=False).splitlines()
    key("HOME")
    time.sleep(5)
    print(f"--- {name}", *focus, f"After pressing Home once more: {in_front()} {labels()[:4]}", *[line[:250] for line in wanted[-25:]], "---", sep="\n", flush=True)


class Releases:
    """Stands in for GitHub's releases. The test build of TV Home looks here for updates."""

    def __init__(self):
        self.files = {}
        self.asked = []
        outer = self

        class Handler(http.server.BaseHTTPRequestHandler):
            def do_GET(self):
                outer.asked.append(self.path)
                content = outer.files.get(self.path)
                if content is None:
                    self.send_error(404)
                    return
                self.send_response(200)
                self.send_header("Content-Length", str(len(content)))
                self.end_headers()
                try:
                    self.wfile.write(content)
                except OSError:
                    pass  # The TV hung up.

            def log_message(self, *args):
                pass

        self.server = http.server.ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
        threading.Thread(target=self.server.serve_forever, daemon=True).start()

    def clear(self):
        self.files.clear()
        self.asked.clear()

    def put(self, channel, content, code):
        """Publishes on "stable" or "beta"."""
        tag = "beta-latest" if channel == "beta" else f"v{code}"
        listed = "/download/beta-latest/latest.properties" if channel == "beta" else "/latest/download/latest.properties"
        self.files[f"/download/{tag}/home.apk"] = content
        self.files[listed] = f"code={code}\nname=test-{code}\ntag={tag}\nfile=home.apk\n".encode()

    def fetched(self):
        return any(path.endswith(".apk") for path in self.asked)
