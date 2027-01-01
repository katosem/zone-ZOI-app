# ZOI

**An Android app that makes my phone boring at home, so I pick it up less.**

When I get home, ZOI hides my distracting apps and turns the wallpaper grey. When I leave, everything comes back.
Loosening a rule takes 24 hours. There's no instant unlock, because I'd use it.

![ZOI when I'm out and when I'm home, in light and dark mode](docs/zoi.png)

The petri dish is the idea behind the name: a **zone of inhibition** is the clear ring round an antibiotic where nothing grows.
Home is in the middle, the colonies are the noise, and when I'm home the ring opens up.

## What it does

- **At home:** hides distracting apps, blocks new installs, keeps the Play Store closed and turns the wallpaper grey.
- **When I leave:** brings everything back, still signed in.
- **Over eight weeks, if I turn it on:** removes TikTok, Instagram, X and YouTube for good, least used first.

## Why I made it

I wanted to spend less time on my phone at home, and I don't think I'm the only one. So I wanted my phone to be as uninteresting
as possible there, while still working as a phone: calls, messages, banking and maps all stay.

Two ideas shaped it:
- **The place decides, not me.** I don't have to remember to switch anything on. Getting home does it.
- **Changing my mind is slow.** Making it stricter is instant. Making it looser takes a day, so the urge has time to pass.

I built it with Claude, for myself first, to find out whether it actually helps.

## How it works

### 1. Working out whether I'm home

During setup I stand at home and tap **Set home**. ZOI saves that spot and the name of my Wi-Fi.

| | What it takes |
|---|---|
| **Arriving** | On my home Wi-Fi **or** within 100 m of home. Either one is enough. |
| **Leaving** | Off my home Wi-Fi **and** more than 200 m away, for two minutes. It needs both. |
| **Not sure** | Nothing changes. Turning Wi-Fi or location off at home doesn't end the zone. |

- **The gap between 100 m and 200 m is on purpose.** Location jumps around, and one line would keep switching the zone on and off.
- **A vague location doesn't count as leaving.** If the phone says I'm 250 m away but could be wrong by 100 m, I stay in the zone.
- **Fake locations are ignored.** A location from a spoofing app counts as "not sure".

It doesn't track me with GPS all the time. It checks when something happens: I unlock the phone, Wi-Fi connects or drops,
I cross the edge of home (a geofence), the phone restarts, or an app is installed. It also checks about every 15 minutes in case it missed something.

### 2. Hiding the apps

ZOI is the phone's **device owner**. That's the Android feature companies use to manage work phones, and it lets ZOI hide other apps.

A hidden app disappears and can't be opened, but it isn't uninstalled. Its data and logins stay, so it comes back as I left it.
Its home screen icon may move to the app drawer.

For each app, ZOI asks these questions in order and stops at the first answer:

1. Has it been removed for good by the fade out? **Hide it, everywhere.**
2. Does the phone need it, like Settings, calls, texts, the keyboard or emergency alerts? **Never hide it.**
3. Is it another browser, now that a website is blocked? **Hide it.** Only Chrome follows the block.
4. Am I out? **Show it.**
5. Is it on my list of apps to keep, and not a social app? **Show it.**
6. Anything else: **hide it.**

So a new app is hidden at home until I allow it, and the social apps ZOI knows about can't be put on the list at all.

At home, ZOI also blocks installing apps and sets a plain grey wallpaper. My own wallpaper comes back when I leave.

**The Play Store is different.** Banking apps use it in the background to check that the phone is genuine, so ZOI doesn't hide it.
Android wouldn't let ZOI lock it either, so ZOI looks once a second while I'm home with the screen on. If the Play Store is open, it goes back to the home screen.

### 3. Making it slow to undo

| Change | Wait |
|---|---|
| Hide another app, or make anything stricter | None |
| Allow an app, move home, or turn something off | 24 hours |
| Take an app off the Gone list | 7 days |

