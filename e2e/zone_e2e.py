#!/usr/bin/env python3
"""Phone-level tests. Emulator only: refuses to touch a real device.

  python3 e2e/zone_e2e.py prepare            install stand-ins and Zone, make it device owner
  python3 e2e/zone_e2e.py run [name ...]     run tests, in order; results go to e2e/results.json
"""
import json, os, re, subprocess, sys, time
ADB = os.environ.get("ADB", "/opt/android-sdk/platform-tools/adb")
RESULTS = os.environ.get("RESULTS", "results.json")  # lets two emulators run at once, chosen with ANDROID_SERIAL
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ZONE = "app.zone"
TT, IG, X, YT = "com.zhiliaoapp.musically", "com.instagram.android", "com.twitter.android", "com.google.android.youtube"
PLAY = "com.android.vending"
STUDIO, CHESS, WA, BANK, GAME, FOX = "com.ss.android.tt.creator", "com.chess", "com.whatsapp", "com.example.mybank", "com.example.game", "org.mozilla.firefox"
STAND = {"tiktok": TT, "instagram": IG, "x": X, "studio": STUDIO, "chess": CHESS, "whatsapp": WA, "bank": BANK, "game": GAME, "firefox": FOX}
ALWAYS = ["com.android.settings", "com.google.android.dialer", "com.google.android.apps.messaging",
          "com.google.android.apps.safetyhub", "com.android.stk", "com.google.android.documentsui", "app.zone"]
KEEP = [CHESS, WA, BANK]
HIDE = [TT, IG, X, STUDIO, GAME, FOX]  # once removed they are simply absent

def adb(*a, t=300, ok=True):
    r = subprocess.run([ADB, *a], capture_output=True, text=True, timeout=t)
    out = (r.stdout + r.stderr).strip()
    if ok and r.returncode: raise RuntimeError(f"adb {' '.join(a)}: {out[:400]}")
    return out
def sh(c, **k): return adb("shell", c, **k)

def wait(what, f, secs=240, every=4):
    end = time.time() + secs
    while True:
        try: v = f()
        except Exception as e: v = None; err = e
        if v: return v
        if time.time() > end: raise AssertionError(f"timed out waiting for: {what}")
        time.sleep(every)

def lab(**k):
    """Send a command to the lab build and get its state back."""
    args = " ".join(f"--es {a} '{v}'" for a, v in k.items())
    out = sh(f"am broadcast --receiver-foreground -n {ZONE}/.LabReceiver {args}")
    m = re.search(r'data="STATE(\{.*\})\|failed=(\w+)"', out, re.S)
    if not m: return None
    s = json.loads(m[1]); s["failed"] = m[2] == "true"; return s
def state(): return wait("Zone to answer", lambda: lab(quiet=1))

