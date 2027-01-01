#!/usr/bin/env python3
"""Phone-level tests for ZOI Easy, from Android 8 up. Emulator only: refuses to touch a real device.

  python3 e2e/easy_e2e.py run [name ...]     results go to e2e/results-easy-<Android version>.json
"""
import json, os, re, subprocess, sys, time
ADB = os.environ.get("ADB", "/opt/android-sdk/platform-tools/adb")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ZONE, TT, X, CHESS, BANK, GAME = "app.zone.easy", "com.zhiliaoapp.musically", "com.twitter.android", "com.chess", "com.example.mybank", "com.example.game"
STAND = {"tiktok": TT, "x": X, "chess": CHESS, "bank": BANK, "game": GAME}
APK = os.environ.get("APK", f"{ROOT}/easy/build/outputs/apk/lab/debug/easy-lab-debug.apk")

def adb(*a, t=300, ok=True):
    r = subprocess.run([ADB, *a], capture_output=True, text=True, timeout=t); out = (r.stdout + r.stderr).strip()
    if ok and r.returncode: raise RuntimeError(f"adb {' '.join(a)}: {out[:300]}")
    return out
def sh(c, **k): return adb("shell", c, **k)
def check(c, msg):
    if not c: raise AssertionError(msg)
def wait(what, f, secs=120, every=2):
    end = time.time() + secs
    while True:
        try: v = f()
        except Exception: v = None
        if v: return v
        if time.time() > end: raise AssertionError(f"timed out waiting for: {what}")
        time.sleep(every)
SDK = 0
def lab(**k):
    out = sh(f"am broadcast --receiver-foreground -n {ZONE}/app.zone.LabReceiver " + " ".join(f"--es {a} '{v}'" for a, v in k.items()))
    m = re.search(r'data="STATE(\{.*\})\|"', out, re.S); return json.loads(m[1]) if m else None
def state(): return wait("Zone to answer", lambda: lab(quiet=1))
def on_screen():
    """The app a person is looking at."""
    m = re.search(r"(?:topResumedActivity|mResumedActivity|ResumedActivity)\W.*?\s([\w.]+/[\w.]+)", sh("dumpsys activity activities"), re.S); return m[1] if m else ""
def wake(): sh("svc power stayon true; input keyevent WAKEUP; wm dismiss-keyguard", ok=False)
def open_app(p): sh(f"am start -n {p}/dummy.Main")
def covered(): return "BlockActivity" in on_screen()
def arrive(): return lab(wifi="home", metres=5)
def leave(): lab(wifi="off", metres=600); return lab(wifi="off", metres=600, skipMin=3)
def must_cover(p):
    sh("input keyevent HOME"); time.sleep(2); open_app(p); t = time.time(); wait(f"{p} to be covered", covered, 120, 1); return time.time() - t
def must_open(p, secs=12):
    sh("input keyevent HOME"); time.sleep(2); open_app(p); wait(f"{p} to open", lambda: p in on_screen(), 60, 1); time.sleep(secs); check(p in on_screen(), f"{p} did not stay open: {on_screen()}")
def booted(): return sh("getprop sys.boot_completed", ok=False) == "1"

def grant():
    for p in ("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION"): sh(f"pm grant {ZONE} android.permission.{p}")
    if SDK >= 29: sh(f"pm grant {ZONE} android.permission.ACCESS_BACKGROUND_LOCATION")
    if SDK >= 33: sh(f"pm grant {ZONE} android.permission.POST_NOTIFICATIONS")
    sh(f"appops set {ZONE} GET_USAGE_STATS allow"); sh(f"appops set {ZONE} SYSTEM_ALERT_WINDOW allow")
