# Vedant AI Intelligence — Project Blueprint

Last reviewed: 2026-12-28
Repository: https://github.com/vedant7488/Vedant-AI-Intelligence
Branch: main

## 1. Project identity
- Android application: Vedant AI Intelligence
- Kotlin namespace/application ID: `com.vedant.aiintelligence`
- Compile/target SDK: 35
- Minimum SDK: 26
- Java: 17
- Gradle wrapper/build line: 8.9 (verify against wrapper files before changing)
- Branding: Ganesh mark; navy and royal-gold visual direction.

## 2. Repository layout
- `android-app/app/src/main/java/com/vedant/aiintelligence/` — Android activity, screen capture/OCR and analysis engines.
- `android-app/app/src/test/java/com/vedant/aiintelligence/` — JVM regression tests.
- `.github/workflows/android-validation.yml` — manual validation/build workflow.
- `docs/` — migration and quality-gate records.
- `update-server/` — Cloudflare Worker source migrated as a separate, not-yet-deployed service.

## 3. Functional areas carried forward from the source project
- Android app entry/UI and owner-facing flows.
- Screen capture using Android MediaProjection consent.
- OCR integration using Google ML Kit.
- Offline assistant and command-routing foundation.
- Mathematics, statistics, physics and chemistry calculation engines.
- Game screen parsing, game-rule verification, historical analysis, prediction/result formatting and learning/ledger modules.
- Encrypted preferences/journal and resource/risk/recovery utilities.
- Stock-analysis source modules retained as legacy capability; current product priority remains the agreed casino/game research and analysis scope.

Presence of source files does not by itself prove a feature is complete or device-tested. Use the quality gate and CI/device evidence.

## 4. Build and verification flow
1. Use the current Vedant Gradle project and manual validation workflow.
2. Run JVM unit tests before assembling the debug APK.
3. Verify package ID, version, APK size and checksum.
4. Install on the owner's phone and test permissions, screen capture/OCR and core flows.
5. Record CI and physical-device outcomes separately.

Do not copy old workflow files or the old scaffold ZIP blindly. The previous project recorded an Android SDK-location/AGP initialization failure; the new scaffold is intended to avoid carrying forward that environment-specific failure.

## 5. Prediction and research boundaries
- Research must prefer primary provider rulebooks, regulator documents and independent testing evidence.
- Store source, retrieval/verification date, provider, game variant and confidence.
- Distinguish verified rules, OCR observations, historical statistics and forecasts.
- Use WAIT when provider/variant/rules/live inputs are incomplete or ambiguous.
- Historical streaks do not establish a predictive edge in independent random outcomes.
- Never describe an unvalidated estimate as a guaranteed result or execute bets autonomously.

## 6. Auto-update service status
The Worker source under `update-server/` is a migrated deployment template only. It is not deployed, and app-side update discovery/download/signature verification/installation has not been proven integrated. Do not publish a release until signing identity, endpoint configuration, app-side verification and user-confirmed installation are implemented and tested.

## 7. Status discipline
A source commit is not a successful build. A successful build is not a successful phone test. Report each separately with run ID, commit, artifact size and test evidence.
