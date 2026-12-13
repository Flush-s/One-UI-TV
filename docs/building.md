# Build · Сборка

[English](../README.md) · [Русский](../README.ru.md)

Install JDK 17, Gradle 8.10.2, Android SDK Platform 35 and Build Tools 35.0.0. Set JAVA_HOME and ANDROID_HOME and put Gradle on PATH. This source package uses a system Gradle installation. Run from the directory containing settings.gradle.kts. The first build needs access to dependency repositories.

Установите JDK 17, Gradle 8.10.2, базовую платформу Android SDK 35 и Build Tools 35.0.0. Задайте JAVA_HOME и ANDROID_HOME, добавьте Gradle в PATH. Gradle Wrapper не входит в комплект. Запускайте команды из папки с settings.gradle.kts. Для первой сборки нужен доступ к репозиториям зависимостей.

**Windows PowerShell**

```powershell
gradle.bat --no-daemon assembleDebug testDebugUnitTest
```

**Linux / macOS**

```sh
gradle --no-daemon assembleDebug testDebugUnitTest
```

- APK — `app/build/outputs/apk/debug/app-debug.apk`
- Test report / Отчёт — `app/build/reports/tests/testDebugUnitTest/index.html`

The debug APK is for local testing. Keep your release signing identity private and consistent across updates. CI runs builds and tests only.

Отладочный APK пригоден для локальной проверки. Для обновлений нужна одна и та же подпись. Храните ключ выпуска вне репозитория. CI выполняет сборку и тесты без публикации.
