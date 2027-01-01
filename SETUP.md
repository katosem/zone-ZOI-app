# Putting ZOI on your S26

For Android 17 (One UI 9). Do the steps in order. Each one says how to undo it.
Allow about two hours, at home, with the phone charged. You need a computer and a USB data cable.

**Do steps 1 to 4 first, then stop.** Nothing up to there changes how the phone works. Go on only once you've read
REPORT.md, your backup is confirmed, and you've OK'd the list of visible and hidden apps.

Commands are the same on Windows, Mac and Linux. On Windows, use `.\adb` instead of `adb` if it isn't found.

## 1. Back up

- [ ] **Everything:** use Samsung Smart Switch on your computer to back up the phone.
- [ ] **Photos:** check that they're in Google Photos, OneDrive or on the computer. Open a few to be sure.
- [ ] **WhatsApp:** Settings > Chats > Chat backup > Back up. Wait for it to finish. If the backup is encrypted, save its password or key.
- [ ] **Authenticator codes:** export or sync them to another device, and check that a code there works.
- [ ] **Google and Samsung:** know both passwords. Save each account's backup codes somewhere other than this phone.
      Check that two-step verification has a way in that doesn't need this phone.
- [ ] **Banking apps:** have your logins and card reader ready in case one asks you to register again.
- [ ] **Wallets:** have your cards to hand. Signing out can remove cards from Google Wallet and Samsung Wallet, so you may have to add them again.
- [ ] **Secure Folder:** move anything you need out of it. It has to be removed in step 5, which deletes what's inside.
- [ ] **Wallpaper:** save the picture you use now to your gallery. ZOI asks for it.
- [ ] **ZOI's signing key:** see "Your signing key" below.

*Undo:* nothing to undo.

## 2. Get the computer ready

1. Download Platform Tools from https://developer.android.com/tools/releases/platform-tools and unzip it.
2. Put `app-real-release.apk` in the same folder.
3. Open a terminal in that folder. On Windows, click the address bar, type `cmd` and press Enter.
4. Check that it works:

   ```
   adb version
   ```

*Undo:* delete the folder. Keep it while ZOI is installed, because recovery needs it.

## 3. Let the computer talk to the phone

1. Settings > Security and privacy > Auto Blocker > **Off**.
2. Settings > About phone > Software information. Tap **Build number** seven times.
3. Settings > Developer options > **USB debugging** on.
4. Plug the phone in, unlock it, and tap **Allow** on the prompt. Tick "Always allow from this computer", so recovery works later.
5. Check:

   ```
   adb devices
   ```

   It should show one line ending in `device`. `unauthorized` means the prompt on the phone is still waiting.

*Undo:* turn USB debugging off, then Developer options off, then Auto Blocker on.
Only do this after removing ZOI. While ZOI is installed, debugging is your way out.

## 4. Check your apps, then stop

This only reads. It lists every app you can open:

```
adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER
```

Also check for things that would block step 6. These only read too:

```
adb shell getprop ro.build.version.release
adb shell pm list users
adb shell dpm list-owners
adb shell dumpsys account
```

- The version should be `17`.
- There should be one user, number 0. A second one is Secure Folder, Dual Messenger or a work profile.
- There should be no owners. If there is one, stop. Another app or an employer controls the phone.
- In the last one, look only at the lines starting with `Account {`. Each is an account to sign out of. They show your email
  addresses, so don't post them anywhere.

**Stop here.** Share the app list, look through what will be visible and hidden, and OK it.

*Undo:* nothing to undo.

## 5. Sign out of every account

Android refuses to hand over control while any account is on the phone. You sign back in at step 9.
Signing out doesn't delete the account, or anything stored in it.

1. Remove Secure Folder: Settings > Security and privacy > More security settings > Secure Folder > More options > Uninstall.
2. Turn off Dual Messenger: Settings > Advanced features > Dual Messenger. Turn every app off.
3. Settings > Accounts and backup > Manage accounts. Open an account and tap **Remove account**.
   Start with the least important one, and sign back in and out of it once, so you know it works.
4. Do the rest, with Google and Samsung last. WhatsApp and similar apps may be listed too. Removing one there only stops
   contact syncing. Don't uninstall the app or clear its data.
5. Check that nothing is left:

   ```
   adb shell dumpsys account
   ```

   There should be no lines starting with `Account {`.

*Undo:* sign back in from the same screen. Set up Secure Folder and Dual Messenger again and put your files back.
Secure Folder may not be available while ZOI is in control.

## 6. Install ZOI and hand over control

```
adb install -t app-real-release.apk
adb shell dpm set-device-owner app.zone/.ZoneAdmin
```