I can cancel while I wait. Asking again starts the wait over. The phone's clock is locked to automatic, so changing the time doesn't skip it.

### 4. Fading out the worst four

This part is optional. TikTok, Instagram, X and YouTube go for good over eight weeks:

- **Weeks 1 and 2:** ZOI only counts how long I use each one.
- **From week 3:** once a week, it looks for apps I used for under 15 minutes in each of the last two weeks. It removes the least used one.
- **Week 8:** any that are left go.

It then blocks that app's website in Chrome and hides the other browsers. If I reinstall the app, it's removed again.
Apps built into the phone can't be uninstalled, so they stay hidden instead. ZOI can't uninstall anything except these four.

### 5. Making sure I can't get stuck

- **ZOI never hides calls, texts, emergency apps or Settings,** and never blocks USB debugging or a factory reset.
- **There's a way out over USB.** A few commands from a computer remove ZOI and bring everything back, even if ZOI is broken.
- **If ZOI keeps crashing, it lets go.** Three crashes in ten minutes bring back the apps and wallpaper.
- **It writes down what it's about to hide before hiding it,** so a crash halfway through can't lose track of an app.
- **Everything stays on the phone.** ZOI has no internet permission, accounts, ads or analytics.

It isn't cheat-proof. CHEATS.md lists every way round it I know of.

## Where it is now

- It's in use on one phone, my Galaxy S26, with the full rules on.
- It passed all its tests on an Android 17 emulator. REPORT.md says what that doesn't prove.
- Setting it up is hard. It needs a computer, and signing out of every account on the phone first.
- **It isn't ready for most people to install.** For now this is the code, not a download.

**What's next**

1. Keep using it, and fix what goes wrong.
2. Look for an easier way to set it up, ideally without signing out of accounts.
3. Test it on other people's phones.

**Would you use it?** Open an issue and say what phone you have and which app gets you the most.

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
| SETUP.md | Putting ZOI on the phone, and undoing each step |
| RECOVERY.md | Removing ZOI over USB |
| CHEATS.md | Every known way round it |
| TESTING.md | How it was tested on an emulator |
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
12. `Screens.kt`: the pages, and what each control does
13. `Look.kt`: colours, and how text and switches move
14. `Dish.kt`: the petri dish and the grey wallpaper

Other folders:
- `app/src/real/`: the small part only the phone version has
- `app/src/lab/`: fake location and a test clock, for the emulator only
- `app/src/test/`: logic tests
- `dummy/`: stand-in apps for the emulator
- `e2e/zone_e2e.py`: the Python script that drives the emulator
- `e2e/look_e2e.py`: the same for the screens, and for installing an update over the first version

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

Newest first.

**ZOI, 31 December 2026**
- Changed: the name is now ZOI wherever you see it.
- New: the screens, the dish and the way they move. It installs over the old version and keeps all rules.
- New: dark mode. It follows the phone, and the button in the top corner overrides it.
- Changed: a looser rule now stops its switch halfway, with the time left. Tap it again to cancel.
- Changed: the grey wallpaper matches the new dish.
- Fixed: if the first location reading on the way home was slightly off, ZOI didn't look again. Now it does.

**Second version, 26 December 2026**
- Fixed: if only step 2 of the USB recovery was run, ZOI crashed and could leave the grey wallpaper behind.
- Fixed: time was lost when an app stayed open across a whole check. Tested with 20, 60 and 120 minute sessions.
- Changed: the Play Store is no longer hidden at home. Android won't allow suspending it, so ZOI closes it when it's opened.
- Added: a proper signing key, kept out of this repo. A release won't build without it.
- Added: SETUP.md.
- Added: phone-level tests for a real 20-minute session and for the real Play Store.

**First version, fixes made while testing**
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

**First version**
- Home detection, hiding, the rules and their waits, the fade out, the grey wallpaper, the screens and USB recovery.

## Licence

The Hanken Grotesk font is used under the licence in FONT-LICENSE.txt.
