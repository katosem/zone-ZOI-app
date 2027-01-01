# Change log

Every change to ZOI since the first idea, newest first. README.md says what it is now. Every change from here on gets a line in this file.

## Planned for the next update

- Different colours for the petri dish.
- Light and dark: after someone taps the sun or moon button, ZOI stops following the phone. Switching back to match the phone should make it follow again.

## ZOI Standard 1.2, 1 January 2027

From the first person to install it from GitHub, who got stuck in setup.

- Added: when Android greys out a switch during setup, ZOI now fills the page with the fix and a button straight to its App info. Before, it was one small line that was easy to miss.
- Found while testing: on Android 17, "Allow restricted settings" doesn't exist until the grey switch has been tapped once. ZOI and the guides now say to do that first.
- Added: setup says what to do about a grey switch before you meet one.
- Added to the README and EASY.md: what to expect when installing from GitHub, including the "harmful file" warning and the greyed-out switch.
- 1.1 is now running on its first real phone.

## Licence, 1 January 2027

- Added: PolyForm Noncommercial 1.0.0. ZOI is free to use, change and share, but nobody else may sell it. It was GPL-3.0 for parts of the same day.

## ZOI Standard 1.1, 1 January 2027

Made by thinking about the person installing it. 1.0 had already switched TikTok, Instagram, games and others off for them.

- Changed: **nothing is chosen for you.** You pick every app you want covered, and setup can't finish until you've picked at least one.
- Changed: a switch that's on now means "cover this app". It used to mean "let this app open".
- Changed: common distractions are only listed first, so they're quick to find.
- Changed: apps you install later open normally until you add them. Before, they were covered automatically. An app you chose stays covered if you delete it and
  install it again.
- Changed: setup steps 4 and 5 had nearly the same name. They're now "Let ZOI cover apps" and "Choose your apps".
- Changed: the app is called just ZOI on people's phones and in its guide. When both versions need telling apart, this one is ZOI Standard and the other is ZOI Strong.
- New catchphrase: "Put down the phone. Get back to doing the things you love." It's on the first screen too.
- 1.0's download was taken down the same day it went up.

## Two versions, 1 January 2027

The biggest change so far. ZOI used to be one app that only worked on my phone. Now there are two.

**New: ZOI Standard 1.0,** for anyone with Android 8 or newer.
- No computer and no signing out of accounts. Setup is five steps on the phone.
- It covers distracting apps at home instead of hiding them. The usual ones were already picked, which 1.1 changed.
- The same look, home detection, 24-hour wait and fade out as the strong version.
- It can be uninstalled like any other app. That makes it easier to give up on, and safer to try.
- Fixed before release: a slow phone could report an opened app late, and ZOI missed it.
- Fixed before release: on Android 8 and 11, ZOI could keep using an old position, so without Wi-Fi it noticed leaving very late or not at all.

**ZOI Strong** stays at 2.0 and keeps all its rules. Nothing needs reinstalling.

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
- Fixed: ZOI crashed if it was opened before it controlled the phone.
- Fixed: the Start ZOI button was below the edge of the screen. Setup now scrolls to it.
- Fixed: Back and the light/dark button sat too close to the status bar.

## On a real phone, 26 December 2026

- The strong version went onto my Galaxy S26, and later got the full rules.

## Second version, 26 December 2026

- Fixed: if only step 2 of the USB recovery was run, ZOI crashed and could leave the grey wallpaper behind.
- Fixed: time was lost when an app stayed open across a whole check. Tested with 20, 60 and 120 minute sessions.
- Changed: the Play Store is no longer hidden at home. Android won't allow suspending it, so ZOI closes it when it's opened.
- Added: a proper signing key, kept out of this repo. A release won't build without it.
- Added: SETUP.md.
- Added: phone-level tests for a real 20-minute session and for the real Play Store.

## First version, fixes made while testing, 26 December 2026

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

## First version, 26 December 2026

- Home detection, hiding, the rules and their waits, the fade out, the grey wallpaper, the screens and USB recovery.
- Tested only on an emulator. It didn't go near a real phone until every test had passed.

## The first idea, 25 December 2026

An app called Zone, for one phone, that makes it as boring as possible at home. What was decided then, and still holds:

- **The place decides.** It starts within 100 m of home or on home Wi-Fi. It ends more than 200 m away and off that Wi-Fi for two minutes.
- **Stricter is instant, looser takes 24 hours,** and there's no instant unlock.
- **The fade out** covers only TikTok, Instagram, X and YouTube, over eight weeks.
- **Safety first.** It never blocks emergency calls, Settings or system apps, and there's always a way out.
- **Everything stays on the phone.** No accounts, analytics or ads, and no streaks, scores or badges.
