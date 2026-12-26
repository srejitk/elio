# Contributing to Elio

Bug reports, device reports and pull requests are welcome. For a new feature, open an issue first so we can agree on it before you build it.

## What fits

Elio plans the day from data that stays on your phone, and shows the reasons. Changes that will not be accepted:

- internet access, accounts, cloud sync, ads, analytics or crash reporting
- a combined 0 to 100 health score, streaks, or alarming red states
- wording that diagnoses or gives medical advice
- code or knowledge taken from decompiling another company's app

## Reporting a problem

Open an issue with your phone, its Android version, the app version, your wearable, and the app that writes its data to Health Connect. Say what you expected and what happened.

**Issues are public.** Remove health data from screenshots and logs, and never attach a backup file: it holds your full history and is not encrypted. Report a security or privacy flaw privately, as [`SECURITY.md`](SECURITY.md) explains.

## Build it

You need JDK 17 and the Android SDK with platform 37.1 and build-tools 37.0.0. Android Studio can install both SDK parts.

```bash
git clone https://github.com/srejitk/elio.git
cd elio
./gradlew :app:assembleDebug
./gradlew :app:installDebug -Pelio.cloud   # installs beside a released copy, not over it
```

You do not need a signing key. A release build without one is unsigned. [`docs/releasing.md`](docs/releasing.md) covers how a release is made.

The debug build writes extra diagnostics, including when your latest heart rate and steps were recorded, to the phone's log. Check a debug log before sharing it.

## Find your way around

| Place | What it holds |
| --- | --- |
| `engine/` | The calculations: sleep, recovery, load, caffeine and energy. Plain Kotlin with no Android code. |
| `app/.../data/` | Health Connect, the Room database, sync and backup |
| `app/.../ui/state/` | Builders that turn data into the words and numbers on screen |
| `app/.../ui/screens/` and `ui/components/` | Compose screens and shared parts |
| `app/.../ble/` and `session/` | The heart-rate strap and live sessions |
| `app/.../notify/` and `widget/` | Notifications and the home-screen widgets |
| `app/.../ui/theme/` | Colours, type and motion. Screens use these, never a raw colour. |

## Rules for changes

- **Time:** engine code receives the time and time zone as arguments and never reads the clock itself.
- **Numbers:** a new constant in the engine needs a source in a comment, or a comment saying it is a choice.
- **Missing data:** many wearables lack some signals. Say that something is unavailable; never show a guess as a measurement.
- **Logs:** never log a health value, or a title or note from another app. `Diag` logs what failed and the error type only.
- **Database:** a schema change needs a migration, the exported schema file in `app/schemas/`, and a case in `MigrationTest`. Existing data must survive.
- **Permissions:** a new permission needs a reason in the pull request and an update to `PRIVACY.md`. A new Health Connect type also goes in `HEALTH_CONNECT_USES`, which the first run and the Health Connect page show.

## Add support for a wearable

Most wearables need no code, because the app reads what any app writes to Health Connect. If yours looks wrong:

1. In Health Connect, check that the wearable's app is writing the data.
2. If an activity has the wrong name, look at `HcMappers.activityOf`. To show the app's proper name, add it to `APP_NAMES` in the same file.
3. If the app picks the wrong source when two overlap, look at `HcMappers.preferZepp`, `mergeHr` and `dedupe`.
4. Add a case to `HcMappersTest` with made-up values, not your own records.

To read a new type of data:

1. Add a method to the `HealthSource` interface in `Contracts.kt`, with a default that returns nothing.
2. Implement it in `HealthConnectSource`, and add the permission there and in `AndroidManifest.xml`. Make it optional unless the app cannot work without it.
3. If you store it, add it to `Store`, `RoomStore` **and** `MainSafeStore`. The interface has defaults, so a method missing from `MainSafeStore` still compiles and silently loses the data.
4. Test what happens when the data is absent and when the permission is refused.

## Before you open a pull request

Run what CI runs:

```bash
./gradlew spotlessApply
./gradlew spotlessCheck :engine:test :app:testDebugUnitTest lintDebug
./gradlew :engine:test :app:testDebugUnitTest -Pelio.testAbroad   # the same tests on a German phone in Kathmandu
```

The app's words are English on every phone, so a number with a decimal goes through `Format.oneDecimal`, never a bare `"%.1f".format(...)`. In a test, write a screen size as `@Config(qualifiers = "+w390dp-h844dp")`: without the plus sign it switches the language back to English.

Keep each pull request to one change. Say what a user will notice and how you tested it, and include light and dark screenshots for anything visible. Add a test that fails without your change where you can.

## Licence

The project is licensed under the GNU General Public License, version 3 or any later version (GPL-3.0-or-later). The full text is in [`LICENSE`](LICENSE). By contributing, you agree that your contribution is under the same licence and confirm that you have the right to submit it. If a tool or another project supplied part of it, say so in the pull request.
