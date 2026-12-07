#!/usr/bin/env python3
"""Reproduce the 'tap song -> app closes' crash on a booted emulator.

Flow: push a test WAV into MediaStore, launch the app, navigate to Library,
tap the first track, then check whether the process died and capture logcat.

Exit code 0 = app survived, 1 = app crashed (or the test could not run).
Writes ci-logs/repro-result.txt and ci-logs/repro-logcat.txt.
"""
import math
import os
import re
import struct
import subprocess
import sys
import time
import wave

PKG = "com.aistudio.studioroomdsp.qvxkmp"
LOGDIR = "ci-logs"
APK = sys.argv[1] if len(sys.argv) > 1 else "app/build/outputs/apk/release/app-release.apk"
PHONE_FILE = "/sdcard/Music/studio_tone_test.wav"
FILE_URL = "file:///sdcard/Music/studio_tone_test.wav"
TITLE_NEEDLE = "studio_tone_test"

os.makedirs(LOGDIR, exist_ok=True)
steps_log = []


def log(msg):
    print(msg, flush=True)
    steps_log.append(msg)


def run(args, timeout=90):
    try:
        p = subprocess.run(args, capture_output=True, text=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        log(f"$ {' '.join(args)} -> TIMEOUT")
        return 124, "", "timeout"
    log(f"$ {' '.join(args)} -> rc={p.returncode}")
    if p.stdout.strip():
        log("  stdout: " + p.stdout.strip()[-400:])
    if p.stderr.strip():
        log("  stderr: " + p.stderr.strip()[-400:])
    return p.returncode, p.stdout, p.stderr


def adb(*args, timeout=90):
    return run(["adb", *args], timeout=timeout)


def adb_out(*args, timeout=90):
    rc, out, _ = run(["adb", *args], timeout=timeout)
    return out if rc == 0 else ""


def wait_boot(timeout=180):
    adb("wait-for-device", timeout=timeout)
    deadline = time.time() + timeout
    while time.time() < deadline:
        rc, out, _ = run(["adb", "shell", "getprop", "sys.boot_completed"], timeout=30)
        if out.strip() == "1":
            return True
        time.sleep(2)
    return False


def make_wav(path, seconds=3, rate=44100):
    n = rate * seconds
    with wave.open(path, "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(rate)
        frames = bytearray()
        for i in range(n):
            v = int(12000 * math.sin(2 * math.pi * 440 * i / rate))
            frames += struct.pack("<hh", v, v)
        w.writeframes(bytes(frames))


def media_store_has_tone():
    out = adb_out("shell", "content", "query", "--uri",
                  "content://media/external/audio/media", "--projection", "title")
    return TITLE_NEEDLE in out


def ensure_tone_in_mediastore():
    make_wav("/tmp/studio_tone_test.wav")
    adb("push", "/tmp/studio_tone_test.wav", PHONE_FILE)
    adb("shell", "am", "broadcast", "-a",
        "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", FILE_URL)
    for _ in range(15):
        if media_store_has_tone():
            log("tone found in MediaStore after scan broadcast")
            return True
        time.sleep(2)
    log("scan broadcast did not index the file; rebooting to force a rescan")
    adb("reboot")
    if not wait_boot():
        return False
    for _ in range(30):
        if media_store_has_tone():
            log("tone found in MediaStore after reboot")
            return True
        time.sleep(3)
    return media_store_has_tone()


def ui_dump():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", timeout=40)
    return adb_out("exec-out", "cat", "/sdcard/ui.xml", timeout=40)


def find_bounds(xml, needle):
    needle = needle.lower()
    for tag in ("text", "content-desc"):
        pattern = rf'<node[^>]*?{tag}="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'
        for m in re.finditer(pattern, xml):
            if needle in m.group(1).lower():
                x1, y1, x2, y2 = (int(m.group(i)) for i in range(2, 6))
                if x2 > x1 and y2 > y1:
                    return (x1 + x2) // 2, (y1 + y2) // 2, m.group(1)
    return None


def tap(x, y):
    adb("shell", "input", "tap", str(x), str(y))


def app_is_foreground():
    """True when our activity is the resumed/top activity."""
    out = adb_out("shell", "dumpsys", "activity", "activities")
    m = re.search(r"mResumedActivity: ActivityRecord\{[^}]*\}", out)
    if m:
        return PKG in m.group(0)
    m = re.search(r"topResumedActivity=ActivityRecord\{[^}]*\}", out)
    if m:
        return PKG in m.group(0)
    # Fallback: any window record for our package in the window dump.
    out = adb_out("shell", "dumpsys", "window", "windows")
    return f"u0 {PKG}/" in out


def main():
    result = {"status": "FAILED", "detail": ""}

    if not wait_boot():
        result["detail"] = "emulator did not boot"
        return finish(result)

    # Install the APK under test (release build from the Build APK step).
    rc, out, err = adb("install", "-r", APK, timeout=180)
    if rc != 0 or "Success" not in out:
        result["detail"] = f"adb install failed (rc={rc}): {(out + err)[-500:]}"
        return finish(result)

    # Runtime permissions up-front so no dialog blocks the UI.
    for perm in ("android.permission.READ_MEDIA_AUDIO",
                 "android.permission.POST_NOTIFICATIONS"):
        adb("shell", "pm", "grant", PKG, perm)

    if not ensure_tone_in_mediastore():
        result["detail"] = "test tone never appeared in MediaStore"
        return finish(result)

    adb("logcat", "-c")
    adb("shell", "am", "force-stop", PKG)
    rc, _, _ = adb("shell", "monkey", "-p", PKG, "-c",
                   "android.intent.category.LAUNCHER", "1")
    if rc != 0:
        # Fallback: resolve the launcher component explicitly.
        brief = adb_out("shell", "cmd", "package", "resolve-activity", "--brief", PKG)
        lines = [l.strip() for l in brief.splitlines() if l.strip()]
        comp = next((l for l in reversed(lines) if "/" in l), "")
        if comp:
            log(f"monkey failed; starting {comp} via am start")
            rc, _, _ = adb("shell", "am", "start", "-n", comp)
    if rc != 0:
        result["detail"] = "failed to launch app"
        return finish(result)

    # Wait until the app is foreground.
    launched = False
    for _ in range(20):
        time.sleep(1)
        if app_is_foreground():
            launched = True
            break
    if not launched:
        result["detail"] = "app never came to foreground"
        return finish(result)
    time.sleep(2.0)

    # Navigate to the Library tab.
    xml = ui_dump()
    hit = find_bounds(xml, "Library")
    if not hit:
        result["detail"] = "could not find Library tab in UI dump"
        return finish(result, xml)
    tap(hit[0], hit[1])
    log(f"tapped Library tab ({hit[0]},{hit[1]}) label={hit[2]!r}")
    time.sleep(1.5)

    # Tap the first track row (the library scan is async; retry a few times).
    hit, xml = None, ""
    for attempt in range(10):
        xml = ui_dump()
        hit = find_bounds(xml, TITLE_NEEDLE) or find_bounds(xml, "studio")
        if hit:
            break
        time.sleep(2)
    if not hit:
        result["detail"] = "could not find the test track in Library"
        return finish(result, xml)
    tap(hit[0], hit[1])
    log(f"tapped track ({hit[0]},{hit[1]}) label={hit[2]!r}")

    # Give playback time to start (prepare -> audio thread -> crash window).
    time.sleep(6)

    rc, pid_out, _ = run(["adb", "shell", "pidof", PKG], timeout=30)
    alive = rc == 0 and pid_out.strip()

    # Capture diagnostics regardless.
    crash_buf = adb_out("logcat", "-d", "-b", "crash", timeout=60)
    main_buf = adb_out("logcat", "-d", timeout=120)
    with open(os.path.join(LOGDIR, "repro-logcat.txt"), "w") as f:
        f.write("=== logcat -b crash ===\n")
        f.write(crash_buf)
        f.write("\n=== logcat (full, tail) ===\n")
        f.write(main_buf[-200000:])
    session = adb_out("shell", "dumpsys", "media_session")
    with open(os.path.join(LOGDIR, "repro-session.txt"), "w") as f:
        f.write(session)

    fatal = "FATAL EXCEPTION" in crash_buf or "FATAL EXCEPTION" in main_buf

    if alive and not fatal:
        result["status"] = "SURVIVED"
        result["detail"] = "app process still alive after tapping the song"
        # Bonus signal: is anything actually playing?
        if "state=PlaybackState {state=3" in session or "state=3" in session:
            result["detail"] += "; media session reports playback state=3 (PLAYING)"
    else:
        result["status"] = "CRASHED"
        result["detail"] = (f"process alive={bool(alive)} fatal_exception={fatal}")
        # Extract the stack trace for quick reading: FATAL EXCEPTION block
        # runs until the first line that is not a timestamped logcat line.
        m = re.search(r"FATAL EXCEPTION.*?(?=\n\d\d-\d\d |\Z)", crash_buf, re.S)
        if not m:
            m = re.search(r"FATAL EXCEPTION.*?(?=\n\S|\Z)", crash_buf, re.S)
        if m:
            with open(os.path.join(LOGDIR, "repro-stacktrace.txt"), "w") as f:
                f.write(m.group(0)[:20000])

    return finish(result, xml if 'xml' in dir() else "")


def finish(result, xml=""):
    if xml:
        try:
            with open(os.path.join(LOGDIR, "repro-uidump.txt"), "w") as f:
                f.write(xml)
        except Exception:
            pass
    with open(os.path.join(LOGDIR, "repro-result.txt"), "w") as f:
        f.write(f"STATUS: {result['status']}\nDETAIL: {result['detail']}\n\n")
        f.write("\n".join(steps_log))
    log(f"RESULT: {result['status']} - {result['detail']}")
    return 0 if result["status"] == "SURVIVED" else 1


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:  # keep logs flowing even on script bugs
        import traceback
        with open(os.path.join(LOGDIR, "repro-result.txt"), "w") as f:
            f.write(f"STATUS: FAILED\nDETAIL: script exception\n{traceback.format_exc()}\n")
            f.write("\n".join(steps_log))
        traceback.print_exc()
        sys.exit(1)
