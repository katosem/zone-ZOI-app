# Test reports

ZOI Strong is first. ZOI Standard is at the end.

## ZOI Strong

**Everything passed on version 2, the new look, including all three USB recovery tests.**

Android 17 emulator with the real Play Store and stand-ins for the other apps, 31 December 2026 to 1 January 2027. Not tested on a Samsung.

| | Result |
|---|---|
| USB recovery when ZOI works | Passed |
| USB recovery when ZOI is broken | Passed |
| USB recovery with step 1 skipped | Passed |
| All phone-level tests, including those three | 25 passed |
| Screens, movement, light and dark, large text | 9 passed |
| Setup by tapping, from start to finish | Passed |
| Updating over version 1 | Passed. Control, home, rules, a waiting change, the fade out and minutes all stayed |
| Logic tests | 60 passed, 0 failed |

- **Not one single run.** The computer ran out of memory once and restarted once, so the phone-level tests were finished in parts. Nine of the 25
  ran just before the new look went in. The code they test hasn't changed since.
- **One test needed a second go.** Real Wi-Fi and GPS timed out when the emulator had only just started, then passed.
- These tests used the test build, which has the same rules but lets the script feed in locations and move the clock. The signed app got a shorter check:
  it installed over the signed version 1, kept control, opened without crashing, and was removed over USB.

## Found while making version 2

- If the first location reading on the way home was slightly off, ZOI didn't look again. The old version was still off after 4 minutes.
  The new one came on by itself after about a minute and a half.
- ZOI crashed if it was opened before it controlled the phone. Fixed, and setup now tests it.
- The Start ZOI button was below the edge of an S26-sized screen. Setup now scrolls to it.

## What you asked for

| Test | Result |
|---|---|
| 1. Arriving by Wi-Fi only, location only, both | Passed |
| 2. Wi-Fi or location turned off at home | Passed. ZOI also turns location back on |
| 3. Leaving: apps, logins and wallpaper come back | Passed |
| 4. Restarting inside and outside the zone | Passed |
| 5. Eight weeks, including a reinstall | Passed. Used a test clock and fed-in minutes |
| 6. Nothing outside the four is removed | Passed |
| 7. ZOI crashing, and USB recovery | Passed, including with ZOI's memory file deliberately broken |

Also passed: the 24-hour and 7-day waits, cancelling, first-day mode, trying to clear, disable or uninstall ZOI,
and arriving and leaving with the emulator's own Wi-Fi and GPS.

## The five fixes you asked for

1. **Minutes lost in long sessions: fixed.** 20, 60 and 120 minute sessions with checks every 15 minutes come out exact in the logic
   tests, from every starting point. On the emulator, an app left open for 1,204 seconds was counted as 1,212, with ZOI
   restarted partway through.
2. **Play Store: works, but not by suspending it.** Android 17 refuses, because the Play Store is also the phone's required
   install checker. ZOI closes it when it's opened at home instead. It was opened three times at home and closed every time,
   and it closed when already open on arriving. Its background process kept running, and the service banking apps use to check the phone was still available.
3. **Signing key: done.** It's kept out of git. A release won't build without it.
4. **SETUP.md: written.** Its Samsung menus and steps haven't been tried on a real S26.
5. **Every test rerun on Android 17: done,** including USB recovery.

## Problems found in this round

- The first version of the Play Store guard missed repeat opens while ZOI was busy hiding apps. It now works separately.
- If only step 2 of RECOVERY.md was run, ZOI crashed afterwards and could leave the grey wallpaper behind. All 23 tests passed with
  this bug still there. I found it in ZOI's log. It's fixed, and has its own test.
- Android can say there are still accounts on the phone for a few minutes when there are none. SETUP.md says what to do.

## Problems found in the first round, all fixed

1. Emergency alerts would have been hidden at home. They and other emergency apps are now protected.
2. An app allowed back after 7 days stayed hidden for good when reinstalled.
3. ZOI crashed when Google Play services was unavailable.
4. After repeated crashes, Android's crash message could freeze ZOI.
5. With Wi-Fi off, ZOI could miss you coming home because it asked for too rough a location.
6. If one location reading failed as you left, ZOI could take up to 15 minutes to try again.
7. After the first recovery step, ZOI couldn't be uninstalled.
8. Switching the fade out off and on restarted the eight weeks.

## Not proven

**Not tested, or only partly**
- Real banking apps. The Play Store service they use was available, but no bank's app was tried.
- Chrome's block page. Android holds the right list of blocked sites for Chrome, but Chrome was too slow here to show a page.
- Google's geofence. It doesn't work on this emulator, so the fallback was tested instead. Across all runs it took between 1 and 14
  minutes to notice an untouched phone arriving with Wi-Fi off.
