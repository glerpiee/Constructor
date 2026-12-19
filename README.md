# Constructor Beta 1.2

<p align="center"><img src="desktopApp/src/main/resources/app_icon.png" width="128" alt="Constructor logo"></p>

![Constructor Beta 1.2 — обложка](cover.png)

Конструктор Telegram-ботов с визуальным редактором, симулятором и запуском проектов в одном приложении. Интерфейс рассчитан на быстрый переход от идеи к рабочему боту: создайте проект, настройте команды и сценарии, проверьте ответы в симуляторе и запустите бота локально или на VPS.

<a href="https://t.me/creatorconstructor"><strong>🚀 Перейти в Telegram-канал Constructor</strong></a>

<p>
  <a href="https://github.com/glerpiee/constructor-1.2/releases"><img src="https://img.shields.io/github/downloads/glerpiee/constructor-1.2/total?label=downloads&color=35b800" alt="Downloads"></a>
  <a href="https://github.com/glerpiee/constructor-1.2/releases/tag/release-1.2.0"><img src="https://img.shields.io/badge/release-1.2.0-f47721" alt="Release 1.2.0"></a>
  <a href="https://github.com/glerpiee/constructor-1.2/blob/main/LICENSE"><img src="https://img.shields.io/badge/license-Beta-lightgrey" alt="License"></a>
  <a href="https://t.me/creatorconstructor"><img src="https://img.shields.io/badge/Telegram-Channel-229ED9?logo=telegram&logoColor=white" alt="Telegram channel"></a>
</p>

### Constructor в одном экране

<table>
<tr>
<td valign="top" width="48%">

**Компоненты**

`shared` → общая логика и UI  
`app` → Android-клиент  
`desktopApp` → macOS и Windows  
`packaging` → установщики и проверки

</td>
<td valign="top" width="52%">

```mermaid
flowchart LR
    Idea[Идея] --> Editor[Визуальный редактор]
    Editor --> Sim[Симулятор]
    Sim --> Build[Сборка]
    Build --> Run[Запуск / VPS]
```

</td>
</tr>
</table>

**Языки проекта:** Kotlin 82% · Python 6% · XML 5% · C/C++ 3% · Swift 1% · Shell 1% · другое 2%

## Что умеет

- создавать ботов в визуальном редакторе и настраивать команды, ответы и сценарии;
- импортировать существующие проекты и плагины с проверкой структуры;
- редактировать исходный код и переносить проекты между поддерживаемыми платформами;
- запускать, останавливать и перезапускать ботов из приложения;
- тестировать сценарии в симуляторе без настоящего токена;
- управлять проектами, зависимостями, резервными копиями и переменными окружения;
- работать со встроенным Linux/Termux-окружением и Python-зависимостями;
- подключать плагины и AI-модели через раздел «Модели и агенты»;
- размещать ботов на VPS и поддерживаемых устройствах.

## Технологии и архитектура

- Kotlin и Gradle Kotlin DSL;
- Kotlin Multiplatform: общие модели, бизнес-логика и UI находятся в `shared`;
- Jetpack Compose Multiplatform и Compose Desktop;
- Material 3: динамическая цветовая схема, светлая/тёмная тема, выразительные формы, карточки и motion-переходы;
- Android-клиент в модуле `app`;
- настольный клиент macOS/Windows в модуле `desktopApp`;
- Kotlin/JVM-сервисы для файлов, импорта, архивации, плагинов и сетевых моделей;
- встроенный Python 3.14 и нативные библиотеки для Android ABI.

## Дизайн и интерфейс

Интерфейс Constructor собран вокруг Material 3 и рассчитан на спокойную работу с большими проектами. На главном экране сразу видны список проектов, активные боты, состояние событий и быстрые действия запуска. Карточки группируют связанные функции, а нижняя навигация разделяет проекты, редактор, плагины и настройки.

В редакторе сценарий собирается пошагово: команда, условие, текст ответа, действие или переход. Для каждого шага есть понятные поля, предварительный просмотр и проверка перед запуском. Симулятор позволяет отправить тестовое сообщение и увидеть ответ бота без публикации проекта.

Тема поддерживает три режима: системный, светлый и тёмный. Цветовые роли Material 3 применяются ко всем экранам, поэтому контраст текста, состояний, ошибок и основных действий сохраняется в любой теме. Скруглённые контейнеры, сегментированные переключатели, чипы статусов и единые иконки помогают быстро считывать состояние проекта.

Главный акцент интерфейса — на действии: создать проект, импортировать бота, открыть код, запустить или остановить процесс. Сложные настройки вынесены в отдельные экраны, а опасные операции требуют явного подтверждения.

## Разработчики

Проект создан в сотрудничестве **glerpiee × GPT**:

- **glerpiee** — идея, продуктовые решения, визуальное направление, проверка сценариев и сборка релиза;
- **GPT** — помощь с архитектурой, Kotlin/Compose-кодом, Material 3, документацией, проверками и подготовкой публикации.

## Состав проекта по языкам

