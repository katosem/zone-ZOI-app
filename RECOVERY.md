# Removing Zone over USB

This removes Zone and brings back every hidden app. App data and logins are kept.
Apps on the Gone list were uninstalled, so reinstall those from the Play Store.
You don't need to factory reset.

## Before you start

You need your computer with `adb` (Android Platform Tools) and a USB cable.

1. On the phone, turn off Settings > Security and privacy > Auto Blocker.
2. Turn on Settings > Developer options > USB debugging. If Developer options is missing, tap
   Settings > About phone > Software information > Build number seven times.
3. Plug the phone in and accept the prompt on its screen.
4. Check that it's listed:

   ```
   adb devices
   ```

## 1. Ask Zone to put everything back

```
adb shell am broadcast --receiver-foreground -n app.zone/.RecoverReceiver
```

It should answer "Everything restored". This also restores your wallpaper. Give it a minute.
If it says anything else, or doesn't answer, carry on to step 2.

## 2. Take control away from Zone

```
adb shell dpm remove-active-admin app.zone/.ZoneAdmin
```

This works even if Zone is broken, and Android brings the hidden apps back itself.
If step 1 worked, this gives an error because there is nothing left to remove. That's fine.

## 3. Uninstall Zone

```
adb uninstall app.zone
```

## 4. Check

```
adb shell dpm list-owners
```

It should say there are no owners. Restart the phone, then look for your apps.

## If something is still wrong

- **Wallpaper is still grey:** set it again in Settings > Wallpaper and style.
- **Screen is still grey:** `adb shell settings put secure accessibility_display_daltonizer_enabled 0`
- **An app's icon moved:** it's in the app drawer. Android removes home screen icons when an app is hidden.
- **YouTube is missing and was on the Gone list:** step 1 or 2 brings it back, because it's built in and was only hidden.
- **Nothing above works:** back up, then factory reset. Zone never blocks this. Know your Google and Samsung
  passwords first, because the phone asks for them afterwards.
