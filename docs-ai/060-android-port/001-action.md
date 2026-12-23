# 060 — Android port in the personal fork

## Outcome

The Android project lives under `android/` and uses its own Gradle build. The import contains a source snapshot. The independent repository's history and signing material remain private. The sample JSON uses fictional data. See the [Android build notes](../../android/README.md) for the signing property and backup procedure.

The eight settings destinations retain their order. `ExpressivePage` scopes Material 3 Expressive to settings and details. `ChoiceButtons` measures labels before laying out rows. Four choices split into two pairs when only three fit. The image header darkens behind white metadata, which previously faded into a light background. The episode footer reports the current page, independently of the saved watch progress.

## Evidence

On 2026-12-23, the existing Android 17 installation received an in-place update before the source import. The library count and a sampled title's rating and progress matched the prior installation. The device check covered the settings hub and tracking view.

The imported project built with Gradle 8.9 and JDK 17. Dependency resolution initially failed over the network and in offline mode. An external local Maven cache supplied the dependencies for verification. The checked-in build uses Google Maven and Maven Central. All 20 JVM tests passed, including two layout tests in `ChoiceLayoutTest`.

A clean debug build generated a separate signing certificate. Rebuilding with the local keystore override produced the same certificate fingerprint as the installed update. Both builds retained version 0.1.2 and application ID `dev.davidhua.anishelf`.

## Open issues

The device did not run a full interaction test of every settings destination, text scale or episode editing flow. Verify those paths before wider distribution. The Expressive controls use experimental Compose Material 3 APIs.
