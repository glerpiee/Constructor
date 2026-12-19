[![Downloads](https://img.shields.io/github/downloads/glerpiee/constructor-1.2/total?label=downloads)](https://github.com/glerpiee/constructor-1.2/releases) [![Latest release](https://img.shields.io/github/v/release/glerpiee/constructor-1.2?label=release)](https://github.com/glerpiee/constructor-1.2/releases) [![Telegram](https://img.shields.io/badge/Telegram-Chat-229ED9?logo=telegram&logoColor=white)](https://t.me/creatorconstructor) [![CI](https://github.com/glerpiee/constructor-1.2/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/glerpiee/constructor-1.2/actions/workflows/ci.yml)

# Constructor Beta 1.2

[![Release](https://img.shields.io/github/v/release/glerpiee/constructor-1.2?display_name=tag&sort=semver)](https://github.com/glerpiee/constructor-1.2/releases) [![Downloads](https://img.shields.io/github/downloads/glerpiee/constructor-1.2/total)](https://github.com/glerpiee/constructor-1.2/releases)

Constructor is a visual Telegram bot builder with a scenario editor, simulator, source editor and local/VPS runtime.

## Features

- Build commands, replies and scenarios in a visual editor.
- Import projects and plugins with structural and secret checks.
- Edit generated source code and manage project files.
- Test flows in a simulator without a real bot token.
- Start, stop and manage bots locally or on a VPS.
- Manage backups, dependencies and environment variables.
- Connect plugins and AI model providers.

## Architecture and stack

Kotlin Multiplatform, Kotlin/JVM, Gradle Kotlin DSL, Jetpack Compose Multiplatform, Compose Desktop and Python runtime components.

- `shared` — common models, UI, editor, import and services.
- `app` — Android client and runtime resources.
- `desktopApp` — macOS and Windows desktop client.
- `packaging` — installers, launchers and verification scripts.
- `third_party` — bundled runtime sources, licenses and build metadata.

## Platforms and download

Android universal APK, macOS Universal DMG/PKG and Windows x64 installer are available in [GitHub Releases](https://github.com/glerpiee/constructor-1.2/releases).

![Constructor overview](cover.png)

## Build from source

Requirements: JDK 17, Android SDK Platform 37 and Build Tools 36.0.0 for Android builds, Python 3.11+ for packaging scripts, and network access for the first Gradle dependency resolution.

```sh
python3 packaging/check_source.py
./gradlew --no-configuration-cache :shared:desktopTest :app:testDebugUnitTest :app:lintDebug
./gradlew --no-configuration-cache :desktopApp:run
```

Android release build:

```sh
./gradlew --no-configuration-cache :app:assembleRelease -PconstructorLocalSigning=true
```

## Documentation

[Русская версия](README.ru.md) · [Changelog](CHANGELOG.md) · [Roadmap](ROADMAP.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md)

## License

No license file is currently present. Until the owner selects one, the project should be treated as all rights reserved. See [license options](docs/LICENSE_OPTIONS.md).

This is a beta project; build requirements and supported providers may change between releases.
