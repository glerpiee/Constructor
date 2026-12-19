[![Downloads](https://img.shields.io/github/downloads/glerpiee/constructor-1.2/total?label=downloads)](https://github.com/glerpiee/constructor-1.2/releases) [![Latest release](https://img.shields.io/github/v/release/glerpiee/constructor-1.2?label=release)](https://github.com/glerpiee/constructor-1.2/releases) [![Telegram](https://img.shields.io/badge/Telegram-Chat-229ED9?logo=telegram&logoColor=white)](https://t.me/creatorconstructor) [![CI](https://github.com/glerpiee/constructor-1.2/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/glerpiee/constructor-1.2/actions/workflows/ci.yml)

[![CI](https://github.com/glerpiee/constructor-1.2/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/glerpiee/constructor-1.2/actions/workflows/ci.yml)
# Constructor Beta 1.2

Constructor — визуальный конструктор Telegram-ботов с редактором сценариев, симулятором, просмотром исходного кода и запуском локально или на VPS.

## Возможности

- Создание команд, ответов и сценариев в визуальном редакторе.
- Импорт проектов и плагинов с проверкой структуры и секретов.
- Редактирование исходного кода и файлов проекта.
- Тестирование сценариев в симуляторе без настоящего токена.
- Запуск, остановка и управление ботами.
- Резервные копии, зависимости и переменные окружения.
- Подключение плагинов и AI-провайдеров.

## Архитектура

Проект построен на Kotlin Multiplatform, Kotlin/JVM, Gradle Kotlin DSL, Jetpack Compose Multiplatform, Compose Desktop и компонентах Python runtime.

- `shared` — общие модели, интерфейс, редактор, импорт и сервисы.
- `app` — Android-клиент и ресурсы окружения.
- `desktopApp` — клиент для macOS и Windows.
- `packaging` — сборка установщиков и проверки.
- `third_party` — исходники окружения, лицензии и метаданные сборки.

## Скачать и собрать

Готовые сборки находятся в [GitHub Releases](https://github.com/glerpiee/constructor-1.2/releases).

```sh
python3 packaging/check_source.py
./gradlew --no-configuration-cache :shared:desktopTest :app:testDebugUnitTest :app:lintDebug
./gradlew --no-configuration-cache :desktopApp:run
```

## Документы

[English README](README.md) · [История изменений](CHANGELOG.md) · [План развития](ROADMAP.md) · [Участие](CONTRIBUTING.md) · [Безопасность](SECURITY.md)

## Лицензия

Файл лицензии пока отсутствует. До выбора лицензии владельцем проект следует считать закрытым для повторного использования. Варианты перечислены в [docs/LICENSE_OPTIONS.md](docs/LICENSE_OPTIONS.md).
