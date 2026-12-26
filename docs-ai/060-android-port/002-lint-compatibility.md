# 060.002 — Android Debug Lint compatibility

## Context

On the Android 0.1.29 source at `bc09942d`, Gradle 8.9 and AGP 8.7.2 ran Lint 8.7.2 (Maven artifacts 31.7.2). Two detectors raised `IncompatibleClassChangeError` because their bytecode expects Kotlin Analysis API interfaces that Lint 31.7.2 supplies as classes.

| Task | Rule and detector | API type | Resolved detector artifact |
| --- | --- | --- | --- |
| `:app:lintAnalyzeDebugUnitTest` | `RememberInComposition` from `androidx.compose.runtime.lint.RememberInCompositionDetector` | `KaSimpleVariableAccessCall` | `androidx.compose.runtime:runtime-android:1.9.0-beta03` |
| `:app:lintAnalyzeDebug` | `NullSafeMutableLiveData` from `androidx.lifecycle.lint.NonNullableMutableLiveDataDetector` | `KaCallableMemberCall` | `androidx.lifecycle:lifecycle-livedata-core:2.9.0` |

## Decision

Pin Lint to 8.8.2 (artifacts 31.8.2) through `android.experimental.lint.version` in `android/gradle.properties`. The Lint Kotlin compiler artifact at 31.8.2 supplies both types as interfaces. This uses the documented Compose 1.9 minimum and keeps both rules enabled. The setting produces an experimental-option warning. [Android Developers Compose Lint documentation](https://developer.android.com/develop/ui/compose/tooling/lint)

## Evidence

On 2026-12-27, `./gradlew :app:lintDebug --stacktrace` completed in an isolated checkout using local Maven repositories. Main, JVM unit-test, and Android instrumented-test source analysis completed with **0 errors, 33 warnings, and 7 informational findings**. Both rules stayed enabled. A second invocation using the checked-in property value confirmed the same analysis outputs were up to date.

## Open issues

Release Lint and test execution were outside this acceptance run.
