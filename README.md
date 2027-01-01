# ZOI

**Put down the phone. Get back to doing the things you love.**

ZOI is an Android app that makes that easier. At home, the apps that distract you stop opening. When you leave, they work again.
Loosening a rule takes 24 hours. There's no instant unlock, because I'd use it.

![ZOI's first screen, choosing apps, being out, and a covered app at home](docs/standard.png)

## Get it

1. On an Android phone (8 or newer), download `zoi.apk` from the [latest release](https://github.com/katosem/zone-ZOI-app/releases/latest) and open it.
2. At home, tap **Set up ZOI** and follow the five steps. You choose every app yourself. Nothing is picked for you.
3. That's it. When you get home, those apps are covered by a page that says "Not at home." When you leave, they open again.

[EASY.md](EASY.md) has every step. If you get a warning or a greyed-out switch, see [Installing from GitHub](#installing-from-github). You can uninstall it like any app.

**It's new.** It passed its tests on emulators, which are pretend phones, and it's now running on its first real one. If something goes wrong,
[open an issue](https://github.com/katosem/zone-ZOI-app/issues) and say what phone you have.

## Installing from GitHub

ZOI isn't on the Play Store yet, so Android is more careful with it. Expect these two things:

1. **A warning that the file may be harmful.** Browsers can show this for any app file that isn't from a store. If you downloaded `zoi.apk` from
   [this repository's releases](https://github.com/katosem/zone-ZOI-app/releases/latest), choose **Download anyway** or **Keep**. If you got it anywhere else, delete it.
   If the download doesn't start, an ad blocker may be stopping it. Allow this page, or use another browser.
2. **A greyed-out switch during setup,** with "Restricted setting" or "Controlled by restricted setting". This can happen on Android 13 and newer. To fix it:
   1. Tap the grey switch once. Android says "App was denied access". Close that. **Don't skip this:** on the newest Android, the three dots in step 3 only appear afterwards.
   2. Open **Settings → Apps → ZOI**.
   3. Tap the three dots at the top right, then **Allow restricted settings**.
   4. Go back to ZOI and try the switch again.

You don't have to trust me on this: the code is all here, and ZOI has no internet access.

## Two versions

The one above is ZOI Standard. ZOI Strong is the one I use, and it's much harder to get out of.

| | ZOI Standard | ZOI Strong |
|---|---|---|
| **Who it's for** | Anyone who wants to try it | Me, and anyone willing to hand over their whole phone |
| **At home** | The apps you pick are covered by a page that says "Not at home." | Apps disappear, and nothing new can be installed |
| **Setting it up** | Five steps on the phone | A computer, and signing out of every account first |
| **Getting rid of it** | Uninstall it like any app | Only with a computer and a USB cable |
| **Android** | 8 or newer. Tested on emulators, and running on one real phone | 16 or newer. Used on a Galaxy S26 |
| **Over eight weeks, if switched on** | Covers TikTok, Instagram, X and YouTube everywhere | Uninstalls those four |
| **Where it is now** | New. [Download it here](https://github.com/katosem/zone-ZOI-app/releases/latest) | In use on my phone since 26 December 2026 |
| **Start here** | [EASY.md](EASY.md) | [SETUP.md](SETUP.md) |

On a phone, both are just called ZOI. Don't install both on one phone. Neither has internet access, accounts, ads or analytics.

[UPDATES.md](UPDATES.md) has every change since the first idea.

![ZOI when I'm out and when I'm home, in light and dark mode](docs/zoi.png)

The petri dish is the idea behind the name: a **zone of inhibition** is the clear ring round an antibiotic where nothing grows.
Home is in the middle, the colonies are the noise, and when I'm home the ring opens up.

## What ZOI Strong does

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

This describes ZOI Strong. ZOI Standard makes the same decisions about home, waiting and the eight weeks, but it covers apps instead of hiding them,
never uninstalls anything, and lets people allow social apps if they wait a day. [EASY.md](EASY.md) has the details.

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

It isn't cheat-proof. [CHEATS.md](CHEATS.md) lists every way round it I know of.

## Where it is now

- **ZOI Strong** is in use on one phone, my Galaxy S26, with the full rules on. It passed all its tests on an Android 17 emulator.
- **ZOI Standard** passed its tests on Android 8, 11 and 14 emulators. Version 1.1 only changed how apps are chosen, so the tests it affects were run again, on 8 and 14. **It's only been on one real phone,** so expect rough edges, mostly with battery savers.
- [REPORT.md](REPORT.md) has the results, and what an emulator can't prove.

**What's next**

1. Get ZOI Standard onto different people's phones, and fix what goes wrong.
2. Different colours for the petri dish, and a small fix to light and dark mode.
3. Put it on the Play Store, if people like it.

**Tried it?** [Open an issue](https://github.com/katosem/zone-ZOI-app/issues) and say what phone you have, what went wrong, and which app gets you the most.

## Before you try ZOI Strong

Most people want ZOI Standard. The strong one is a personal project, shared so you can read the code. Take these seriously if you want to run it:

- **It takes control of the whole phone.** Android only allows that after you sign out of every account on it, so back up first.
- **It has run on one real phone,** a Galaxy S26 on Android 17. Your banking apps may not accept a managed phone.
- **The app lists are mine.** Check `Catalog.kt`, because anything it doesn't recognise is hidden at home until you allow it.
- **You need to build it and sign it with your own key.** [SETUP.md](SETUP.md) covers the rest, but the certificate fingerprint in it is for my copy.
- **Read [RECOVERY.md](RECOVERY.md) first.** It's the way out.

## Which file to read

| File | What it's for |
|---|---|
| [EASY.md](EASY.md) | Installing and using ZOI Standard |
| [UPDATES.md](UPDATES.md) | What changed, newest first |
| [SETUP.md](SETUP.md) | Putting ZOI Strong on a phone, and undoing each step |
| [RECOVERY.md](RECOVERY.md) | Removing ZOI Strong over USB |
| [CHEATS.md](CHEATS.md) | Every known way round ZOI Strong |
| [TESTING.md](TESTING.md) | How it was tested on an emulator |
| [REPORT.md](REPORT.md) | Test results, and what an emulator can't prove |

## How the code fits together

ZOI Strong is in `app/src/main/kotlin/app/zone/`. Read it in this order. The first five make the decisions and have no Android code in them.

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
13. `Pages.kt`: the lists that pages are made of, shared with ZOI Standard
14. `Look.kt`: colours, and how text and switches move
15. `Dish.kt`: the petri dish and the grey wallpaper

Other folders:
- `app/src/real/`: the small part only the phone version has
- `app/src/lab/`: fake location and a test clock, for the emulator only
- `app/src/test/`: logic tests
- `dummy/`: stand-in apps for the emulator
- `e2e/zone_e2e.py`: the Python script that drives the emulator
- `e2e/look_e2e.py`: the same for the screens, and for installing an update over the first version
- `easy/`: ZOI Standard. `Easy.kt` is what it decides differently and `Watch.kt` covers the apps. It takes the files it shares from `app/` when it's built
- `e2e/easy_e2e.py`: the emulator tests for ZOI Standard

## Building and testing

```
./gradlew :app:testRealDebugUnitTest                   # logic tests
./gradlew :app:assembleRealRelease                     # the phone version, needs the signing key (see SETUP.md)
./gradlew :app:assembleLabDebug :dummy:assembleDebug   # the emulator version and stand-in apps
python3 e2e/zone_e2e.py prepare
python3 e2e/zone_e2e.py run

./gradlew :easy:testLabDebugUnitTest :easy:assembleLabDebug   # ZOI Standard's logic tests and emulator version
APK=easy/build/outputs/apk/lab/debug/easy-lab-debug.apk python3 e2e/easy_e2e.py run
./gradlew :easy:assembleRealRelease                    # the ZOI Standard file people download
```

The Python scripts refuse to run on anything but an emulator. The Play Store test needs an emulator with the real Play Store.

## Licence

ZOI is © 2026–2027 katosem, under the PolyForm Noncommercial License 1.0.0 ([LICENSE](LICENSE)). **It's free to use, change and share, but nobody else may sell it or make money from it.**
If you share it or your own version, pass on the licence and the copyright notice. It comes with no warranty. To use it commercially, ask me first.

The Hanken Grotesk font is used under the licence in [FONT-LICENSE.txt](FONT-LICENSE.txt). The name ZOI and its logo aren't part of the licence.
