# Test report

Android 17 emulator, stand-in apps, 26 December 2026. Not tested on a Samsung.

- Logic tests: 46 passed, 0 failed.
- Phone-level tests: 21 passed, 0 failed on the final build. 20 passed in one full run. The minutes test failed in that
  run because the emulator's lock screen was up. It passed on its own afterwards, with the test script fixed and the app unchanged.

## What you asked for

| Test | Result |
|---|---|
| 1. Arriving by Wi-Fi only, location only, both | Passed |
| 2. Wi-Fi or location turned off at home | Passed. Zone also turns location back on |
| 3. Leaving: apps, logins and wallpaper come back | Passed |
| 4. Restarting inside and outside the zone | Passed |
| 5. Eight weeks, including a reinstall | Passed. Used a test clock and fed-in minutes |
| 6. Nothing outside the four is removed | Passed |
| 7. Zone crashing, and USB recovery | Passed, including with Zone's memory file deliberately broken |

Also passed: the 24-hour and 7-day waits, cancelling, first-day mode, trying to clear, disable or uninstall Zone,
counting real minutes, and arriving and leaving with the emulator's own Wi-Fi and GPS.

## Problems the tests found, now fixed

1. Emergency alerts would have been hidden at home. They and other emergency apps are now protected.
2. An app allowed back after 7 days stayed hidden for good when reinstalled.
3. Zone crashed when Google Play services was unavailable.
4. After repeated crashes, Android's crash message could freeze Zone.
5. With Wi-Fi off, Zone could miss you coming home because it asked for too rough a location.
6. If one location reading failed as you left, Zone could take up to 15 minutes to try again.
7. After the first recovery step, Zone couldn't be uninstalled.
8. Switching the fade out off and on restarted the eight weeks.

## Not proven

**Not tested, or only partly**
- Chrome's block page. Android holds the right list of blocked sites for Chrome, but Chrome was too slow here to show a page.
- Google's geofence. It needs Google's Location Accuracy setting, which was off in the emulator. The fallback was tested instead,
  and took between 1 and 14 minutes to notice an untouched phone arriving with Wi-Fi off.
- Tapping through setup by hand: Set home, the wallpaper picker and Start. The tests set these directly.
- The greyscale switch.

**Only your S26 can show**
- Whether Samsung accepts the setup command once accounts are removed, and whether a reset is needed.
- Whether banking apps, Samsung Wallet and Secure Folder work on a managed phone.
- Whether One UI puts home screen icons back where they were. They probably move to the app drawer.
- Whether Samsung's battery saving delays Zone, and how much battery Zone uses.
- How quickly it notices home and leaving, and how accurate location is indoors.
- Whether One UI changes its colours with the wallpaper, or treats the lock screen differently.
- The exact names of Samsung's apps. You'll see the sorted list before anything is hidden.

Ways round Zone are in CHEATS.md.