The second should answer `Success: Device owner set to package app.zone/.ZoneAdmin`.

- **"already some accounts":** check step 5 again. If nothing is left, Android hasn't caught up yet: wait two minutes and
  try again, then restart the phone and try again. An emulator with no accounts gave this error for its first few minutes.
- **"already several users":** Secure Folder, Dual Messenger or a work profile is left.
- **"already provisioned" or anything else:** stop and ask. Don't factory reset.
- **Play Protect asks about the app:** choose to install it anyway. It's your own app, so Google doesn't know it.

Nothing is hidden yet.

*Undo:*

```
adb shell dpm remove-active-admin app.zone/.ZoneAdmin
adb uninstall app.zone
```

## 7. Give ZOI its permissions

So it can count minutes:

```
adb shell appops set app.zone GET_USAGE_STATS allow
```

Only if you want the optional greyscale:

```
adb shell pm grant app.zone android.permission.WRITE_SECURE_SETTINGS
```

ZOI gives itself location access. It has no internet access.

*Undo:*

```
adb shell appops set app.zone GET_USAGE_STATS default
adb shell pm revoke app.zone android.permission.WRITE_SECURE_SETTINGS
```

## 8. Prove the way out works

Do this now, before anything is hidden.

1. Run both undo commands from step 6. They should both say `Success`.
2. Check that nothing is in control:

   ```
   adb shell dpm list-owners
   ```

3. Do steps 6 and 7 again.

If the way out fails, stop there. Don't carry on to step 9.

## 9. Sign back in

1. Sign in to Google, then Samsung, then the rest, in Settings > Accounts and backup > Manage accounts.
2. Open each banking app, your authenticator, Google Wallet and Samsung Wallet. Check that they work.
3. **If a banking app refuses to run,** the phone being managed is the likely reason. Undo step 6 and sign in again.

*Undo:* sign out again.

## 10. Set up ZOI

At home, on your home Wi-Fi, open ZOI.

1. Tap **Home**, and check the Wi-Fi name it shows before you tap Set home.
2. Tap **Your wallpaper**, and choose the picture you saved.
3. Check that **Usage access** says On.
4. Tap **Apps to keep**, go through them against the list you OK'd, then tap Done.
5. Leave **First day** switched on. Only TikTok is then hidden, and the fade out stays off.
6. Tap **Start ZOI**. It appears once all four steps are ticked.

From here, loosening a rule takes 24 hours.

*Undo:* everything, using RECOVERY.md. Or one rule at a time under **Change a rule**, after 24 hours.

## 11. The first day

Only TikTok is hidden at home. Check that:

- [ ] TikTok goes when you're home and comes back when you leave, still signed in. Leaving takes at least two minutes.
- [ ] Your wallpaper comes back when you leave.
- [ ] You can make a call, get messages and open Settings.
- [ ] Your banking apps still work.
- [ ] Everything still works after restarting the phone once.

*Undo:* RECOVERY.md.

## 12. Turn on the rest

While out, open ZOI and tap **Change a rule**:

1. Tap **Use the full rules**. It's instant, and works the next time you're home.
2. Turn on **Fade out** when you want the eight weeks to start.

Back at home, open each banking app again. Then try the Play Store: it should close within a
second or two of opening. Android doesn't allow it to be locked properly, so you'll see it flash up first.

*Undo:* asking for fewer hidden apps or no fade out takes 24 hours. An app removed by the fade out can be
reinstalled after you take it off the Gone list, which takes 7 days. RECOVERY.md undoes everything at once.

## Updating ZOI later

Do it while you're out, because installs are blocked at home, even over USB. The new version must be signed with the same key.

```
adb install -r -t app-real-release.apk
```

## Your signing key

Android only accepts updates to ZOI that are signed with the same key. It's two files: `zone-release.jks`, which is the key,
and `keystore.properties`, which holds its password. They're not in this repo, and must never be.

**Back them up in two places:**
1. In your password manager. Attach the `.jks` file to an entry and save the password in the same entry.
2. On a USB stick kept at home, not with the phone.

Don't put them in GitHub, in a chat, or in a plain cloud folder. Anyone who has both can make an update that your phone accepts as ZOI.

**If you lose them,** nothing on the phone breaks, but you can't update ZOI. You would remove it with RECOVERY.md
and start again with a new key.

**To build it yourself,** put both files in a folder called `zone-signing` in your home folder, then:

```
./gradlew :app:assembleRealRelease
```

To check that an app is really yours, its SHA-256 certificate should be the one below:

```
apksigner verify --print-certs app-real-release.apk
e4fc54fe6ac9fb0d29757f9857d8d3792f9d2d13760430291f357bb7844a856c
```
