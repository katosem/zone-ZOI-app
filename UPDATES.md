# Updates

What changed in ZOI, newest first. README.md says what it is now.

## Two versions, 1 January 2027

The biggest change so far. ZOI used to be one app that only worked on my phone. Now there are two.

**New: ZOI Easy 1.0,** for anyone with Android 8 or newer.
- No computer and no signing out of accounts. Setup is five steps on the phone.
- It covers distracting apps at home instead of hiding them, and people choose which ones.
- The same look, home detection, 24-hour wait and fade out as the strong version.
- It can be uninstalled like any other app. That makes it easier to give up on, and safer to try.

**ZOI, the strong version,** stays at 2.0 and keeps all its rules. Nothing needs reinstalling.

**Both**
- Fixed: Netflix was treated as a useful app, because "tfl" (Transport for London) is inside its name. It's fixed in the code for both,
  but the 2.0 file was built before that. There it only affects the setup list.
- Changed: both are built from the same files for the rules, home detection, fade out and design, so a fix in one reaches the other.

## ZOI 2.0, 31 December 2026

- Changed: the name is now ZOI wherever you see it.
- New: the screens, the dish and the way they move. It installs over the old version and keeps all rules.
- New: dark mode. It follows the phone, and the button in the top corner overrides it.
- Changed: a looser rule now stops its switch halfway, with the time left. Tap it again to cancel.
- Changed: the grey wallpaper matches the new dish.
- Fixed: if the first location reading on the way home was slightly off, ZOI didn't look again. Now it does.

## Second version, 26 December 2026

- Fixed: if only step 2 of the USB recovery was run, ZOI crashed and could leave the grey wallpaper behind.
- Fixed: time was lost when an app stayed open across a whole check. Tested with 20, 60 and 120 minute sessions.
- Changed: the Play Store is no longer hidden at home. Android won't allow suspending it, so ZOI closes it when it's opened.
- Added: a proper signing key, kept out of this repo. A release won't build without it.
- Added: SETUP.md.
- Added: phone-level tests for a real 20-minute session and for the real Play Store.

## First version, fixes made while testing

- Emergency alerts and other emergency apps can never be hidden.
- An app allowed back after 7 days no longer stays hidden when it's reinstalled.
- ZOI looks again if a location reading fails as I leave.
- Arriving with Wi-Fi off is noticed more reliably, using a precise location reading near home.
- If Google's geofence isn't available, ZOI uses Android's own.
- ZOI no longer crashes without Google Play services, or freezes behind Android's crash message.
- After stopping because of crashes, ZOI tries again after an hour.
- Switching the fade out off and on no longer restarts the eight weeks.
- Minutes are recorded per day, not only per week.
- ZOI can be uninstalled after the first recovery step.

## First version

- Home detection, hiding, the rules and their waits, the fade out, the grey wallpaper, the screens and USB recovery.
