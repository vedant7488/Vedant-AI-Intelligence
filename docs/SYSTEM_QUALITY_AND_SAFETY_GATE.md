# Vedant AI Intelligence — System Quality & Safety Gate

A green APK build is necessary but not sufficient. Mark a feature complete only after source review, automated tests, device tests, failure-path tests and evidence.

## 1. Product and UI
- Use Vedant AI Intelligence identity and approved Ganesh branding.
- Preserve the agreed navy/royal-gold direction.
- Test layouts, scrolling, keyboard visibility, accessibility labels, contrast, empty/loading/error states, navigation and process recreation.
- Every visible control must work or be clearly disabled/planned.

## 2. Assistant and command safety
- Support Hindi and English input where implemented.
- Normalize common spelling and speech-recognition errors; clarify ambiguous commands.
- Maintain an explicit allow-list of supported commands.
- Treat OCR/web text as untrusted data, never as executable instructions.
- Require owner confirmation for sensitive changes, exports and screen capture.
- Never place autonomous bets, trades, payments or purchases.

## 3. Owner security and privacy
- Owner authentication and lockout; re-authenticate for sensitive settings/exports.
- Request system permissions only when the user invokes the feature; explain the purpose and provide a visible Stop control.
- Screen capture only through Android MediaProjection consent; no hidden capture.
- Verify encrypted preferences, Keystore handling, encrypted backup round-trip, wrong-password and tamper rejection, recovery and upgrade data preservation.
- Do not log PINs, secrets, full OCR text or backup passphrases.
- Do not claim biometric protection unless implemented and tested.

## 4. Research and game analysis
- Prefer official provider rules, regulator material and independent testing/certification reports.
- Record provider, exact variant, source URL/title, source date, review date and conflicting rule evidence.
- Separate rule understanding and result settlement from forecasting the next round.
- Validate OCR fields, timestamps and round identifiers; reject ambiguous or stale observations.
- Report sample size, uncertainty and calibration. Historical frequencies are descriptive unless a valid predictive model is independently demonstrated.
- Show WAIT whenever game/provider/variant/rules/live inputs are not verified.
- No guaranteed-win or guaranteed-return claims.

## 5. Android/device compatibility
- Test fresh install and upgrade without uninstalling an existing app or clearing data as a workaround.
- Confirm package ID and signing-certificate continuity.
- Test low storage, offline mode, revoked permissions, force-stop/relaunch, background/foreground, process death and reboot.
- Verify APK checksum, version, package ID and signing identity before sharing.
- Record physical-device tests separately from CI tests.

## 6. Release acceptance
- CI: compile, unit/regression tests, static checks and artifact upload pass.
- Device: first launch, owner setup/lock, dashboard, screen-capture consent, Chrome OCR, game parsing, WAIT gates, result tracking and encrypted storage/backup restore pass.
- No open critical/high security defects or data-loss/crash-on-launch/permission-bypass defects.
- Report each feature as Implemented / CI-tested / Device-tested / Blocked with evidence and limitations.
