# Zone

**An Android app that makes my phone boring at home, so I pick it up less.**

When I get home, Zone hides my distracting apps and turns the wallpaper grey. When I leave, everything comes back.
Loosening a rule takes 24 hours. There's no instant unlock, because I'd use it.

## What we're doing, and why

I wanted to spend less time on my phone at home, and I don't think I'm the only one. I built Zone with Claude, for myself first,
to find out whether making the phone boring there actually helps.

**Where it is now**
- It's in use on one phone, my Galaxy S26, with the full rules on.
- It passed all its tests on an Android 17 emulator. REPORT.md says what that doesn't prove.
- Setting it up is hard. It needs a computer, and signing out of every account on the phone first.
- **It isn't ready for most people to install.** For now this is the code, not a download.

**What's next**
1. Keep using it, and fix what goes wrong.
2. Look for an easier way to set it up, ideally without signing out of accounts.
3. Test it on other people's phones.

**Would you use it?** Open an issue and say what phone you have and which app gets you the most.

## What it does

- **Knows when I'm home** from my home Wi-Fi or being within 100 m. It ends only when I'm over 200 m away and off that Wi-Fi for two minutes.
- **Hides distracting apps at home**, and blocks new installs. Calls, messages, Settings, banking and emergency apps stay.
- **Closes the Play Store at home** if I open it, but leaves it running in the background for banking apps.
- **Fades out TikTok, Instagram, X and YouTube** over eight weeks, least used first. It can never remove any other app.
- **Makes loosening slow.** Loosening a rule takes 24 hours and the Gone list takes 7 days. Tightening is instant.
- **Always has a way out.** A computer and a USB cable remove Zone and bring everything back. Three crashes in ten minutes do the same for the hidden apps and wallpaper.
- **Stays private.** It has no internet access, accounts, ads or analytics.

## Before you try it yourself

This is a personal project, shared so you can read the code. Take these seriously if you want to run it:

- **It takes control of the whole phone.** Android only allows that after you sign out of every account on it, so back up first.
- **It has run on one real phone,** a Galaxy S26 on Android 17. Your banking apps may not accept a managed phone.
- **The app lists are mine.** Check `Catalog.kt`, because anything it doesn't recognise is hidden at home until you allow it.
- **You need to build it and sign it with your own key.** SETUP.md covers the rest, but the certificate fingerprint in it is for my copy.
- **Read RECOVERY.md first.** It's the way out.

## Which file to read

| File | What it's for |
|---|---|
| SETUP.md | Putting Zone on the phone, and undoing each step |
| RECOVERY.md | Removing Zone over USB |
| CHEATS.md | Every known way round it |
| REPORT.md | Test results, and what an emulator can't prove |

## How the code fits together

Everything is in `app/src/main/kotlin/app/zone/`. Read it in this order. The first five make the decisions and have no Android code in them.

1. `ZoneLogic.kt`: am I home or out?
2. `Rules.kt`: the 24-hour and 7-day waits, and what counts as a failure
3. `FadeOut.kt`: the eight weeks
4. `Usage.kt`: counts minutes, carrying open sessions from one check to the next
5. `Catalog.kt`: which apps are visible, hidden or need checking
6. `Zone.kt`: runs each check, using the files above
7. `Enforcer.kt`: hides apps, removes the four, and changes the wallpaper and phone settings
8. `PlayGuard.kt`: closes the Play Store at home
9. `Background.kt`: listens for Wi-Fi changes, unlocks, restarts and crossing the edge of home
10. `PhoneEnv.kt`: reads the Wi-Fi name, location and app use
11. `Store.kt`: saves everything in one file on the phone
12. `Screens.kt` and `Dish.kt`: what you see

Other folders:
- `app/src/real/`: the small part only the phone version has
- `app/src/lab/`: fake location and a test clock, for the emulator only
- `app/src/test/`: logic tests
- `dummy/`: stand-in apps for the emulator
- `e2e/zone_e2e.py`: the Python script that drives the emulator

## Building and testing

```
./gradlew :app:testRealDebugUnitTest                   # logic tests
./gradlew :app:assembleRealRelease                     # the phone version, needs the signing key (see SETUP.md)
./gradlew :app:assembleLabDebug :dummy:assembleDebug   # the emulator version and stand-in apps
python3 e2e/zone_e2e.py prepare
python3 e2e/zone_e2e.py run
```

The Python script refuses to run on anything but an emulator. The Play Store test needs an emulator with the real Play Store.

## Updates

Newest first. All on 26 December 2026.

**Second version**
- Fixed: if only step 2 of the USB recovery was run, Zone crashed and could leave the grey wallpaper behind.
- Fixed: time was lost when an app stayed open across a whole check. Tested with 20, 60 and 120 minute sessions.
- Changed: the Play Store is no longer hidden at home. Android won't allow suspending it, so Zone closes it when it's opened.
- Added: a proper signing key, kept out of this repo. A release won't build without it.
- Added: SETUP.md.
- Added: phone-level tests for a real 20-minute session and for the real Play Store.

**First version, fixes made while testing**
- Emergency alerts and other emergency apps can never be hidden.
- An app allowed back after 7 days no longer stays hidden when it's reinstalled.
- Zone looks again if a location reading fails as I leave.
- Arriving with Wi-Fi off is noticed more reliably, using a precise location reading near home.
- If Google's geofence isn't available, Zone uses Android's own.
- Zone no longer crashes without Google Play services, or freezes behind Android's crash message.
- After stopping because of crashes, Zone tries again after an hour.
- Switching the fade out off and on no longer restarts the eight weeks.
- Minutes are recorded per day, not only per week.
- Zone can be uninstalled after the first recovery step.

**First version**
- Home detection, hiding, the rules and their waits, the fade out, the grey wallpaper, the screens and USB recovery.

## Licence

The Hanken Grotesk font is used under the licence in FONT-LICENSE.txt.
