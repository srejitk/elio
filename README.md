<p align="center">
  <img src=".github/assets/icon.svg" width="128" height="128" alt="Elio app icon: a sun setting between two standing stones">
</p>

<h1 align="center">Elio</h1>

<p align="center">Android app that plans your day from the health data on your phone.</p>

Elio reads sleep, heart rate and activity from Health Connect. From those it works out how much activity to do today, when to have your last coffee and when to go to bed.

## Features

- **Now screen:** shows the next thing to do and the reason for it.
- **Activity target:** a number of points for the day, based on your recent activity and recovery.
- **Bedtime:** based on your sleep need and wake time, with a wind-down reminder.
- **Energy and caffeine:** log drinks to see an energy forecast and the latest time for coffee.
- **Water:** log water against a daily goal.
- **Sessions:** record workouts and meditations. A Bluetooth heart-rate strap adds live heart rate. Progress shows on the lock screen.
- **Trends:** sleep, recovery and activity over time.
- **Widgets:** today's plan, tonight's bedtime and coffee.
- **Backup:** export your data to a file and import it on another phone. The file is not encrypted.

## Privacy

No account, ads, analytics or crash reporting. The app has no internet permission, so it cannot upload your data.

If you allow it, Elio saves your sessions, strap heart rate, caffeine and water to Health Connect. Other apps you allow there can read them.

The [privacy page](PRIVACY.md) lists everything Elio reads and saves.

## Requirements

- Android 9 or later
- Health Connect
- A wearable whose app writes sleep and heart rate to Health Connect

Elio was developed with an Amazfit Helio Strap and the Zepp app. Other wearables should work, but some do not share every signal. The app tells you what is missing.

## Install

There is no release yet. When there is, you can download the APK from [Releases](https://github.com/srejitk/elio/releases), or add `https://github.com/srejitk/elio` to [Obtainium](https://github.com/ImranR98/Obtainium) to get updates.

Each APK has a `.sha256` file. To check a download, put both files in one folder and run:

```bash
sha256sum -c elio-*.apk.sha256        # Linux
shasum -a 256 -c elio-*.apk.sha256    # Mac
```

If it says "FAILED", download the APK again.

## Questions and problems

Open an [issue](https://github.com/srejitk/elio/issues). Issues are public, so leave out health data and backup files. For a security or privacy flaw, see [SECURITY.md](SECURITY.md). To work on the app, see [CONTRIBUTING.md](CONTRIBUTING.md).

## Not medical advice

Elio is not a medical device. Its plans are general wellness guidance from your own data. For anything about your health, talk to a doctor.

Elio is an independent project, not affiliated with or endorsed by Amazfit, Zepp Health or Google.

## Licence

Copyright (C) 2026 srejitk

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. It comes with no warranty. See [`LICENSE`](LICENSE).

The bundled Google Sans Flex font is under the [SIL Open Font License 1.1](licenses/GoogleSansFlex-OFL.txt).
