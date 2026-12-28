# Vedant AI Intelligence

Android-only Kotlin application.

## Project identity
- App name: **Vedant AI Intelligence**
- Android namespace/application ID: `com.vedant.aiintelligence`
- Minimum SDK: 26
- Target/compile SDK: 35
- Java: 17
- Gradle: 8.9
- Visual direction: Ganesh mark with navy and royal-gold styling.

## Migrated modules
The `android-app/` directory contains the migrated Android Gradle project, 37 Kotlin main-source files and 26 Kotlin regression-test files. It includes the assistant foundation, screen-capture/OCR service, encrypted preferences, math/science engines, game parsers, rules verification, prediction/result ledger and learning/calibration code.

## Build and test
A manual-only GitHub Actions workflow is available at `.github/workflows/android-validation.yml`. Open the repository's **Actions** tab, select **Vedant AI Intelligence Android validation**, then choose **Run workflow**.

The workflow runs JVM unit tests before assembling a debug APK. A source migration is not proof of a successful build; check the workflow result and artifact before installing.

## Important prediction limitation
The app must show **WAIT** whenever game/provider identity, live evidence or rules are not verified. Historical outcomes do not guarantee or reliably predict independent random-game results. The migrated source is not yet certified by a new CI build or physical-device test.

## Current status
See [docs/MIGRATION_STATUS.md](docs/MIGRATION_STATUS.md) for the exact migration and verification checklist.
