# 060 — Android port in the personal fork

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2026-12-23 |

## Background

The maintainer runs a separate Kotlin port. The settings and detail redesign predates this import. The local Android Git history includes the signing key for that installation. Publishing that history would disclose the key.

## Goals

Make the Android source buildable from this fork while keeping the existing Apple targets independent. Preserve the order of the eight settings routes and the position of episode navigation below the overview. Keep Room schema 15 and the existing application ID.

## Design and decisions

Import a reviewed snapshot into the `android/` directory. Give it a Gradle wrapper and local signing configuration. A new checkout must build with its own debug certificate. Only a maintainer with the original certificate and private key can produce an in-place update for the existing install.

The Compose screens share the Expressive theme and connected selection controls. Keep the system, custom and artwork-derived palettes. The selection controls must wrap before labels get clipped.

## Acceptance criteria

Build a debug APK and run the JVM tests without the maintainer's signing key. Check the package identity, certificate separation and staged files. Record what was observed on the existing device separately from clean builds.

## Amendments

- Updated 2026-12-27. [Debug Lint compatibility and acceptance results](002-lint-compatibility.md).