- Two parts of setup: Android's own picture picker, and finding home with Set home. The test fills these in directly.
- Whether the phone really turns grey with Greyscale. The switch itself is tested.
- How smooth the movement is. The emulator is far too slow to show it.
- TalkBack read aloud. The labels and touch sizes are checked, but nobody has listened to it.
- The Play Store in One UI's pop-up view.

**Only your S26 can show**
- Whether Samsung accepts the setup command once accounts are removed.
- Whether banking apps, Google Wallet, Samsung Wallet and Secure Folder work on a managed phone.
- Whether One UI puts home screen icons back where they were. They probably move to the app drawer.
- Whether Samsung's battery saving delays ZOI, and how much battery ZOI uses. At home with the screen on, it now looks for the Play Store once a second.
- How quickly it notices home and leaving, and how accurate location is indoors.
- Whether One UI changes its colours with the wallpaper, or treats the lock screen differently.
- The exact names of Samsung's apps. You'll see the sorted list before anything is hidden.

Ways round ZOI are in CHEATS.md.

## ZOI Standard

**It passed its tests on Android 8, 11 and 14 emulators.** 1 January 2027. **Version 1.1 is now running on its first real phone,** which the owner set up and says works properly. No timings were taken, so treat that as a good sign and not a full test.

**Version 1.1** changed how apps are chosen, so these were run again and passed:
- **Android 14:** setup with nothing chosen in advance, covering, not being able to dismiss the cover, calls and Settings never covered, the 24-hour wait, and uninstalling.
- **Android 8, on the real download file:** setup, TikTok covered after 3 s at home on Wi-Fi, leaving noticed after 132 s, and TikTok opening again.
- **10 logic tests,** including that only chosen apps are covered.

**Version 1.2** changes only what setup does when Android greys out a switch. Checked on an Android 17 emulator, with ZOI installed the way a browser download is:
- Android showed "Controlled by Restricted Setting" and refused usage access, just as the first tester saw.
- App info had no three dots until the grey switch had been tapped once. After that, "Allow restricted settings" appeared.
- Following ZOI's new page from start to finish turned the switch on, and setup carried on.
- The 10 logic tests passed again.
- **Android 8, on the real download file:** setup, TikTok covered after 4 s at home on Wi-Fi, leaving noticed after 139 s, and TikTok opening again.

**Seen once, on Android 11:** ZOI closed itself twice when it was opened while the emulator was still starting and badly overloaded. Opening it took 20 to 30 seconds, and
Android allows 10 for its background part to start. Once the emulator had calmed down, the same start worked. A real phone should open it in a second or two, but a very slow one is worth watching.

Everything below is from 1.0. Home detection, restarting and counting minutes haven't changed since, so those weren't repeated.

| | Android 8 | Android 11 | Android 14 |
|---|---|---|---|
| Setup by tapping, start to finish | Passed | Passed | Passed |
| A blocked app is covered after | 2 to 4 s | 4 to 6 s | 2 to 8 s |
| Starts again by itself after a restart, and covers after | 3 s | 11 s | 14 s |
| Noticed arriving, by GPS only | 35 s | 31 s | 124 s |
| Noticed leaving, by GPS only (2 minutes of it is the wait) | 146 s | 132 s | 217 s |
| A minute in X was counted as | 63 s | 61 s | 63 s |

The other tests check that calls and Settings are never covered, the cover can't be dismissed, allowing an app takes a day, ZOI says when a permission is missing,
and uninstalling puts everything right. Its 9 logic tests passed too.

- **Not one single run.** The tests were finished in parts, and a few small fixes went in between. Most failures along the way were the tests' own mistakes.
- **These emulators are very slow,** so a real phone should be quicker. The permission pages are Android's own, so the script switched those on directly.
- **Google's location service was off,** because it swamped the emulators. ZOI used Android's own, which phones without Google have to do anyway.

**The 1.0 download file** got its own run on Android 8, with nothing pretended: setup, TikTok covered after 3 s at home on Wi-Fi, leaving noticed after 141 s, and TikTok
opening again. On Android 14 it was only installed and opened.

**Found and fixed while testing:** on Android 8 and 11, ZOI could keep using an old position for ever, so without Wi-Fi it noticed leaving very late or not at all.

**Not proven:** battery use, battery savers on Samsung, Xiaomi, Oppo and OnePlus, and the covering itself on Android 15 and newer emulators.

**The strong version after sharing its code with ZOI Standard:** setup and all 9 screen tests passed again. The 25 phone-level tests above were run before that and not repeated. The signed 2.0 file dates from before the sharing too.
