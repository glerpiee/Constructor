# Сборка установщика BotConstructor для Windows (.msi / .exe и Portable ZIP)

## 1. Требования к машине сборки
- **ОС**: Windows 10 или Windows 11 (x64).  
  > **Важно**: `jpackage` не поддерживает кросс-компиляцию Windows-установщиков с macOS или Linux. Задачи `:desktopApp:packageMsi` и `:desktopApp:packageExe` должны запускаться на Windows-хосте.
- **JDK**: JDK 17+ (с включённой утилитой `jpackage`).
- **WiX Toolset**: **WiX Toolset v3.11–v3.14** (необходим для `jpackage`, так как использует `candle.exe` и `light.exe`; WiX v3 должен быть в `PATH`).

## 2. Сборка установщика (.msi / .exe)
Из корня репозитория на Windows:
```powershell
.\desktopApp\scripts\build-windows.ps1
```
Или вручную через Gradle:
```powershell
.\gradlew.bat :desktopApp:packageMsi
.\gradlew.bat :desktopApp:packageExe
```
Готовые файлы установщика будут созданы в:
- `desktopApp\build\compose\binaries\main\msi\BotConstructor-1.0.0.msi`
- `desktopApp\build\compose\binaries\main\exe\BotConstructor-1.0.0.exe`

## 3. Сборка портативной версии (без прав администратора)
Портативный ZIP собирается и на macOS, и на Windows:
```powershell
.\gradlew.bat :desktopApp:packageWindowsBundle --no-configuration-cache
```
Результат: `desktopApp\build\compose\binaries\main\windows\Constructor-Windows-Standalone.zip` (внутри встроенная Java 21 JRE, `Constructor.vbs`, `Constructor.bat` и `Create-Desktop-Shortcut.vbs`).

## 4. Проверка установки и обновления
1. Запустите `BotConstructor-1.0.0.msi` — проверьте выбор каталога (`dirChooser = true`), создание ярлыка на рабочем столе и пункта в меню «Пуск» (`BotConstructor`).
2. Запустите приложение без отдельно установленной Java.
3. Проверьте обновление поверх: соберите версию `1.0.1` с тем же `upgradeUuid = "b7d4e2a8-4f1c-49e6-9b3a-8c2d5e7f10a4"` — в «Установке и удалении программ» должна остаться одна запись.
4. Проверьте удаление через «Параметры → Приложения → Установленные приложения».

## 5. Типичные ошибки
- **`Can not find WiX tools (light.exe, candle.exe)`**: установите WiX Toolset v3.11+ и добавьте `C:\Program Files (x86)\WiX Toolset v3.11\bin` в `PATH`.
- **`jpackage` не найден**: убедитесь, что `JAVA_HOME` указывает на полноценную JDK 17+, а не на JRE.
- **Ошибки рефлексии Gson при минификации**: если используется ProGuard, сохраняйте модели из `com.bot.telegram.constructor.model.*` и `com.bot.telegram.constructor.upm.*`.
