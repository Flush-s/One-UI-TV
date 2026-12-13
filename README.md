<div align="center">

# One UI TV

**English**　·　[Русский](README.ru.md)

**Press Home. See your favourites.**

[![Android CI](https://github.com/Flush-s/One-UI-TV/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/Flush-s/One-UI-TV/actions/workflows/android.yml)　[**v3.0.1**](docs/release-3.0.1.md)　·　Android TV 12+　·　Kotlin　·　[MIT](LICENSE)

![One UI TV home on TCL 50P7K with a northern lights wallpaper and seven favourites](docs/screens/01-home.png)

🚀 Take back control of your TV. Replace the cluttered Google TV home screen with a fast, elegant, fully customizable launcher. Liquid Glass aesthetics, dynamic wallpapers, smart controls and zero ads. Open source. No root required.

[**Build**](docs/building.md)　·　[**Install**](docs/installation.md)　·　[**Remote guide**](docs/customization.md)　·　[**Restore Home**](docs/restore.md)

</div>

## From four shortcuts to a home screen of your own

One UI TV started on a TCL 50P7K with a simple frustration. Adding a fifth favourite meant giving up one of the first four. Today the row scrolls, you can have up to three rows, and seven favourites fit in the setup above. Choose **Добавить** at the end of the row to pin another app.

## Try it on your TV

**Tested on TCL 50P7K.** The interface is primarily in Russian. Other Android TV and Google TV devices running Android 12 or later are unverified. [Check compatibility](docs/compatibility.md).

1. [Build the debug APK](docs/building.md) with JDK 17, Gradle 8.10.2 and Android SDK 35. This is a source release.
2. [Install via USB or ADB](docs/installation.md). Open **One UI TV · 3.0** from Apps. That is the label for version 3.0.1.
3. Test the arrows, **OK**, **Back** and system settings. If the TV offers a Home chooser, try it once before setting a default.

> Keep the stock launcher enabled. [How to switch back](docs/restore.md).

## 01　Your apps

| **Find an app** | **Arrange your front row** |
| --- | --- |
| [![Find an app](docs/screens/02-apps.png)](docs/screens/02-apps.png) | [![Arrange your front row](docs/screens/25-editor.png)](docs/screens/25-editor.png) |
| Pick a category with **OK**. Use **Page Up** and **Page Down** to move between pages. | Pick a tile with **OK**, move it with **← →**, then press **OK** again. Save with **Готово**. |

## 02　After sunset

| **Pick a look** | **Dim the launcher** |
| --- | --- |
| [![Pick a look](docs/screens/23-themes.png)](docs/screens/23-themes.png) | [![Dim the launcher](docs/screens/03-quick.png)](docs/screens/03-quick.png) |
| Choose a wallpaper, accent and icon size. Set a rotation interval to change the backdrop automatically. | Open the control panel. Hold **OK** on **Ночь** to schedule night mode. Brightness applies inside the launcher. |

## 03　Between films

| **Put music next to the gallery** | **Leave a picture on screen** |
| --- | --- |
| [![Put music next to the gallery](docs/screens/12-desktop.png)](docs/screens/12-desktop.png) | [![Leave a picture on screen](docs/screens/18-ambient.png)](docs/screens/18-ambient.png) |
| The desktop pairs the photo gallery with playback controls for compatible players. | Set a clock, artwork or up to 24 personal photos. Press an arrow to return home. |

*Captured on a TCL 50P7K at 1920 × 1080. Select a screenshot to open the original.*

## Three remote shortcuts

- **Select the clock** to see free space, network status and playback.
- **Hold OK on an app** for folders, renaming and hiding. Hiding keeps the app installed.
- **Hold OK on Все приложения** to bring up the side panel.

<details>
<summary>Privacy and optional permissions</summary>

The launcher requests no Internet permission. Notification access enables compatible media controls. Usage access enables app size reporting. Both are optional. Voice recognition and external players use their own services.

</details>

---

[Troubleshooting](docs/troubleshooting.md) · [Report your TV model](https://github.com/Flush-s/One-UI-TV/issues/new?template=device.md) · [Contribute](CONTRIBUTING.md) · [Changes](CHANGELOG.md) · [Security](SECURITY.md)

Independent project, unaffiliated with Samsung, Google or TCL. [Artwork and trademarks](THIRD_PARTY_NOTICES.md).
