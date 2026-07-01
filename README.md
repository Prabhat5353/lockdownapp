# EduTrack Lockdown

This repo contains two starting points:

- `android-app`: Android parental-control / lockdown app skeleton using Android Device Owner APIs.
- `api-server`: REST API that stores device policy, app usage, location samples, cell tower samples, and travel estimates.

Important Android limitation: disabling other apps, forcing kiosk mode, and silently controlling some device settings requires Device Owner enrollment. A normal Play Store app cannot fully lock down another Android phone.

Default parent/login/exit code: `999`.

## Run the API

```bash
cd api-server
npm start
```

The API listens on `http://localhost:8080` by default.

Set `EDUTRACK_API_KEY` in production. If unset, the development key is `dev-edutrack-key`.

## Android Device Owner Setup

For testing on a fresh device or emulator after installing the APK:

```bash
adb shell dpm set-device-owner com.edutrack.lockdown/.EduTrackDeviceAdminReceiver
```

Device owner setup usually requires a factory-reset device with no existing accounts.

## Build Android Without Android Studio

Use JDK 17 and Gradle 8.x. The old Ubuntu `gradle` package is usually too old for Android builds, and Java 26 is too new for this project.

Install JDK 17:

```bash
sudo apt update
sudo apt install openjdk-17-jdk unzip wget
```

Use JDK 17 for the current terminal:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export PATH="$JAVA_HOME/bin:$PATH"
java -version
```

Install a recent Gradle manually:

```bash
cd /tmp
wget https://services.gradle.org/distributions/gradle-8.10.2-bin.zip
sudo unzip -q gradle-8.10.2-bin.zip -d /opt
export PATH="/opt/gradle-8.10.2/bin:$PATH"
gradle --version
```

Then build:

```bash
cd /media/prabhat/y/edutrack/android-app
gradle assembleDebug
```

The APK will be at:

```text
android-app/app/build/outputs/apk/debug/app-debug.apk
```
# lockdownapp
