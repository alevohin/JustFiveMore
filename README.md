<p align="center"><img src="docs/images/icon.svg" width="88" alt=""></p>
<h1 align="center">Just Five More</h1>
<p align="center"><strong>A talking stopwatch for the moments when both hands are busy.</strong></p>
<p align="center">Android 8.0+ · Offline · Russian interface and voice · <a href="LICENSE">MIT</a> · <a href="README.ru.md">По-русски</a></p>

Give yourself five seconds to grab the bar. The countdown ends, the stopwatch starts, and a voice calls out every five seconds. With the phone in your pocket, a landing can stop the clock. For a plank or a wall sit, leave the phone within reach and stop it by hand.

<p align="center">
  <img src="docs/images/timer.png" width="23%" alt="Start dial with a five-second delay">
  <img src="docs/images/running.png" width="23%" alt="Elapsed time during a hold">
  <img src="docs/images/result.png" width="23%" alt="Save or discard the result">
  <img src="docs/images/week.png" width="23%" alt="Weekly chart with multiple attempts per day">
</p>

[Hear the countdown, encouragement and personal best announcement](docs/voice-demo.mp3) · 21-second MP3 with shortened gaps. Screenshots use sample workouts.

## Time a set

1. Drag the slider inside the dial to choose **0–10 seconds**. Tap the dial away from the slider to start. Zero starts immediately.
2. **Голос** toggles audio. The Russian voice counts down, signals the start and calls out elapsed time. Encouragement varies from 30 seconds onward. Beating your longest saved time gets a special cue. All exercises share one record.
3. **Автостоп** adjusts motion sensitivity. After a short still period, the accelerometer looks for a drop followed by a landing or three quick shakes. A gentle dismount may go undetected. Turn it off for exercises with continuous movement.
4. To stop manually, **hold the dial for 0.65 seconds**. The first touch sets the finish time. During the countdown this cancels the set. Allow notifications to use the same controls with the app in the background.
5. Tap **Да, сохранить** to save or **Нет** to discard. The prompt is spoken, but you answer on screen. **История** shows daily totals, a weekly chart and individual attempts. Tap the trash icon next to a set to delete it.

## Move to a new phone

Workout history lives in a local SQLite database. The app has no Internet or microphone permission, analytics or account sign-in. Voice clips ship with the APK.

- Open **История → Копия → Создать копию**. Choose a folder or Google Drive if available in Android's file picker. Your storage provider handles sign-in and uploads.
- The `.vis` file contains unencrypted start times and durations. Keep it private. When the provider grants persistent write access, saves and deletions update the file. Check **Проверить и обновить** and confirm the file is available before switching devices.
- On the new phone, choose **Открыть копию** and select that file. Attempts with the same start time and duration merge without duplicates. Use one phone for recording at a time. If the file changed elsewhere, reopen it to merge.

## Build and install

Use JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and Bash. Set `ANDROID_HOME` to your SDK directory or set `sdk.dir` in a local `local.properties`. The Gradle wrapper downloads build dependencies on first use. The voice model and Python are optional.

```bash
git clone https://github.com/alevohin/JustFiveMore.git
cd JustFiveMore
./tools/apk.sh debug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The script runs a clean build, unit tests, Android Lint and signature verification. The last command requires Android Platform Tools and a device with USB debugging enabled. You can also copy the APK to your phone and open it there. Debug builds install separately with their own history.

For a signed build, install OpenSSL and run `./tools/apk.sh release`. The output is `dist/JustFiveMore.apk`. The script reuses the original Vis signing files if present, or creates a key under `~/.local/share/just-five-more`. Set `JFM_KEYS` to an absolute directory outside the checkout to choose another location.

**Back up both `vis.p12` and `pass` privately.** Android requires the same signing key to update an existing installation. The release package retains `app.vis.timer` for upgrades from Vis. Export your history before uninstalling or changing signing keys.

## Contributing

See the [contribution guide](CONTRIBUTING.md) for testing, secret scans and voice generation. Please follow the [code of conduct](CODE_OF_CONDUCT.md) and [security reporting instructions](SECURITY.md).

[MIT license](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md)