def seen():
    """Apps a person could launch right now."""
    out = sh("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
    return set(re.findall(r"^\s*([\w.]+)/", out, re.M))
def installed(p): return f"package:{p}" in sh(f"pm list packages -u --user 0 {p}", ok=False).split()
def apk(n): return f"{ROOT}/dummy/build/outputs/apk/{n}/debug/dummy-{n}-debug.apk"
def play():
    """The Play Store's (hidden, suspended) state."""
    m = re.search(r"User 0:.*?hidden=(\w+) suspended=(\w+)", sh(f"dumpsys -t 120 package {PLAY}")); check(m, "this emulator has no Play Store")
    return m[1] == "true", m[2] == "true"
def login(p): return "logged-in" in sh(f"run-as {p} cat shared_prefs/login.xml", ok=False)
def limits():
    """The restrictions in force, as Android applies them."""
    m = re.search(r"Effective restrictions:(.*?)UserProperties", sh("dumpsys -t 120 user"), re.S); v = set(m[1].split())
    check(not v & {"no_factory_reset", "no_debugging_features", "no_outgoing_calls", "no_safe_boot"}, f"unsafe restriction: {v}")
    return v
def wall(): return state()["greyWallpaper"]
def wall_id():
    m = re.search(r"System wallpaper state:.*?id=(\d+)", sh("dumpsys -t 120 wallpaper"), re.S); return m and m[1]

def arrive(): return lab(wifi="home", metres=5)
def leave():
    lab(wifi="off", metres=500); return lab(wifi="off", metres=500, skipMin=3)
def check(c, msg):
    if not c: raise AssertionError(msg)
def assert_home(extra_gone=()):
    v = seen()
    for p in HIDE:
        if p not in extra_gone: check(p not in v, f"{p} is visible at home")
    check("hidden=false" in sh("dumpsys -t 120 package com.google.android.cellbroadcastreceiver | grep 'User 0: ceData'"), "emergency alerts are hidden")
    for p in KEEP + ALWAYS: check(p in v, f"{p} is missing at home")
def assert_out(gone=()):
    v = seen()
    for p in KEEP + [STUDIO, GAME] + [q for q in (TT, IG, X) if q not in gone]: check(p in v, f"{p} did not come back")
def booted(): return sh("getprop sys.boot_completed", ok=False) == "1"
def reboot():
    adb("reboot"); time.sleep(20); adb("wait-for-device", t=900)
    adb("root", ok=False); time.sleep(3); adb("wait-for-device", t=300); sh("setprop ro.hw_timeout_multiplier 30", ok=False)
    wait("boot", booted, 2400, 10); wait("Zone after boot", lambda: lab(quiet=1), 400)

def prepare():
    have = sh("pm list packages")  # can be resumed on a slow emulator
    for n, p in STAND.items():
        if f"package:{p}\n" not in have + "\n": adb("install", "-r", "-t", apk(n), t=600); print("installed", n, flush=True)
    for p in STAND.values():
        if not login(p): sh(f"am start -W -n {p}/dummy.Main", ok=False); wait(f"{p} to save its login", lambda: login(p), 300); print("opened", p, flush=True)
    if f"package:{ZONE}\n" not in have + "\n": adb("install", "-r", "-t", f"{ROOT}/app/build/outputs/apk/lab/debug/app-lab-debug.apk", t=600)
    sh(f"cmd package compile -m speed -f {ZONE}", ok=False)  # a phone does this in the background
    if ZONE not in sh("dpm list-owners"): print(sh(f"dpm set-device-owner {ZONE}/.ZoneAdmin"))
    sh(f"appops set {ZONE} GET_USAGE_STATS allow"); sh(f"pm grant {ZONE} android.permission.WRITE_SECURE_SETTINGS")
    lab(wifi="off", metres=5000)
    s = lab(setup=",".join(KEEP)); time.sleep(5); print(state())

# ---- 1. Arriving
def t1a_arrive_wifi_only():
    leave(); assert_out(); s = lab(wifi="home", metres="unknown"); check(s["inside"], "zone is off"); assert_home()
def t1b_arrive_location_only():
    leave(); s = lab(wifi="off", metres=80); check(s["inside"], "zone is off"); assert_home()
def t1c_arrive_both():
    leave(); s = arrive(); check(s["inside"], "zone is off"); assert_home(); check(wall(), "wallpaper is not grey")
    check("no_install_apps" in limits(), "installs are not blocked")
def t1e_near_miss_on_arriving_is_tried_again():
    """The first reading near home is just too far, or missing. Zone must look again by itself, with nobody touching the phone."""
    for first in ("150", "unknown"):
        leave(); s = lab(wifi="off", metres=first); check(not s["inside"], f"came on at {first}")
        lab(metres=80, quiet=1); t = time.time(); wait(f"the zone to come on by itself after '{first}'", lambda: state()["inside"], 240)
        print(f"    first reading {first}: on by itself after {time.time()-t:.0f}s"); wait("apps to hide", lambda: GAME not in seen(), 60)
def on_screen(): return sh("dumpsys -t 60 activity activities | grep -m1 topResumedActivity", ok=False)
def open_play():
    sh("svc power stayon true; input keyevent WAKEUP; wm dismiss-keyguard"); sh(f"am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p {PLAY}", ok=False)
def t1d_play_store_is_blocked_but_still_works():
    check(PLAY in seen(), "this emulator has no real Play Store, so this proves nothing")
    leave(); open_play(); wait("the Play Store to open while out", lambda: PLAY in on_screen(), 200)
    arrive(); wait("the open Play Store to close on arriving", lambda: PLAY not in on_screen(), 60, 1)
    hidden, stopped = play(); check(not hidden, "the Play Store is hidden"); print("    Android allowed suspending it:", stopped)
    for i in range(3):
        sh("logcat -c"); open_play(); time.sleep(20); check(PLAY not in on_screen(), f"it stayed open, try {i + 1}")
        check(stopped or "Closing the Play Store" in sh("logcat -d -s Zone"), "it never opened, so this proves nothing")
    # Banking apps ask this service whether the phone is genuine. It must be running code, not just listed.
    check(PLAY in sh(f"cmd package query-services --brief -a com.google.android.play.core.integrityservice.BIND_INTEGRITY_SERVICE {PLAY}"), "Play Integrity service is unreachable")
    check(sh(f"pidof {PLAY}", ok=False), "the Play Store's background process is not running")
    leave(); check(play() == (False, False), f"after leaving, (hidden, suspended) = {play()}")
    open_play(); wait("the Play Store to open again", lambda: PLAY in on_screen(), 200); time.sleep(10); check(PLAY in on_screen(), "it was closed while out"); sh("input keyevent HOME")
# ---- 2. Turning things off at home
def t2a_wifi_off_at_home():
    arrive(); lab(wifi="off", metres=20); s = lab(skipMin=60); check(s["inside"], "zone went off"); assert_home()
def t2b_location_off_at_home():
    arrive(); sh("cmd location set-location-enabled false"); s = lab(wifi="off", metres="unknown", skipMin=60)
    check(s["inside"], "zone went off"); assert_home()
    check(sh("cmd location is-location-enabled") == "true", "location was not switched back on")
# ---- 3. Leaving
def t3a_leaving_waits_two_minutes():
    arrive(); s = lab(wifi="off", metres=500); check(s["inside"], "left at once"); assert_home()
def t3b_everything_comes_back():
    arrive(); a = wall_id(); s = leave(); check(not s["inside"], "zone stayed on"); assert_out()
    check(not s["hidden"], f"still hidden: {s['hidden']}"); check(not wall(), "wallpaper is still grey"); check(a != wall_id(), "wallpaper did not change")
    for p in STAND.values(): check(login(p), f"{p} lost its login")
    check("no_install_apps" not in limits(), "installs are still blocked")
def t3c_real_minutes_are_counted():
    leave(); lab(fadeSwitch="on"); lab(usage="real", quiet=1); lab(); sh("input keyevent WAKEUP; wm dismiss-keyguard"); sh(f"am start -W -n {X}/dummy.Main"); wait("X to be on screen", lambda: X in on_screen(), 200, 1); time.sleep(60)
    sh("input keyevent HOME"); time.sleep(8); ms = sum(lab()["usage"].get("X", {}).values()); lab(usage="fake", quiet=1)
    print(f"    X was open for about a minute; Zone counted {ms/1000:.0f}s"); check(50_000 < ms < 150_000, f"counted {ms} ms")
def t3d_long_session_is_counted_in_full():
    """Instagram stays open for 20 minutes. Zone checks throughout and is restarted halfway.
    Not X or TikTok: 20 real minutes would rightly keep them past week 3 of the eight-week test below."""
    leave(); lab(fadeSwitch="on"); lab(usage="real", quiet=1); lab(); sh("svc power stayon true; input keyevent WAKEUP; wm dismiss-keyguard")
    first = sum(lab()["usage"].get("INSTAGRAM", {}).values()); on = lambda: IG in on_screen()
    sh(f"am start -W -n {IG}/dummy.Main"); wait("Instagram to be on screen", on, 200, 1); began = time.time()
    for i in range(1, 6):
        time.sleep(max(0, began + i * 240 - time.time())); check(on(), "Instagram did not stay on screen")
        if i == 3: sh(f"run-as {ZONE} sh -c 'kill $(pidof {ZONE})'", ok=False); wait("Zone to restart", lambda: lab(quiet=1))
        print(f"    {time.time()-began:.0f}s open, {(sum(lab()['usage'].get('INSTAGRAM', {}).values())-first)/1000:.0f}s counted", flush=True)
    sh("input keyevent HOME"); real = time.time() - began; time.sleep(10); ms = sum(lab()["usage"].get("INSTAGRAM", {}).values()) - first; lab(usage="fake", quiet=1)
    print(f"    open {real:.0f}s, counted {ms/1000:.0f}s"); check(abs(ms / 1000 - real) < 45, f"open {real:.0f}s but counted {ms/1000:.0f}s")
# ---- 4. Restarting
def t4a_restart_inside():
    arrive(); reboot(); assert_home(); check(state()["inside"], "zone went off")
def t4b_restart_outside():
    leave(); gone = [q for q in (TT, IG, X) if not installed(q)]; reboot(); assert_out(gone); check(not state()["inside"], "zone came on")
# ---- 7. Failing
def crash():
    lab(crash=1); time.sleep(8)
def t7a_one_crash_keeps_zone():
    arrive(); crash(); s = wait("Zone to restart", lambda: lab(quiet=1)); check(not s["failed"] and s["inside"], "zone gave up after one crash"); assert_home()
def t7b_three_crashes_restore():
    arrive()
    for _ in range(3):
        crash(); s = wait("Zone to restart", lambda: lab(quiet=1))
        if s["failed"]: break
    check(s["failed"], "zone did not give up"); assert_out(); check(not wall(), "wallpaper is still grey")
    check("no_install_apps" not in limits(), "installs are still blocked")
    sh(f"run-as {ZONE} rm files/crashes"); sh(f"run-as {ZONE} sh -c 'kill $(pidof {ZONE})'", ok=False)
    wait("Zone to re-arm", lambda: (lambda s: s and not s["failed"])(lab(quiet=1)))
# ---- 5 and 6. The eight weeks
def t5_fade_out():
    leave(); lab(fadeSwitch="on"); before = {p for p in seen()}; order = []
    has_yt = YT in before
    def gone(): return list(state()["gone"])
    # Real use in real apps would take weeks, so minutes are fed in. X is used least, then TikTok.
    use = {"X": 1, "TIKTOK": 5, "INSTAGRAM": 10, "YOUTUBE": 200}
    for week in range(1, 9):
        g = gone()
        if week <= 2: check(not g, f"{g} removed in week {week}")
        if week == 3:
            check(g == ["X"], f"week 3: {g}"); wait("X to be uninstalled", lambda: not installed(X), 60)
            check(TT in seen() and IG in seen(), "more than one went")
            check(FOX not in seen(), "Firefox could still open x.com")
            adb("install", "-r", "-t", apk("x")); lab(); wait("reinstalled X to go", lambda: not installed(X), 90)
        if week == 4: check(set(g) == {"X", "TIKTOK"}, f"week 4: {g}"); wait("TikTok", lambda: not installed(TT), 60)
        if week == 5: check(set(g) == {"X", "TIKTOK", "INSTAGRAM"}, f"week 5: {g}")
        if week in (6, 7): check("YOUTUBE" not in g, f"YouTube went early, week {week}")
        if week == 8: check(len(g) == 4, f"week 8: {g}")
        if week < 8:
            lab(use=",".join(f"{a}={m}" for a, m in use.items() if a not in g))
            # TikTok's removal falls due at home, while it is hidden. The others fall due outside.
            if week == 3: arrive()
            if week == 4: leave()
            lab(skipMin=7 * 1440)
    wait("Instagram", lambda: not installed(IG), 60)
    if has_yt: check(YT not in seen(), "built-in YouTube is still visible"); check(installed(YT), "built-in YouTube should be hidden, not removed")
    after = seen()
    # 6. Nothing else was ever removed.
    for p in before - {X, TT, IG}: check(installed(p), f"{p} was removed")
    check(before - after <= {X, TT, IG, YT, FOX, "org.chromium.webview_shell"}, f"unexpectedly missing: {before - after}")
def t5b_ungone_takes_seven_days():
    lab(ungone="X"); check("X" in lab(skipMin=6 * 1440)["gone"], "came off early")
    check("X" not in lab(skipMin=1441)["gone"], "never came off")
    adb("install", "-r", "-t", apk("x")); lab(); time.sleep(5); check(installed(X), "removed again after coming off the list")
    wait("reinstalled X to be visible", lambda: X in seen(), 60)
# ---- Rules
def t8_key():
    arrive(); lab(show=GAME); check(GAME not in seen(), "shown at once"); lab(skipMin=23 * 60); check(GAME not in seen(), "shown early")
    lab(skipMin=61); check(GAME in seen(), "not shown after 24 hours"); lab(hide=GAME); check(GAME not in seen(), "not hidden at once")
    lab(show=GAME); lab(cancel=1); lab(skipMin=1500); check(GAME not in seen(), "cancel did not work")
def t8b_first_day_hides_only_tiktok():
    lab(cancel=1); lab(hide=GAME); leave()
    if "TIKTOK" in state()["gone"]: lab(ungone="TIKTOK"); lab(skipMin=7 * 1440 + 1)
    if state()["fadeOn"]: lab(fadeSwitch="off"); lab(skipMin=1441)
    if not installed(TT): print("    install:", adb("install", "-r", "-t", apk("tiktok"), ok=False).splitlines()[-1])
    before = wait("TikTok to be launchable", lambda: (lambda v: TT in v and v)(seen()), 60)
    lab(only=TT); lab(skipMin=1441); s = arrive(); hid = before - seen()
    check(hid == {TT}, f"hidden: {hid}, inside {s and s['inside']}, ledger {s and s['hidden']}")
    check("no_install_apps" not in limits(), "installs are blocked"); lab(only="off"); check(GAME not in seen(), "full rules did not start at once"); leave()
def t8c_cannot_disable_zone():
    lab(cancel=1); lab(only="off"); lab(hide=GAME); arrive()
    for c in (f"pm clear {ZONE}", f"pm disable-user --user 0 {ZONE}", f"pm uninstall --user 0 {ZONE}", f"pm uninstall {ZONE}"): print("   ", c, "->", sh(c, ok=False).splitlines()[0][:110])
    sh(f"am force-stop {ZONE}", ok=False); time.sleep(15)
    check(installed(ZONE) and state()["inside"], "Zone was knocked out"); assert_home(extra_gone=(IG, X, TT))
# ---- Real emulator Wi-Fi and GPS. Zone must notice by itself: these only read its state.
def geo(lat): adb("emu", "geo", "fix", "-0.12", str(lat))
def inside(want, lat, secs=600):
    # The emulator only sends a position when told to, so keep telling it.
    return wait(f"inside={want}", lambda: geo(lat) or (lambda s: s and s["inside"] == want)(lab(quiet=1)), secs, 1)
def t8d_real_wifi_and_gps():
    sh("pm enable com.google.android.gms"); leave(); sh("svc wifi disable"); geo(51.6)
    lab(sensors="real", quiet=1); t = time.time(); sh("svc wifi enable; sleep 10; cmd wifi start-scan; sleep 8; cmd wifi connect-network AndroidWifi open"); inside(True, 51.6); print(f"    joined by real Wi-Fi after {time.time()-t:.0f}s")
    lab(); s = state(); print("    wifi", s.get("wifi"), "metres", s.get("metres")); check(s.get("wifi") is True, "did not read the Wi-Fi name")
    geo(51.6); t = time.time(); sh("svc wifi disable"); inside(False, 51.6, 900); print(f"    left on its own after {time.time()-t:.0f}s")
def t8e_real_gps_untouched():  # Google geofence off, Wi-Fi off, nobody touching the phone: the slowest case
    leave(); sh("svc wifi disable"); geo(51.6); lab(sensors="real", quiet=1); check(not state()["inside"], "already inside")
    geo(51.5); t = time.time(); inside(True, 51.5, 2400); s = state(); print(f"    arrived by GPS alone after {time.time()-t:.0f}s, {s.get('metres')} m, wifi {s.get('wifi')}")
    lab(sensors="fake", wifi="off", metres=900, quiet=1); leave()
# ---- 7. Recovery. Last, because it removes Zone.
def t9a_recovery_when_zone_works():
    sh("pm disable-user --user 0 com.google.android.gms")  # only the two tests above need it, and it slows the emulator down
    arrive(); check("Everything restored" in sh(f"am broadcast --receiver-foreground -n {ZONE}/.RecoverReceiver"), "no answer")
    v = seen(); check(GAME in v and STUDIO in v, "apps did not come back"); check(play() == (False, False), "the Play Store is still blocked"); check("app.zone" not in sh("dpm list-owners"), "still in control")
    time.sleep(5); adb("uninstall", ZONE); check(not installed(ZONE), "Zone is still installed")
def t9b_recovery_when_zone_is_broken():
    prepare(); arrive(); check(GAME not in seen(), "setup failed"); lab(damage=1)
    sh(f"am kill {ZONE}", ok=False)
    print("   ", sh(f"dpm remove-active-admin {ZONE}/.ZoneAdmin"))
    v = seen(); check(GAME in v and STUDIO in v, "apps did not come back"); check(play() == (False, False), "the Play Store is still blocked"); check("app.zone" not in sh("dpm list-owners"), "still in control")
    adb("uninstall", ZONE); check(not installed(ZONE), "Zone is still installed")

def t9c_recovery_with_only_step_two():
    """Step 1 of RECOVERY.md was skipped. Zone is healthy and must notice, put the wallpaper back and not crash."""
    prepare(); arrive(); check(GAME not in seen() and wall(), "setup failed"); a = wall_id(); sh("logcat -c")
    print("   ", sh(f"dpm remove-active-admin {ZONE}/.ZoneAdmin"))
    v = seen(); check(GAME in v and STUDIO in v, "apps did not come back"); check("app.zone" not in sh("dpm list-owners"), "still in control")
    wait("the wallpaper to come back by itself", lambda: wall_id() != a, 90); time.sleep(20)
    check(not state()["greyWallpaper"], "wallpaper is still grey"); check("Zone crashed" not in sh("logcat -d -s Zone"), "Zone crashed")
    check(not limits() & {"no_install_apps", "no_config_location", "no_config_date_time", "no_add_user"}, f"restrictions left behind: {limits()}")
    adb("uninstall", ZONE); check(not installed(ZONE), "Zone is still installed")

def run(names):
    path = f"{ROOT}/e2e/{RESULTS}"
    res = json.load(open(path)) if os.path.exists(path) else {}
    for n, f in [(n, f) for n, f in globals().items() if re.match(r"t\d", n) and callable(f)]:
        if names and not any(n.startswith(x) for x in names): continue
        t = time.time()
        try: f(); r = "passed"
        except Exception as e: r = f"FAILED: {type(e).__name__}: {str(e)[:300]}"
        if r != "passed" and not n.startswith("t9"):
            try: lab(sensors="fake", usage="fake", quiet=1)  # don't let one failure upset the next test
            except Exception: pass
        res[n] = r; json.dump(res, open(path, "w"), indent=1)
        print(f"{n}: {r} ({time.time() - t:.0f}s)", flush=True)

if __name__ == "__main__":
    if sh("getprop ro.kernel.qemu") != "1" and sh("getprop ro.boot.qemu") != "1": sys.exit("This is not an emulator. Stopping.")
    {"prepare": lambda a: prepare(), "run": run}[sys.argv[1]](sys.argv[2:])
