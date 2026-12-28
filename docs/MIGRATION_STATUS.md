# Vedant AI Intelligence — Migration Status

## Project direction
- Android application in `vedant7488/Vedant-AI-Intelligence`.
- Product name: Vedant AI Intelligence.
- Package and namespace migrated to `com.vedant.aiintelligence`.
- New visual identity: Ganesh mark, navy and royal-gold palette.
- Preserve existing app capabilities while excluding known-bad build configuration and obsolete Vishnu/peacock branding assets.

## Source migration completed in this pass
- 37 Kotlin main-source files transferred from the old Android source overlay.
- 26 Kotlin regression-test files transferred.
- Source package references and user-facing Vishnu naming changed to Vedant.
- Added a fresh Android Gradle scaffold: settings, root build file, Gradle properties, app build file, manifest and theme.
- Added a Ganesh vector mark and Vedant logo resource.
- Added a new manual-only GitHub Actions workflow at `.github/workflows/android-validation.yml`; it does not run on every push.

## Intentionally not copied
- Old `.github/workflows/build-apk.yml` / README workflow content.
- Old `codemagic.yaml` build pipeline, which contains prior environment-specific setup and package/icon overlays.
- Old starter ZIP as an opaque archive; its build configuration was not blindly imported.
- Old peacock-feather visual source and encoded Vishnu logo asset.
- Any prior APK or failed build artifact.

## Source-of-truth review notes
- The old repository's 2026-12-26 audit records the last build failure at Android Gradle Plugin SDK-location/service initialization during the test stage; it does not identify a particular Kotlin source file as the cause.
- Therefore the transferred Kotlin files are migrated source, not yet certified as compiling or passing.
- The old audit also states that only Andar Bahar had CORE_RULE_AVAILABLE; other game types remain WAIT until provider-specific rules are verified.
- Historical outcomes are not treated as reliable next-round signals for independent random games.

## Remaining verification gates
- [ ] Run Gradle unit tests on the new scaffold.
- [ ] Fix any compile/test failures found in the new project.
- [ ] Build and verify a debug APK; record exact artifact size and checksum.
- [ ] Confirm app label, Ganesh launcher icon, package ID and permissions.
- [ ] Install and test on the owner's Android phone.
- [ ] Verify screen capture/OCR, owner security, game parsing, prediction WAIT gates, result tracking and encrypted storage on-device.

## Status discipline
A source migration is not a successful build. A successful build is not a physical-device test. No APK or device test is claimed until evidence exists.
