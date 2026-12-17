# Contributing to Just Five More

Issues and pull requests in English or Russian are welcome. For a larger change, open an issue first so we can discuss how it affects someone exercising without looking at the screen.

## Local checks

Follow the [build instructions](README.md#build-and-install) and install [Gitleaks](https://github.com/gitleaks/gitleaks/releases/tag/v8.30.1) 8.30.1 or later on your PATH. From the repository root, run

```bash
./tools/apk.sh debug
./tools/check-secrets.sh
```

The first command runs unit tests and Android Lint, builds a debug APK and verifies its signature. For a faster test cycle use `./gradlew :app:testDebugUnitTest`. The second command checks tracked paths, staged changes and Git history. Stage the files you intend to contribute before scanning. Keep signing keys, local SDK settings and personal backups outside Git.

## What to test

- Add regression tests for changes to timing, motion detection, speech or the backup format. The JVM tests live in [app/src/test](app/src/test/java/app/vis/timer).
- For a UI change include a screenshot with sample data. Try both zero delay and a countdown, then check manual stop, save, discard and deletion.
- For sensor changes, describe the phone, pocket position and sensitivity. Test both a gentle dismount and a deliberate shake on a physical phone.
- For storage changes, import a test backup twice and check that the second import adds no duplicates. Avoid sharing actual training records.

Keep each pull request focused. Describe what changed, how you tested it and any device-specific limitations. Contributions are licensed under the [project MIT license](LICENSE).

## Optional voice generation

The APK uses checked-in 24 kHz mono signed 16-bit little-endian PCM. Edit [tools/voice.py](tools/voice.py) for wording or stress. A `+` immediately before a vowel marks stress. Keep the clip IDs in sync with [Speech.java](app/src/main/java/app/vis/timer/Speech.java).

Use a separate Python environment with PyTorch and NumPy. The bundled audio was generated with PyTorch 2.15.0 and NumPy 2.5.5 using Silero's `ru_ekaterina` voice. Download the [CIS base model](https://models.silero.ai/models/tts/ru/v5_cis_base.pt) outside the repository. Torch packages can run code. The generator verifies the pinned SHA-256 digest before loading the model.

```bash
python3 -m venv .venv
.venv/bin/python -m pip install torch==2.15.0 numpy==2.5.5
.venv/bin/python tools/voice.py "$HOME/Downloads/v5_cis_base.pt" 40 at30_0
./gradlew :app:testDebugUnitTest
```

Omit the clip IDs to regenerate all prompts. Listen to the changed clips on a phone and check the pauses around five-second marks. See [third-party notices](THIRD_PARTY_NOTICES.md) for attribution.