| Язык / формат | Где используется |
|---|---|
| Kotlin | основная логика, общие модели, Compose UI, Android и Desktop-клиенты |
| Kotlin DSL | конфигурация Gradle и сборочных модулей |
| Python | встроенное окружение, проверки упаковки и вспомогательные скрипты |
| C/C++ | нативные launcher-компоненты и системные интеграции |
| Swift | экспорт и подготовка macOS-иконок |
| XML | Android Manifest, ресурсы, launcher и темы |
| Shell | сценарии сборки и подготовки third-party-компонентов |
| JSON / TXT / Markdown | конфигурация, лицензии, документация и lock-файлы |

### Основные модули

- `shared` — общий Kotlin Multiplatform-код и Material 3 UI;
- `app` — Android-приложение, ресурсы и встроенный Python;
- `desktopApp` — Compose Desktop для macOS и Windows;
- `packaging` — сборка установщиков, launcher и проверка хэшей;
- `third_party` — исходники, лицензии и зависимости Linux/Termux.

## Быстрые загрузки

| Платформа | Файл |
|---|---|
| Android | [BotConstructor.apk](https://github.com/glerpiee/constructor-1.2/releases/download/release-1.2.0/BotConstructor.apk) |
| macOS | [DMG](https://github.com/glerpiee/constructor-1.2/releases/download/release-1.2.0/BotConstructor-macOS-Universal.dmg) · [PKG](https://github.com/glerpiee/constructor-1.2/releases/download/release-1.2.0/BotConstructor-macOS-Universal.pkg) |
| Windows x64 | [Installer EXE](https://github.com/glerpiee/constructor-1.2/releases/download/release-1.2.0/BotConstructor-Windows-Universal-Setup.exe) |

## Платформы

- macOS — Apple Silicon и Intel, универсальный DMG/PKG;
- Windows x64 — универсальный установщик EXE;
- Android — APK для arm64-v8a, armeabi-v7a, x86 и x86_64.

## Структура проекта

- `shared` — общие модели, UI, редактор, импорт, плагины и сервисы;
- `app` — Android-приложение и встроенное окружение;
- `desktopApp` — Compose Desktop и упаковка установщиков;
- `third_party` — исходники и лицензии компонентов окружения;
- `packaging` — проверки исходников, сборка и верификация артефактов.

Визуальный редактор Telegram-ботов для Android и настольных ОС. Общий интерфейс и логика находятся в `shared`. Модуль `app` запускает Android-клиент, `desktopApp` запускает Compose Desktop.

## Проверка и запуск

Нужны JDK 17 для toolchain, совместимый JDK для Gradle (проверено с JBR 25), Android SDK Platform 37 и Build Tools 36.0.0. Укажите JAVA_HOME и ANDROID_HOME. Для первой загрузки зависимостей требуется сеть.

```sh
python3 packaging/check_source.py
./gradlew --no-configuration-cache :shared:desktopTest :app:testDebugUnitTest :app:lintDebug
./gradlew --no-configuration-cache :desktopApp:run
```

В Linux проверьте права на gradlew, установите шрифты, библиотеки X11, OpenGL и fontconfig. Для тестов без дисплея используйте xvfb-run -a перед командой Gradle. Для дополнительных тестов импорта задайте CONSTRUCTOR_QUBOT (каталог тестового бота) и CONSTRUCTOR_COFFEE (файл плагина). Без этих данных четыре теста пропускаются.

## Android

```sh
./gradlew --no-configuration-cache :app:assembleRelease -PconstructorLocalSigning=true
python3 packaging/verify_apk.py --signer "$ANDROID_HOME/build-tools/36.0.0/apksigner" app/build/outputs/apk/release/app-release.apk
```

Этот вариант использует локальный ключ debug. Для публикации используйте собственную подпись релиза. Файлы Python и библиотеки четырёх ABI включены. Для их пересборки укажите ANDROID_NDK_HOME или установите NDK 27.3.13750724 в SDK. Обычная сборка приложения не запускает пересборку Python.

## Универсальные установщики на macOS

Нужны Command Line Tools, Python 3.11+, LLVM, LLD и NSIS. Поместите четыре архива Temurin из таблицы TEMURIN в packaging/desktop.py в каталог CONSTRUCTOR_JAVA_CACHE (по умолчанию ~/.gradle/caches/botconstructor-universal). Скрипт проверяет SHA-256. Для запуска x64 jlink на Apple Silicon нужна Rosetta.

```sh
export PATH="$(brew --prefix llvm)/bin:$(brew --prefix lld)/bin:$PATH"
./gradlew --no-configuration-cache :desktopApp:stageInstallers
python3 packaging/desktop.py all --arch Universal
```

Установщики находятся в build/release. Приложение macOS имеет локальную подпись ad hoc. Для распространения нужны подпись Developer ID и нотариализация. EXE собирается через NSIS без Authenticode. Для нативной сборки EXE на Windows с установленными JDK, Android SDK и WiX используйте `gradlew.bat --no-configuration-cache :desktopApp:packageExe`.

## Проверка сценариев

В настройках прокрутите страницу до резервного копирования. Режим темы доступен в оформлении. В редакторе откройте параметры пазла, проверьте команду и текст ответа, примените и запустите симулятор. Для чата откройте «Модели и агенты», укажите провайдера и модель. Меню чата позволяет исключить историю из запроса. При этом текущий проект и вложения по-прежнему входят в запрос. При тайм-ауте проверьте статус у провайдера перед ручным повтором.
