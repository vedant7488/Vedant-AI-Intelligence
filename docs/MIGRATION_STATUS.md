# Vedant AI Intelligence — Migration Status

## Project direction
- Android application; preserve the existing Vishnu AI Intelligence source and agreed features.
- New product name: Vedant AI Intelligence.
- New visual identity: Lord Ganesh logo/branding.
- Keep existing Android behavior unchanged during initial source migration unless a tested change requires otherwise.

## Existing scope to preserve
- Hindi and English assistant experience; online and offline AI foundations.
- Math, statistics, logic, physics, chemistry, and computer-vision capabilities.
- Owner-only device authorization and security controls.
- Screen capture with explicit Android user permission.
- Casino/game screen parsing, verified rules, next-round prediction, result tracking, and learning/audit logs.
- Use WAIT when screen evidence, game identity, rules, or result are not sufficiently verified.
- Regression tests and build configuration.

## Migration checklist
- [ ] Inventory the complete old repository, including the Android starter ZIP and all source folders.
- [ ] Transfer the complete Android project and build files into this repository.
- [ ] Replace user-facing Vishnu branding with Vedant branding and Ganesh artwork.
- [ ] Review package/application ID and install compatibility before changing it.
- [ ] Run unit tests and Android build; record exact results.
- [ ] Produce an APK only after a successful build and verify the artifact.
- [ ] Provide the APK for owner-device installation and testing.

## Verified status at file creation
- The new GitHub repository is accessible through the connected vedant7488 account.
- The old repository is readable through the connected vishmakone account.
- The old repository README contains a build workflow that extracts the Android starter ZIP and overlays Android source files.
- The starter ZIP and complete source tree have not yet been transferred here.
- No successful Vedant APK build or device test is claimed.

## Migration rule
Do not mark a checklist item complete without a corresponding repository change, successful build/test output, or verified device-test result.