# Elio privacy policy

Applies from the app's first public release.

Elio is an Android app that reads your health data on your phone and suggests what to do today. Your data stays on your phone. The app has no account, no ads, no analytics and no crash reporting, and it does not ask Android for internet access, so it cannot send your data anywhere by itself. The developer never receives it.

## What the app reads from Health Connect

Health Connect is Android's store for health data. The app reads only the types you allow, and you can change that at any time in Health Connect.

| Data | What it is used for |
| --- | --- |
| Sleep and sleep stages | Your sleep need, tonight's bedtime and your energy forecast |
| Heart rate | Turning effort into points and heart-rate zones |
| Heart rate variability, resting heart rate, breathing rate and blood oxygen | Seeing how recovered you are |
| Steps | Everyday movement |
| Exercise, including the title and notes that other apps attached | Counting workouts and recognising the activity |
| VO2 max | Your fitness trend |
| Height | Body measures, if you have not entered it in the app |
| Weight | Not used yet: the app goes by the weight you enter |
| Mindfulness sessions | Restoring meditations you recorded in this app |

Only sleep and heart rate are needed. If you refuse anything else, the app works without it.

Two further permissions change when the app can read:

- **Past data** lets it read records older than 30 days. It uses them to learn what is usual for you, and can go back as far as Health Connect does.
- **Background access** is optional. It lets the app check for new data about once an hour while it is closed, so the plan and notifications are current.

## What you enter

You enter your age, sex and weight, and can add your height, waist, sleep goal, water goal, drinks and reminder settings. The app also keeps what you log: drinks and their caffeine, water, energy check-ins, sessions, answers about missing nights, labels for parts of your day, and, if you answer the morning question, whether the day before had alcohol, a late meal, stress or late screens. It also keeps the plan it gave you each day, to show whether following it helped, and the time zones your phone has been in, so your nights stay on the right day.

## Heart rate over Bluetooth

If you allow Bluetooth, the app can read live heart rate from a strap during a session. You can also turn on all-day listening, which is off by default. The app looks only for devices that offer the standard heart-rate service. It remembers the Bluetooth address of the one it connects to, so it can reconnect.

On Android 11 and older, Android requires the location permission to search for Bluetooth devices. The app does not read or store your location.

## What the app writes to Health Connect

If you allow it, the app saves these to Health Connect:

| Data | What is saved |
| --- | --- |
| Exercise | Sessions you record: the activity, start and end |
| Mindfulness | Meditations you record. If your Health Connect does not support mindfulness, or you refuse it, they are saved as exercise |
| Heart rate | Readings from your Bluetooth strap during a session. All-day listening stays in the app |
| Nutrition | The caffeine in drinks you log: the amount and time |
| Hydration | Water you log: the amount and time |

The app can always read back what it saved there itself. After a reinstall, it uses this to restore your sessions and recent caffeine.

Any other app you have allowed to read those types can then see them. What those apps do with the data is covered by their own policies.

## Where your data is kept

The app keeps its records, and copies of what it needs from Health Connect, in its private storage on your phone. Android stops other apps from reading that storage. The app does not add encryption of its own; it relies on your phone's encryption and screen lock.

Some information appears outside the app:

- **Notifications** can show things like how long you slept or your bedtime. Android's settings control what shows on the lock screen.
- **A live session** shows its progress and heart rate on the lock screen, even when your phone hides other notifications' content. You can turn this off in Android's notification settings.
- **Home-screen widgets**, if you add them, show today's plan and points, tonight's bedtime with your last seven nights, and your caffeine timing. Anyone who sees your home screen can read them.
- **Backup files** are made only when you choose Export a backup. The file is not encrypted. It goes where you choose to save it, and if you pick a cloud folder, that service receives a copy.

The app opts out of Android's cloud backup. When you move to a new phone, some manufacturers' transfer tools may still copy the app's data directly from the old phone to the new one.

## Sharing

The developer does not collect, sell or share your data. No other company receives it from the app, except through the two routes you control: Health Connect and backup files.

Some buttons open another app or a web page, such as Google Play to install Health Connect. This happens only when you tap them, and no health data is passed along. The site you downloaded the app from has its own privacy policy.

## How long data is kept, and how to delete it

Data stays on your phone until you delete it.

- **One entry:** delete a drink, a water entry or a session in the app. The app also asks Health Connect to delete its copy.
- **Everything in the app:** uninstall it, or clear its storage in Android's settings.
- **What the app wrote to Health Connect:** uninstalling does not remove this. Open Health Connect and delete the app's data there.
- **Backup files:** delete them wherever you saved them.

The developer holds no copy, so there is nothing to request or erase on our side.

## Children

The app is not meant for children under 13, and asks for an age of 13 or over.

## Not medical advice

Elio is not a medical device. Its plans are general wellness guidance from your own data, not medical advice. For anything about your health, talk to a doctor.

## Changes and contact

If this policy changes, the new version will be published here with a new date, and its history will be visible in the app's public source code at https://github.com/srejitk/elio.

Questions: open an issue at https://github.com/srejitk/elio/issues. Issues are public, so please do not post health data. For something private, use **Report a vulnerability** on the repository's Security tab.
