# How ZOI was tested on an emulator

ZOI takes control of a whole phone, so it was tested on a pretend one before it went near mine. An **emulator** is a full Android phone
running as a program on a computer. If ZOI broke it, nothing would be lost.

Claude wrote the tests and ran them on a computer in the cloud. The results are in REPORT.md. This is how it was done.

## The two kinds of test

| | Logic tests | Phone-level tests |
|---|---|---|
| **How many** | 60 | 25, plus 11 for the screens, setup and updating |
| **What they check** | The decisions: am I home, should this app be hidden, is it week 3? | What really happens on Android: does the app disappear and come back? |
| **What they need** | Just a computer | The emulator |
| **How long they take** | Seconds, once built | About 1 hour 45 minutes on this slow emulator |
| **Where they are** | `app/src/test/` | `e2e/zone_e2e.py` and `e2e/look_e2e.py` |

The logic tests find most mistakes quickly. The phone-level tests catch what they can't, like Android refusing to do what ZOI asks.

## The pretend phone

- **Phone:** a Pixel 6 shape running Android 17, the same version as my S26. It isn't a Samsung.
- **No screen:** it ran without a window. The script asked Android what was on screen instead of looking.
- **Slow:** the cloud computer couldn't speed the emulator up the usual way, so everything took many times longer than on a real phone.
- **The real Play Store:** the first emulator only had a placeholder, so the real one was added to its system files. That's how we found out that Android 17
  won't let ZOI suspend it.

### Stand-in apps

The emulator doesn't have TikTok or WhatsApp. `dummy/` builds nine tiny apps that use the real package names, which is all ZOI looks at. They stand in for
TikTok, Instagram, X, TikTok Studio, Chess, WhatsApp, a bank, a game and Firefox.

Each one saves a pretend login the first time it opens. If the login is still there after the app has been hidden and brought back, no data was lost.

### The lab build

Nobody can walk 200 metres or wait eight weeks for a test. So there are two builds of ZOI:

- **Real:** the one on my phone. It uses the real location, Wi-Fi and clock.
- **Lab:** the same rules, but the script can tell it things like "you're on home Wi-Fi", "you're 500 m away" or "skip forward 24 hours".

The code for this is in `app/src/lab/`. It's left out of the real build, so nobody can use it to cheat on my phone.

## How the script controls the phone

`e2e/zone_e2e.py` is a Python script. It talks to the emulator with **adb**, the tool Android developers use to send commands to a phone.
Each test has the same shape: set things up, do something, then check what Android says.

This is one of the real tests:

```python
def t1a_arrive_wifi_only():
    leave(); assert_out()                          # start away from home, with every app showing
    s = lab(wifi="home", metres="unknown")         # pretend home Wi-Fi connects, with no location
    check(s["inside"], "zone is off")              # ZOI should think I'm home
    assert_home()                                  # ask Android which apps can be opened
```

The last line matters most. It doesn't trust what ZOI says. It asks Android for the list of apps that can be opened and checks that the right ones are missing.

**The script refuses to run on a real phone.** The first thing it does is check that it's talking to an emulator.

## What was tested

| Tests | What happened |
|---|---|
| **1. Arriving** | By Wi-Fi only, by location only, and by both. The Play Store was opened at home three times, and ZOI had to close it every time. |
| **2. Turning things off** | Wi-Fi and location were turned off at home. The zone had to stay on. |
| **3. Leaving** | It had to wait two minutes, then bring back every app, login and the wallpaper. An app was also left open for a real 20 minutes to check the minutes were counted. |
| **4. Restarting** | The emulator was restarted at home and away. |
| **5 and 6. Fade out** | Eight weeks, using the test clock and made-up minutes. X was reinstalled to check it was removed again, and nothing outside the four apps could be removed. |
| **7. Crashing** | ZOI was crashed on purpose. Once, it had to carry on. Three times, it had to give everything back. |
| **8. Cheating** | Skipping the 24-hour wait, clearing ZOI's data, disabling it, uninstalling it and force-stopping it. |
| **8. Real senses** | The fake location and Wi-Fi were switched off. The emulator's own Wi-Fi and GPS were used, and ZOI had to notice arriving and leaving by itself. |
| **9. USB recovery** | With ZOI working, with its memory file broken on purpose, and with step 1 skipped. These go last because they remove ZOI. |

## Testing the download

The version people download has its own script, `e2e/easy_e2e.py`, and runs on three emulators: Android 8, 11 and 14. It works the same way, with the same stand-in apps and a lab build.

- **Setup is tapped through** like a person would, apart from Android's own permission pages.
- **The file people download** gets its own run, `easy_e2e.py signed`. It has no test shortcuts, so Wi-Fi, GPS and covering all have to work for real.

## What went wrong, and what it taught us

- **Passing tests aren't proof.** All 23 tests passed while ZOI still had a crash in its recovery. It showed up in ZOI's log, which nobody had asked the tests to
  check. It's fixed, and test 24 covers it.
- **Tests can be wrong too.** The eight-week test failed because an earlier test had used X for 20 minutes. ZOI rightly kept X, and the test hadn't expected that.
- **Emulators have their own problems.** Running two at once crashed the computer. Google's background services clashed with the added Play Store and slowed everything down, so they
  were switched off except where a test needed them.
- **After a fix, test everything again.** Version 1's 24 tests were rerun in one go. Version 2's 25 were finished in parts, as REPORT.md explains.

## What an emulator can't show

It isn't a Samsung, it has no real banking apps, and nobody carries it around. It can't show how ZOI handles Samsung's battery saving, how quickly it notices a real
front door, or whether a bank accepts the phone. The tests also skipped tapping through the setup screens. The full list is under "Not proven" in REPORT.md.

That's why SETUP.md has you prove the way out works, then hide only TikTok for the first day.

## Running the tests yourself

You need the Android SDK, Python 3, and an Android 17 emulator using the **Google APIs** image. That's the one that lets the script act as an administrator.

Start the emulator, then:

```
./gradlew :app:testRealDebugUnitTest
./gradlew :app:assembleLabDebug :dummy:assembleDebug
export ADB=/path/to/platform-tools/adb
python3 e2e/zone_e2e.py prepare
python3 e2e/zone_e2e.py run
```

- **To run some of them,** add the start of their names, like `run t1 t3a`. Run the `t9` tests last, because they remove ZOI. Then run `prepare` again.
- **Test `t1d` will fail** unless the emulator has the real Play Store. The Google APIs image doesn't come with it.
- **Results** are saved in `e2e/results.json`.

For the download, use a **Google APIs** emulator with Android 8 or newer:

```
./gradlew :easy:testLabDebugUnitTest :easy:assembleLabDebug :dummy:assembleDebug
APK=easy/build/outputs/apk/lab/debug/easy-lab-debug.apk python3 e2e/easy_e2e.py run
```
