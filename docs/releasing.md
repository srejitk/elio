# Making a release

A release starts from a version tag. Pushing the tag tests, signs and publishes the app, and nothing after that asks again, so everything on this page happens before the tag.

You need the signing secrets in the repository's settings: `ELIO_KEYSTORE_B64` and `ELIO_KEYSTORE_PASSWORD`, plus `ELIO_KEY_ALIAS` and `ELIO_KEY_PASSWORD` if they differ. Keep a copy of the key outside GitHub. Without it, nobody can update the app they already have.

## Choose the version

Versions look like `1.4.2`. Raise the last number for fixes, the middle one for new features, and the first one when people have to do something to keep their data or settings.

Android also needs a build number that always goes up. It comes from the Release APK workflow's run count, so don't rename or replace `release.yml` without carrying the count over.

## A normal release

1. **Make a branch** from `main`, such as `release/1.4.0`. Only fixes for this release go on it.
2. **Write the notes.** Copy [`releases/TEMPLATE.md`](releases/TEMPLATE.md) to `releases/v1.4.0.md`. Read through the changes since the last tag, and give "Before you update" the most care.
3. **Check the documents.** If a permission, a Health Connect type, a notification or a widget changed, `PRIVACY.md` and the text in `fastlane/` must say so.
4. **Check the scans.** The latest CI, Emulator test and Security scan runs should be green. Start the security scan by hand if it is more than a few days old.
5. **Build it.** In Actions, open Release APK, choose Run workflow and pick the release branch. This publishes nothing. The signed APK is at the bottom of the finished run.
6. **Try it on a phone**, using the list below.
7. **Merge the branch into `main`** through a pull request.
8. **Tag it** on `main`, at the merged commit:

   ```bash
   git switch main && git pull
   git tag v1.4.0 && git push origin v1.4.0
   ```

9. **Look at the release page.** It should hold the notes, the APK and its `.sha256` file. Download the APK and check it as the README explains.

## Try it on a phone

Use a phone that already has the previous release, because updating is what most people will do.

- [ ] Export a backup first: You, Your data, Export. Copy the file off the phone.
- [ ] Install the APK over the old version. Android must offer to update, not to install a new app.
- [ ] The app opens on Now with today's sleep, and older days are still there in Trends.
- [ ] Settings, drinks and habits are as they were.
- [ ] Log a coffee, then undo it.
- [ ] Start a session, lock the phone, check the lock screen, then end the session.
- [ ] The widgets on the home screen still update.
- [ ] Try whatever this release changes, in light and dark.
- [ ] On a spare phone or an emulator, install it fresh, go through the first run and import the backup.

If any of these fails, fix it on the release branch and start again from step 5.

## An urgent fix

Use this when a released version loses data, crashes on opening or leaks something. The fix starts from the last release, so unfinished work on `main` stays out.

1. Make the branch from the tag, not from `main`:

   ```bash
   git fetch --tags
   git switch -c fix/1.4.1 v1.4.0
   ```

2. Make the smallest fix that works, with a test that fails without it.
3. Write `docs/releases/v1.4.1.md`. In "Before you update", say who is affected and whether they need to do anything.
4. Push the branch. Then run steps 5 and 6 above on it. The backup and the update over the old version are never skipped.
5. In Actions, run CI by hand on the branch, because a branch without a pull request isn't tested by itself.
6. Tag the branch itself: `git tag v1.4.1 && git push origin v1.4.1`.
7. Merge the branch into `main` straight away, so the next release has the fix too.

## If a release is bad

People can't go back to an older version without uninstalling, which deletes their data. So don't tell them to. Make an urgent fix with a higher version, and edit the bad release's notes to say what is wrong and that a fix is coming. If it damages data, also delete its APK from the release page.

## The weekly security scan

Every Monday, the Security scan workflow looks up each library in the release APK in the [OSV database](https://osv.dev). When it fails, the log names the library, the problem and the version that fixes it.

- If the app uses the library directly, raise its version in `gradle/libs.versions.toml`.
- If another library brings it in, add a line to `constraints` in `app/build.gradle.kts`, as for Guava.
- If the problem could affect people using the app, make an urgent fix.

GitHub pauses scheduled workflows in a public repository after 60 days without activity. The Actions page then shows a button to turn the scan back on.
