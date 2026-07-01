# Android Lockdown App Notes

The app includes:

- Parent code login and exit. Default code is `999`.
- Parent app picker for selecting allowed apps by app name instead of typing package names.
- Student launcher mode that only shows parent-approved apps.
- Parent-controlled Wi-Fi and brightness buttons in student mode.
- Device Owner lockdown using `DevicePolicyManager` and lock task mode.
- Kiosk launcher behavior using HOME/default launcher registration.
- Boot receiver that restarts monitoring and reopens lockdown after reboot.
- Device-owner restrictions for status bar, keyguard, safe boot, app uninstall, unknown sources, and factory reset.
- Allowed apps list by Android package name.
- Foreground telemetry upload service that sends usage, location, and device status to the EduTrack backend.
- App usage collection via Usage Access.
- Location and cell tower sample collection when location permissions are granted.
- Wi-Fi and brightness settings shortcuts.

## Required Parent Setup

1. Install the APK on a fresh Android device or emulator.
2. Set device owner:

   ```bash
   adb shell dpm set-device-owner com.edutrack.lockdown/.EduTrackDeviceAdminReceiver
   ```

3. Open the app and grant:
   - Location permission
   - Usage access
   - Write settings access if brightness control is needed
4. Enter the EduTrack backend API URL and API key.
   - Emulator backend URL: `http://10.0.2.2:5000`
   - Real phone on the same Wi-Fi: `http://YOUR_COMPUTER_IP:5000`
   - Default development API key: `dev-edutrack-key`
5. In the EduTrack parent portal, open `Parent > Lockdown`, choose the student, and press `Generate Pairing Code`.
6. Enter that pairing code in the Android app. The app claims the code from the EduTrack database, links itself to the selected student, and downloads the current policy.
7. During pairing, the backend returns a private per-device token. The Android app stores this token and uses it for future policy and telemetry requests.
8. In the parent portal, choose allowed apps, lockdown mode, screen-time limit, Wi-Fi, brightness, mobile-network, and calling options. The Android app syncs these settings from the backend.
9. Press `Set as default launcher` and choose `EduTrack Lockdown` as the Home app.
10. Press `Enter lockdown`.

The old standalone `:8080` bridge is not needed for parent control. The production flow is:

1. Parent portal writes pairing codes and policies to MongoDB through the EduTrack backend.
2. Android app calls the EduTrack backend on port `5000` and claims the pairing code.
3. Backend stores only a hash of the device token in MongoDB.
4. Android app uploads telemetry and location every 2 minutes using the device token.
5. Parent portal reads policy, usage, location, travel distance, and pairing status from the same database.

Do not connect the Android APK directly to MongoDB. Database credentials inside an APK can be extracted. Keep MongoDB access inside the EduTrack backend only.

For stronger SureLock-style behavior, make EduTrack Lockdown the default Home app when Android asks. On Device Owner devices, the app also registers itself as the persistent preferred Home activity while lockdown is enabled.

## Limitations

- Full SureLock-style lockdown is only possible when the app is Device Owner.
- Android does not allow a normal app to silently block the Home app chooser. Without Device Owner, the parent must choose EduTrack as the default Home app once.
- Android 10+ does not allow normal apps to silently toggle Wi-Fi. The app opens the official Wi-Fi panel/settings.
- Cell tower APIs provide tower identifiers, not direct coordinates. Travel distance is calculated from Android location samples.
- Background location collection requires the platform permission flow and may need extra handling before production release.
- Allowing Wi-Fi and brightness settings may expose some Android Settings screens. A production kiosk normally replaces those with OEM-specific APIs or a dedicated device management profile.
