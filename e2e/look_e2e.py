#!/usr/bin/env python3
"""Tests for the ZOI look, and for installing it over the first version. Emulator only.

  OLD=old-lab.apk python3 e2e/look_e2e.py update     installs OLD, sets it up, then installs this version over it
  SHOTS=folder    python3 e2e/look_e2e.py run [name ...]
"""
import json, os, re, subprocess, sys, time
import zone_e2e as z
from zone_e2e import adb, sh, lab, state, wait, check, arrive, leave, ZONE, ROOT

NEW = f"{ROOT}/app/build/outputs/apk/lab/debug/app-lab-debug.apk"
KEEPS = ["locked", "home", "visible", "fadeOn", "grey", "pending", "fadeStart", "fadeWeek", "usage", "gone", "released", "inside", "hidden", "greyWallpaper"]
def ui():
    sh("uiautomator dump /sdcard/u.xml", ok=False); out = []
    for n in re.findall(r"<node [^>]*>", sh("cat /sdcard/u.xml")):
        a = dict(re.findall(r'([\w-]+)="([^"]*)"', n)); x1, y1, x2, y2 = map(int, re.findall(r"\d+", a["bounds"])); a["at"] = ((x1 + x2) // 2, (y1 + y2) // 2); a["size"] = (x2 - x1, y2 - y1); a["say"] = a["text"] or a["content-desc"]; out.append(a)
    return out
def find(what): return next((n for n in ui() if n["say"].startswith(what)), None)
def see(what, secs=90): return wait(f"“{what}” on screen", lambda: find(what), secs, 1)
def press(n): sh("input tap %d %d" % n["at"])
def shot(n):
    if os.environ.get("SHOTS"): open(f"{os.environ['SHOTS']}/{n}.png", "wb").write(subprocess.run([z.ADB, "exec-out", "screencap", "-p"], capture_output=True).stdout)
def start():
    sh("input keyevent WAKEUP; wm dismiss-keyguard"); sh(f"am start -W -n {ZONE}/.MainActivity"); time.sleep(1)
    b = find("Back")
    if b: press(b); time.sleep(2)  # the last test left another page open
def shut(): sh("input keyevent HOME"); time.sleep(3)
def frames(secs=6):
    """How many times ZOI drew in a few seconds."""
    sh(f"dumpsys gfxinfo {ZONE} reset"); time.sleep(secs); m = re.search(r"Total frames rendered: (\d+)", sh(f"dumpsys gfxinfo {ZONE}")); return int(m[1]) if m else 0
def dark(yes): sh(f"cmd uimode night {'yes' if yes else 'no'}"); time.sleep(3)

def update():
    have = sh("pm list packages")
    for n, p in z.STAND.items():
        if f"package:{p}\n" not in have + "\n": adb("install", "-r", "-t", z.apk(n), t=600)
        if not z.login(p): sh(f"am start -W -n {p}/dummy.Main", ok=False); wait("its login", lambda: z.login(p), 300)
    adb("install", "-r", "-t", os.environ["OLD"], t=600); print(sh(f"dpm set-device-owner {ZONE}/.ZoneAdmin"))
    sh(f"appops set {ZONE} GET_USAGE_STATS allow"); sh(f"pm grant {ZONE} android.permission.WRITE_SECURE_SETTINGS")
    lab(wifi="off", metres=5000); lab(setup=",".join(z.KEEP), fade=1); wait("setup", lambda: state()["locked"])
    # Eight days in, with minutes counted, one change waiting, and at home.
    lab(use="TIKTOK=42,X=7"); lab(skipMin=8 * 24 * 60); lab(use="INSTAGRAM=12"); lab(show=z.GAME); arrive(); z.assert_home(); update_over()
def update_over():
    # At home every install is refused, updates to ZOI included. So it has to be done while out.
    check("restriction prevents" in adb("install", "-r", "-t", NEW, t=600, ok=False), "an install was allowed at home"); leave()
    a = state(); print({k: a.get(k) for k in KEEPS}); adb("install", "-r", "-t", NEW, t=600); b = wait("the new version to answer", lambda: lab(quiet=1), 300)
    for k in KEEPS: check(a.get(k) == b.get(k), f"{k} changed: {a.get(k)} -> {b.get(k)}")
    check(a["pending"] and sum(a["usage"]["TIKTOK"].values()) == 42 * 60_000, "nothing to compare")
    check("app.zone" in sh("dpm list-owners"), "no longer in control"); time.sleep(20); check(not lab()["failed"], "ZOI stopped"); z.assert_out()
    arrive(); z.assert_home(); leave(); z.assert_out(); arrive(); z.assert_home(); print("update: passed")

def t1_main_says_where_i_am():
    lab(cancel=1); leave(); start(); see("You're out."); see("Not connected"); see("500 m"); arrive(); see("You're home."); see("Connected"); check(find("You're out.") is None, "both at once")
def t2_rules_open_and_back_closes_them():
    start(); press(see("Change a rule")); see("Rules"); see("Fade out"); time.sleep(2); small = [n["say"] or n["class"] for n in ui() if n["clickable"] == "true" and n["at"][1] + n["size"][1] // 2 < 2330 and min(n["size"]) < 48 * 3 - 1]; check(not small, f"too small to touch: {small}")
    sh("input keyevent BACK"); see("Change a rule"); press(see("Change a rule")); press(see("Back")); see("Change a rule")
def t3_looser_waits_and_a_second_tap_cancels():
    lab(cancel=1); start(); press(see("Change a rule")); time.sleep(3); press(see("Fade out")); see("24 h 0 min left. Tap to cancel"); shot("waiting"); p = state()["pending"]; check([x["type"] for x in p] == ["FadeSwitch"] and state()["fadeOn"], f"wrong: {p}")
    press(see("Fade out")); wait("it to be cancelled", lambda: not state()["pending"], 30); check(state()["fadeOn"], "fade out went off")
def t4_stricter_is_instant():
    start(); press(see("Change a rule")); time.sleep(3); press(see("Greyscale")); wait("greyscale", lambda: state()["grey"], 30); check(not state()["pending"], "it waited"); see("The whole phone is grey at home")
    lab(cancel=1)
def t5_nothing_is_drawn_when_nothing_moves():
    # The slow emulator can still be hiding apps or catching up, so wait for it to settle before counting.
    arrive(); start(); see("You're home."); wait("the dish to settle", lambda: frames() <= 1, 150); n = frames(20); check(n <= 2, f"drew {n} frames while still at home")
    leave(); wait("the colonies to drift", lambda: frames() > 10, 150); shut(); wait("drawing to stop", lambda: frames() == 0, 60); k = frames(20); check(k == 0, f"drew {k} frames off screen"); print(f"    frames in 20 s: at home {n}, off screen {k}")
def t6_light_and_dark():
    dark(False); start(); see("Switch to dark mode"); dark(True); see("Switch to light mode"); press(see("Switch to light mode")); see("Switch to dark mode"); sh(f"am force-stop {ZONE}", ok=False); shut(); start(); see("Switch to dark mode")  # the choice is kept
    sh(f"run-as {ZONE} rm -f shared_prefs/look.xml"); sh(f"am force-stop {ZONE}", ok=False); dark(False)
def t7_animations_off():
    sh("settings put global animator_duration_scale 0"); shut(); leave(); start(); see("You're out."); see("Change a rule"); time.sleep(4); n = frames(); shot("no-animations"); sh("settings put global animator_duration_scale 1"); check(n <= 2, f"still moving: {n} frames")
def t8_large_text():
    sh("settings put system font_scale 2.0"); time.sleep(5); start(); see("You're"); time.sleep(4); shot("large-main"); sh("input swipe 500 1900 500 500 400"); time.sleep(2); shot("large-main-2"); press(see("Change a rule")); time.sleep(4); shot("large-rules"); sh("settings put system font_scale 1.0"); time.sleep(5)
def t9_pictures():
    """Main and rules, at home and out, light and dark."""
    # Follow the phone again. An earlier test picks light with the corner button, and ZOI remembers that.
    shut(); sh(f"run-as {ZONE} rm -f shared_prefs/look.xml"); sh(f"kill $(pidof {ZONE})", ok=False); time.sleep(10)
    lab(cancel=1); lab(show=z.GAME)
    for home in (False, True):
        arrive() if home else leave()
        for night in (False, True):
            dark(night); shut(); start(); see("You're"); time.sleep(8); see("Switch to light mode" if night else "Switch to dark mode"); n = f"{'home' if home else 'out'}-{'dark' if night else 'light'}"; shot("main-" + n); press(see("Change a rule")); time.sleep(6); shot("rules-" + n); sh("input keyevent BACK"); time.sleep(3)
    dark(False); lab(cancel=1)

def setup():
    """Setup by tapping, on a phone without ZOI. Android's own pages (picture, usage access) are filled in directly."""
    sh("logcat -c"); adb("install", "-r", "-t", NEW, t=600); dark(False); start(); see("ZOI doesn't control this phone yet"); time.sleep(15); see("ZOI doesn't control this phone yet"); check("Zone crashed" not in sh("logcat -d -s Zone"), "ZOI crashed before it was in control"); shot("setup-not-ready"); shut()
    print(sh(f"dpm set-device-owner {ZONE}/.ZoneAdmin")); lab(wifi="home", metres=5); start(); see("Your wallpaper"); time.sleep(4); shot("setup-0-light")
    lab(home=1); see("Set to this place and"); sh(f"run-as {ZONE} sh -c 'cp /system/media/audio/ui/Lock.ogg files/wallpaper 2>/dev/null || touch files/wallpaper'"); sh(f"appops set {ZONE} GET_USAGE_STATS allow"); shut(); start(); see("Saved for when you leave"); time.sleep(3); shot("setup-3-light"); dark(True); time.sleep(3); shot("setup-3-dark"); dark(False)
    check(find("Start ZOI") is None, "it can start too early"); press(see("Apps to keep")); see("Anything you leave off"); time.sleep(3); shot("keep-light"); press(see("Chess")); time.sleep(1); press(see("Chess")); sh("input keyevent BACK"); see("First day"); time.sleep(3); shot("setup-4-light")
    press(see("Start ZOI")); wait("setup to finish", lambda: state()["locked"], 60); see("You're home."); time.sleep(3); shot("setup-done"); s = state(); check(z.CHESS in s["visible"] and s["fadeOn"] and s["inside"], f"wrong: {s}"); print("setup: passed")

if __name__ == "__main__":
    if sh("getprop ro.kernel.qemu") != "1" and sh("getprop ro.boot.qemu") != "1": sys.exit("This is not an emulator. Stopping.")
    if sys.argv[1] in ("update", "update_over", "setup"): globals()[sys.argv[1]](); sys.exit()
    # A run that was cut short can leave these changed.
    for k in ("animator_duration_scale", "window_animation_scale", "transition_animation_scale"): print(k, "was", sh(f"settings get global {k}")); sh(f"settings put global {k} 1")
    sh("settings put system font_scale 1.0")
    bad = 0
    for n, f in [(n, f) for n, f in list(globals().items()) if re.match(r"t\d", n) and callable(f)]:
        if sys.argv[2:] and not any(n.startswith(x) for x in sys.argv[2:]): continue
        t = time.time()
        try: f(); r = "passed"
        except Exception as e: r = f"FAILED: {type(e).__name__}: {str(e)[:300]}"; bad += 1; shot("fail-" + n)
        print(f"{n}: {r} ({time.time() - t:.0f}s)", flush=True)
    sys.exit(bad)
