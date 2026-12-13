# Install · Установка

[Build / Сборка](building.md) · [Restore / Возврат](restore.md)

1. Keep the existing launcher enabled. Copy the APK to your TV using a USB drive or use the commands below with an already authorized ADB connection to your own TV.
2. For USB installation, open the APK in a trusted file manager. If prompted, allow this source only during installation and revoke that permission afterwards.
3. Launch **One UI TV · 3.0** from Apps. Verify directional keys, OK, Back and access to system settings.
4. If Android offers a Home chooser, try **Just once** first. Then select **Always** or use the default Home app selector if available. If absent, keep launching it from Apps.

1. Оставьте штатный лаунчер включённым. Перенесите APK на телевизор через флешку или используйте уже авторизованное подключение ADB к своему телевизору.
2. Откройте APK через доверенный файловый менеджер. Если Android запросит разрешение на установку из этого источника, отзовите его после установки.
3. Откройте **One UI TV · 3.0** в приложениях. Проверьте стрелки, OK, «Назад» и доступ к системным настройкам.
4. Если Android предложит выбрать домашний экран, сначала нажмите «Только сейчас». Затем выберите «Всегда» или назначьте приложение в настройках по умолчанию. Если выбора нет, открывайте лаунчер из приложений.

**ADB · PowerShell** — replace the serial with the intended device from the list / подставьте идентификатор своего ТВ из списка.

```powershell
adb devices
adb -s "TV_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "TV_SERIAL" shell am start -n local.oneuitv.preview/local.oneuitv.MainActivity
```

A different signing certificate can block an update. Uninstalling erases launcher data. / Другая подпись может помешать обновлению. Удаление приложения стирает его настройки.
