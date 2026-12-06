# Project: DayTiles

## Purpose
Offline-first Android journal and visual planner.

## Stack
- Kotlin
- Jetpack Compose with Material 3
- Room / SQLite
- Coroutines and StateFlow
- Gradle Kotlin DSL

## Requirements
- Full-height monthly calendar
- Native sticker objects attached to dates
- Dedicated daily journal entries
- Checkable daily tasks
- Journal summaries, stickers, and tasks visible in month cells
- Fully offline operation
- No ads, subscriptions, or backend

## Development rules
- Prefer simple, maintainable architecture.
- Use one app module initially.
- Do not replace journal entries with calendar events.
- Keep journals, tasks, and stickers as separate data models.
- Preserve existing user data when changing schemas.
- Never introduce unnecessary external services.
- Do not modify unrelated files.

## Documentation language

- This `AGENTS.md` is the English-only agent guide. Other default documentation, including the root README and release notes, uses Simplified Chinese.
- English translations use `.en.md`; Hong Kong and Taiwan Traditional Chinese use `.zh_HK.md`, `.zh_TW.md`, or their regional directories.
- Maintain all four languages for every published version. GitHub Releases show Simplified Chinese first, with the other languages in expandable sections.
- Preserve the original version's feature scope, validation results, downloads, and limitations when translating. Keep original license text intact.

## Physical device safety and testing

- **Mandatory full backup.** Before any APK install, update, or removal on a physical phone, run `bash scripts/backup-phone-data.sh <serial>`. Verify that each installed DayTiles package has an APK backup and archived app data, including the database and any WAL, sticker files, and preferences present on the device. If a complete backup cannot be verified, stop. An empty database or a successful script exit without an app-data archive is not an exception.
- **Package isolation.** Keep `applicationIdSuffix = ".debug"` (`com.december172.daytiles.debug`) and `android.injected.androidTest.leaveApksInstalledAfterRun=true`. Agents must never install over, uninstall, clear, or replace the personal `com.december172.daytiles` package or its data on a physical phone. Never use `pm clear` or `adb uninstall` on a physical phone.
- **No real-phone testing by default.** An install request authorizes checking the install result and package metadata, not launching or testing the app. Only when the user explicitly asks for a real-phone check may an agent perform a necessary, non-destructive smoke check or device-specific diagnosis. Run full instrumentation/UI suites on an AVD only, explicitly targeting the emulator even if a phone is attached. Never run data-clearing tests on a phone.

## Agent APK workflow

### Debug build and install

1. Build with `./gradlew assembleDebug` and run the relevant unit tests, such as `./gradlew testDebugUnitTest`. Report failures before proceeding.
2. Inspect `app/build/outputs/apk/debug/app-debug.apk` with `apkanalyzer` or `aapt dump badging`. Confirm the package is exactly `com.december172.daytiles.debug`.
3. Install on a physical phone **only when the user explicitly asks**. Identify the intended device with `adb devices -l`; if uncertain or multiple phones are present, ask which one. Complete and verify the mandatory backup for that device first.
4. Use `adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk` for the in-place Debug update. Do not force a downgrade or remove an existing install to work around a signing error. Report the installed package/version and the backup location. Do not launch or test on the phone unless asked.

### Regular release preparation

1. Agents may build and sign a release APK using an already configured local signing key, or verify a signed APK the user provides. `assembleRelease` alone is unsigned unless release signing is configured. Do not request or record signing passwords in chat, source files, or logs, and never commit keystores or private backups.
2. Verify that the artifact uses `com.december172.daytiles`, has a higher `versionCode` than the installed regular app, and has the same signing certificate. Use `apksigner verify --print-certs` to compare it with the APK from a trusted release or the phone backup. Stop on a signing mismatch; do not generate a replacement key or ask the user to uninstall as a workaround.
3. Hand off the verified release APK for the user to approve **Update** in Android's installer after the required backup. Agents do not apply the regular update on physical hardware. Debug and regular app data remain separate.

## Verification
After changing Kotlin or Gradle code:
- Run `./gradlew assembleDebug`.
- Run relevant unit tests.
- Report build failures and unresolved issues.
- Do not claim features work without testing them.
