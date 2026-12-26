# Zone

Hides distracting apps while you're at home, using Android's device owner mode.

- `app/src/main/kotlin/app/zone/`: the app. Start with these, which hold every decision and have no Android code in them:
  - `ZoneLogic.kt`: when the zone turns on and off
  - `Rules.kt`: the 24-hour and 7-day waits, and what counts as a failure
  - `FadeOut.kt`: the eight weeks
  - `Usage.kt`: counts minutes, carrying open sessions from one check to the next
  - `Catalog.kt`: which apps are visible, hidden or need checking
- `Enforcer.kt` is the only file that changes the phone. `Zone.kt` runs the checks. `Background.kt` listens for events.
- `PlayGuard.kt` closes the Play Store at home, because Android won't let an app suspend it.
- `app/src/lab/`: fake location and the test clock. Emulator build only.
- `app/src/real/`: the version for the phone.
- `dummy/`: small stand-in apps for the emulator.
- `e2e/zone_e2e.py`: drives the emulator and runs the phone-level tests.

```
./gradlew :app:testRealDebugUnitTest      # logic tests
./gradlew :app:assembleRealRelease        # the phone version. Needs the signing key, see SETUP.md
./gradlew :app:assembleLabDebug :dummy:assembleDebug
python3 e2e/zone_e2e.py prepare           # emulator only
python3 e2e/zone_e2e.py run
```

The tests refuse to run on anything but an emulator. See SETUP.md to put Zone on the phone, RECOVERY.md to remove it, and CHEATS.md for known ways round it.
Hanken Grotesk is used under the licence in FONT-LICENSE.txt.