def ui():
    """Every piece of text on screen with where to tap it. Presses Wait first if Android says something is slow."""
    for _ in range(4):
        sh("uiautomator dump /sdcard/u.xml", ok=False)
        u = [(t.replace("&apos;", "'").replace("&#39;", "'"), (int(a) + int(c)) // 2, (int(b) + int(d)) // 2) for t, a, b, c, d in re.findall(r'text="([^"]+)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', sh("cat /sdcard/u.xml"))]
        slow = next((v for v in u if v[0] == "Wait"), None) if any("responding" in v[0] for v in u) else None
        if not slow: return u
        sh(f"input tap {slow[1]} {slow[2]}"); time.sleep(3)
    return u
def see(what, secs=90): return wait(f"“{what}” on screen", lambda: next((u for u in ui() if what.lower() in u[0].lower()), None), secs)
def tap(what, secs=90):
    _, x, y = see(what, secs); sh(f"input tap {x} {y}"); time.sleep(2)

def t0_setup_by_hand():
    """Goes through setup by tapping, as a person would. The permission pages themselves are Android's, so those are granted directly."""
    adb("uninstall", ZONE, ok=False); [adb("install", "-r", "-t", f"{ROOT}/dummy/build/outputs/apk/{n}/debug/dummy-{n}-debug.apk", t=600) for n in STAND]
    adb("install", "-r", "-t", APK, t=600); wake()
    sh("cmd location set-location-enabled true" if SDK >= 30 else "settings put secure location_providers_allowed +gps; settings put secure location_mode 3", ok=False)
    dark(False); sh(f"am start -n {ZONE}/app.zone.MainActivity"); see("Put down the phone"); see("even when it's closed"); time.sleep(3); shot("welcome"); tap("Set up ZOI"); see("While using the app"); time.sleep(3); shot("setup0")
    sh(f"pm grant {ZONE} android.permission.ACCESS_FINE_LOCATION; pm grant {ZONE} android.permission.ACCESS_COARSE_LOCATION"); back()
    if SDK >= 29: see("Now choose"); grant_bg(); back()
    see("On, all the time")
    for _ in range(4): # the emulator can still be on its way, so do what a person would: set home again
        settle(51.5); tap(next(u[0] for u in ui() if u[0].startswith(("Stand at home", "Set to this place")))); wait("the question", lambda: geo(51.5) or any("Set home here" in u[0] for u in ui()), 120)
        says = phone_says(); taps = [u for u in ui() if u[0].lower() == "set home"]; sh(f"input tap {taps[-1][1]} {taps[-1][2]}"); see("Set to this place"); time.sleep(3)
        h = (lab(quiet=1) or {}).get("home") or {}; print(f"    home saved as {h.get('lat')}, {h.get('lon')}; the phone said {says}")
        if abs(h.get("lat", 0) - 51.5) < .01: break
    see("See which app is open"); check(not any(u[0] == "Start ZOI" for u in ui()), "it can start too early"); sh(f"appops set {ZONE} GET_USAGE_STATS allow; appops set {ZONE} SYSTEM_ALERT_WINDOW allow"); dark(True); resume(); see("Choose at least one"); time.sleep(3); shot("setup4-dark"); dark(False); resume()
    choose(); see("Start ZOI"); time.sleep(2); shot("ready"); tap("Start ZOI")
    if SDK >= 33: time.sleep(3); sh(f"pm grant {ZONE} android.permission.POST_NOTIFICATIONS", ok=False); sh("input keyevent BACK")
    s = wait("setup to finish", lambda: (lambda s: s and s["locked"] and s)(lab(quiet=1))); check(set(s["onlyHide"]) == {TT, X}, f"covers something nobody chose: {s['onlyHide']}"); see("You're"); shot("done")
def pick(name): _, x, y = next(u for u in ui() if u[0] == name); sh(f"input tap {x} {y}"); time.sleep(2)
def choose():
    """Nothing may be chosen in advance. Leaving with nothing chosen mustn't finish setup. Then picks TikTok and X."""
    tap("Choose your apps"); see("Common distractions"); see("TikTok"); time.sleep(3); shot("cover-none"); check(not any(u[0] == "Covered at home" for u in ui()), "something was chosen in advance")
    tap_down("Done"); see("Choose at least one"); check(not any(u[0] == "Start ZOI" for u in ui()), "it can start with nothing to cover")
    tap("Choose your apps"); see("Common distractions"); pick("TikTok"); pick("X"); time.sleep(2); shot("cover"); check(sum(u[0] == "Covered at home" for u in ui()) == 2, "TikTok and X aren't both on"); tap_down("Done", "done"); see("2 apps are covered")
def phone_says():
    """Every position Android itself last had."""
    return sorted(set(re.findall(r"last location=Location\[(\w+ [-\d.,]+)", sh("dumpsys location", ok=False))))
def dark(yes):
    if SDK >= 29: sh(f"cmd uimode night {'yes' if yes else 'no'}"); time.sleep(3)
    else: d = f"/data/data/{ZONE}"; sh(f"""mkdir -p {d}/shared_prefs; echo '<map><boolean name="dark" value="{str(yes).lower()}" /></map>' > {d}/shared_prefs/look.xml; chown -R $(stat -c %u:%g {d}) {d}/shared_prefs; restorecon -R {d}/shared_prefs; am force-stop {ZONE}""", ok=False)
def grant_bg(): sh(f"pm grant {ZONE} android.permission.ACCESS_BACKGROUND_LOCATION")
def back(): sh("input keyevent HOME"); time.sleep(2); sh(f"am start -n {ZONE}/app.zone.MainActivity"); time.sleep(2)
def resume():
    """Back to setup. Before Android 10 changing the colours closes the app, so it may start at the first page again."""
    back()
    if SDK < 29 and wait("ZOI", lambda: next((u for u in ui() if u[0] in ("Set up ZOI", "Location")), None), 90) and not any(u[0] == "Location" for u in ui()): tap("Set up ZOI")
def tap_down(what, pic=None):
    """Scrolls until something can be tapped: well above the phone's own buttons, or as far up as the list will go."""
    before = None
    for _ in range(12):
        hit = [u for u in ui() if u[0] == what and u[2] > 600] # Android 8 gives a half-hidden button no real position
        y = hit[-1][2] if hit else None
        if y and (y < 2150 or y == before): pic and shot(pic); sh(f"input tap {hit[-1][1]} {y}"); time.sleep(2); return
        before = y; sh("input swipe 500 1500 500 700 1500"); time.sleep(3) # slowly, because a tap on a list that is still gliding only stops it
    raise AssertionError(f"never found {what}")
def shot(n):
    d = os.environ.get("SHOTS"); ui() # clears any slowness box
    if d: open(f"{d}/easy-{SDK}-{n}.png", "wb").write(subprocess.run([ADB, "exec-out", "screencap", "-p"], capture_output=True).stdout)
def settle(lat):
    """The emulator slides to a new place, so wait until it is there."""
    sh("settings put secure location_mode 3", ok=False)
    for _ in range(40): geo(lat); time.sleep(1)
def geo(lat): adb("emu", "geo", "fix", "-0.12", str(lat))

def ready():
    """A known starting point, whatever ran before."""
    grant() if ZONE in sh(f"pm list packages {ZONE}", ok=False) else None
    s = lab(quiet=1)
    if not s or not s["locked"]: grant(); lab(home=1, quiet=1); lab(setup=f"{TT},{X},{GAME}"); wait("setup", lambda: state()["locked"])
    for p in (CHESS, BANK):
        if p in state()["onlyHide"]: raise AssertionError(f"{p} should not be covered")
    lab(sensors="fake", quiet=1); wake()
def t1_blocks_at_home_and_opens_outside():
    ready(); leave(); must_open(TT); arrive(); wait("the open app to be covered on arriving", covered, 120, 1)
    print(f"    TikTok covered after {must_cover(TT):.0f}s, X after {must_cover(X):.0f}s"); shot("block"); must_open(CHESS); must_open(BANK); leave(); must_open(TT)
def t2_cannot_be_dismissed():
    ready(); arrive(); must_cover(TT); sh("input keyevent BACK"); time.sleep(4); check(TT not in on_screen(), "back led into TikTok")
    for _ in range(3): must_cover(TT); sh("input keyevent HOME"); time.sleep(1)
def t3_important_apps_never_covered():
    ready(); arrive()
    for what, cmd in {"Settings": "-a android.settings.SETTINGS", "phone": "-a android.intent.action.DIAL"}.items():
        sh("input keyevent HOME"); time.sleep(2); sh(f"am start {cmd}"); time.sleep(12); check(not covered(), f"{what} was covered"); check("auncher" not in on_screen(), f"{what} did not open")
def t4_leaving_waits_and_near_miss_is_tried_again():
    ready(); arrive(); check(lab(wifi="off", metres=600)["inside"], "left at once"); leave(); check(not state()["inside"], "did not leave")
    lab(wifi="off", metres=150); lab(metres=80, quiet=1); t = time.time(); wait("the zone to come on by itself", lambda: state()["inside"], 240); print(f"    on by itself after {time.time()-t:.0f}s")
def t5_allowing_takes_a_day():
    ready(); arrive(); lab(hide=GAME); lab(show=GAME); must_cover(GAME); lab(skipMin=23 * 60); must_cover(GAME); lab(skipMin=61); must_open(GAME); lab(hide=GAME); must_cover(GAME)
def t6_survives_a_restart():
    ready(); arrive(); sh("svc power reboot", ok=False); time.sleep(40); adb("wait-for-device", t=900); wait("boot", booted, 1500, 5)
    adb("root", ok=False); time.sleep(4); adb("wait-for-device"); sh("setprop ro.hw_timeout_multiplier 30", ok=False); time.sleep(60); wake() # a restart forgets that this emulator is slow
    # Nobody opens Zone: it has to start by itself.
    # It is a proper restart, like a person's. "adb reboot" cuts the power, and Android 14 then forgets permissions given in the last half hour.
    wait("Zone to start by itself", lambda: sh(f"pidof {ZONE}", ok=False), 400); wake(); print(f"    TikTok covered after {must_cover(TT):.0f}s"); check(state()["inside"], "forgot it was home")
def t7_minutes_are_counted():
    ready(); leave(); lab(fadeSwitch="on"); lab(usage="real", quiet=1); lab(); must_open(X, 60); sh("input keyevent HOME"); time.sleep(45) # Zone leaves the last half minute for next time
    ms = sum(lab()["usage"].get("X", {}).values()); lab(usage="fake", quiet=1); print(f"    X open about a minute, counted {ms/1000:.0f}s"); check(45_000 < ms < 130_000, f"counted {ms} ms")
def t7b_pictures():
    """Main, rules and the cover, at home and out, light and dark. Also goes through every page with very large text."""
    ready(); lab(show=GAME)
    for home in (False, True):
        arrive() if home else leave()
        for night in (False, True):
            dark(night); back() if SDK >= 29 else (sh(f"am force-stop {ZONE}"), back()); see("You're"); time.sleep(6); n = f"{'home' if home else 'out'}-{'dark' if night else 'light'}"; shot("main-" + n); tap("Change a rule"); see("Stricter"); time.sleep(4); shot("rules-" + n); sh("input keyevent BACK"); see("Change a rule")
            if home: must_cover(TT); time.sleep(3); shot("cover-" + n)
    dark(False); sh("settings put system font_scale 1.3" if SDK < 34 else "settings put system font_scale 2.0"); time.sleep(4); back(); see("You're"); time.sleep(4); shot("large-main"); must_cover(TT); time.sleep(3); shot("large-cover"); sh("settings put system font_scale 1.0"); lab(hide=GAME)
def t7c_says_what_is_wrong():
    ready(); back(); see("Change a rule"); sh(f"appops set {ZONE} GET_USAGE_STATS ignore"); back(); see("can't see which app is open"); see("Fix this"); shot("broken"); sh(f"appops set {ZONE} GET_USAGE_STATS allow"); back(); see("Change a rule")
def t8_real_location():
    """Zone uses the emulator's own GPS with Wi-Fi off, and nobody touches it."""
    ready(); leave(); sh("svc wifi disable"); geo(51.6); lab(sensors="real", quiet=1)
    def until(want, lat, secs): return wait(f"inside={want}", lambda: geo(lat) or state()["inside"] == want, secs, 1)
    t = time.time(); until(True, 51.5, 1500); print(f"    arrived by GPS after {time.time()-t:.0f}s"); t = time.time(); until(False, 51.6, 1500); print(f"    left by GPS after {time.time()-t:.0f}s")
    lab(sensors="fake", wifi="off", metres=900, quiet=1); sh("svc wifi enable")
def t9_uninstalling_puts_everything_right():
    ready(); arrive(); must_cover(TT); check("FATAL" not in sh(f"logcat -d -s AndroidRuntime | grep -A3 {ZONE}", ok=False), "Zone crashed at some point")
    adb("uninstall", ZONE); must_open(TT)

def signed():
    """The file people download, with APK=zoi-easy.apk. It has no test shortcuts, so everything is real: setup, Wi-Fi, GPS and covering."""
    adb("uninstall", ZONE, ok=False); [adb("install", "-r", "-t", f"{ROOT}/dummy/build/outputs/apk/{n}/debug/dummy-{n}-debug.apk", t=600) for n in STAND]
    adb("install", APK, t=600); wake(); sh("svc wifi enable"); sh("logcat -c", ok=False); grant(); sh("cmd location set-location-enabled true" if SDK >= 30 else "settings put secure location_providers_allowed +gps; settings put secure location_mode 3", ok=False)
    sh(f"am start -n {ZONE}/app.zone.MainActivity"); tap("Set up ZOI"); see("On, all the time")
    for _ in range(4):
        settle(51.5); tap(next(u[0] for u in ui() if u[0].startswith(("Stand at home", "Set to this place")))); wait("the question", lambda: geo(51.5) or any("Set home here" in u[0] for u in ui()), 120)
        says = phone_says(); taps = [u for u in ui() if u[0].lower() == "set home"]; sh(f"input tap {taps[-1][1]} {taps[-1][2]}"); see("Set to this place"); print(f"    the phone said {says}")
        if any(re.search(r" 51[.,](49|50)", x) for x in says): break
    choose(); tap("Start ZOI"); see("You're home", 120); shot("signed-home")
    print(f"    TikTok covered after {must_cover(TT):.0f}s"); must_open(CHESS); sh("svc wifi disable"); t = time.time()
    def out(): geo(51.6); sh(f"am start -n {ZONE}/app.zone.MainActivity"); return any("You're out" in u[0] for u in ui())
    wait("ZOI to notice I left", out, 1500, 5); print(f"    left after {time.time() - t:.0f}s"); shot("signed-out"); must_open(TT); sh("svc wifi enable")
    check("FATAL" not in sh(f"logcat -d -s AndroidRuntime | grep -A3 'Process: {ZONE}'", ok=False) and ZONE not in sh("logcat -d -s AndroidRuntime | grep 'Process:'", ok=False), "it crashed"); adb("uninstall", ZONE); print("signed file: passed")
def note(n):
    """What the phone was doing when a test failed."""
    d = os.environ.get("SHOTS")
    if d: open(f"{d}/easy-{SDK}-fail-{n}.txt", "w").write(sh("dumpsys power | grep -E 'mWakefulness=|mStayOn|Timeout'; dumpsys window | grep -E 'mCurrentFocus|mDreaming|howing'; uptime; logcat -d -t 1500", ok=False))

def run(names):
    path = f"{ROOT}/e2e/results-easy-{SDK}.json"; res = json.load(open(path)) if os.path.exists(path) else {}
    for n, f in [(n, f) for n, f in globals().items() if re.match(r"t\d", n) and callable(f)]:
        if names and not any(n.startswith(x) for x in names): continue
        t = time.time()
        try: f(); r = "passed"
        except Exception as e: r = f"FAILED: {type(e).__name__}: {str(e)[:300]}"; note(n); shot("fail-" + n)
        res[n] = r; json.dump(res, open(path, "w"), indent=1); print(f"{n}: {r} ({time.time() - t:.0f}s)", flush=True)

if __name__ == "__main__":
    if sh("getprop ro.kernel.qemu") != "1" and sh("getprop ro.boot.qemu") != "1": sys.exit("This is not an emulator. Stopping.")
    SDK = int(sh("getprop ro.build.version.sdk")); print("Android", sh("getprop ro.build.version.release"), "API", SDK, flush=True); signed() if sys.argv[1:] == ["signed"] else run(sys.argv[2:])
