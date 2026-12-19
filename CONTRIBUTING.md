# Contributing

Open an issue before a large change so the scope can be agreed. Install JDK 17 and, for Android work, Android SDK Platform 37 with Build Tools 36.0.0.

```sh
python3 packaging/check_source.py
./gradlew --no-configuration-cache :shared:desktopTest :app:testDebugUnitTest :app:lintDebug
```

Keep pull requests focused. Do not commit tokens, private keys, local keystores, build outputs or dependency archives. Update documentation when commands or supported platforms change.
