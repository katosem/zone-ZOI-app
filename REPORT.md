# Test report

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
