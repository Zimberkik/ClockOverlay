# ClockOverlay

Мини-часы поверх всех окон — тёмная карточка с зелёным акцентом, тумблеры, автозапуск.
A tiny always-on-top clock widget for Windows — dark card UI, green accent, toggles, autostart.

![widget](docs/widget.png)
![no shell](docs/bare.png)
![settings](docs/settings.png)

---

## 📸 Screenshot

![ClockOverlay](screenshots/clockoverlay.png)

## RU

### Что это
Маленькая плашка с текущим временем, которая висит поверх любых окон и не мешает играть.
Перетаскивается мышью, прячется по хоткею, живёт в трее.

### Возможности
- **Мини-виджет**: зелёная точка-индикатор + время, без лишних подписей
- **Подложка** — тумблер: ВКЛ — чёрный полупрозрачный «пилюль» с точкой и тонкой нейтральной обводкой, ВЫКЛ — только белое время с чёрной обводкой (без тени)
- **Перетаскивание** левой кнопкой, позиция запоминается
- **Прозрачный фон**, чёрная полупрозрачная подложка (alpha 185), мягкое скругление (r=7) и тонкая нейтральная обводка (alpha 44, на hover 72) — без тени; подложка не «темнеет» при перерисовке (буфер окна чистится каждый кадр)
- **Трей**: показать/скрыть, настройки, выход; двойной клик по иконке — скрыть/показать
- **Хоткей** (по умолчанию `F8`) — глобальный, работает в любой программе
- **Настройки** в том же стиле: размер цифр (12 / 14 / 18), цвет, подложка ВКЛ/ВЫКЛ, хоткей
- **Автозапуск в трее** — тумблер прямо в настройках (пишется в `HKCU\...\Run`, без vbs-костылей)
- **Обводка текста** — чёрная кайма вокруг цифр всегда включена (чтобы читалось на любых обоях)
- Настройки хранятся в `%APPDATA%\ClockOverlay\config.properties`

### Установка
**Установщик (проще):** скачай `ClockOverlay-Setup-2.1.5.exe` из релизов, запусти, выбери папку и галочки (ярлыки, автозапуск, запуск после установки). Он распакует приложение, сделает ярлыки, запишет Run-автозапуск и добавит пункт в «Программы и компоненты» — там же `ClockOverlayUninstall.exe`. RU/EN — переключатель в шапке.

**Портативно:** скачай `ClockOverlay-2.1.5-win-x64.zip`, распакуй, например в `C:\Apps\ClockOverlay`, запусти `ClockOverlay.exe`.

Первый запуск: ПКМ по плашке → **Настройки** → включи **АВТОЗАПУСК В ТРЕЕ** (или галочка «Автозапуск» в установщике).

Java ставить не нужно — внутри свой рантайм (jlink). Настройки лежат в `%APPDATA%\ClockOverlay` и при удалении не трогаются.

### Как пользоваться
| Действие | Что делает |
|---|---|
| ЛКМ + тянуть | переместить плашку |
| Двойной клик | открыть настройки |
| ПКМ | меню: скрыть / настройки / выход |
| Хоткей `F8` | скрыть / показать |
| Клик по иконке в трее | скрыть / показать |

### Сборка
Нужен JDK 21+ (javac, jar, jlink, jpackage) в `PATH`.

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Version 2.1.5 -Zip
```

Скрипт делает: `javac` → fat-jar (+ JNativeHook) → `jlink` (java.base, java.desktop, java.logging) → `jpackage --type app-image` → zip.
Иконка генерится из `make-icon.ps1` в `assets\icon.ico`.

Установка на машину (гасит старый процесс, снимает старый автозапуск, старую папку — в `backups\`):

```powershell
powershell -ExecutionPolicy Bypass -File .\install.ps1
```

Установщик (exe с payload внутри):

```powershell
powershell -ExecutionPolicy Bypass -File .\setup\build-setup.ps1 -Version 2.1.5
```

Результат в `setup\out`: `ClockOverlay-Setup-2.1.5.exe` (~33 МБ) и `ClockOverlayUninstall.exe`.
Тихий режим для тестов: `ClockOverlay-Setup-2.1.5.exe /silent "<папка>" [auto]`.

### Структура
```
src\ClockOverlay.java     весь код в одном файле
assets\icon.ico           иконка exe (16…256)
docs\*.png                скриншоты
build.ps1                 сборка + zip
install.ps1               установка в C:\Apps\ClockOverlay + автозапуск (без инсталлятора)
setup\src\Setup.cs        установщик (C# 5, WinForms, payload.zip внутри exe)
setup\src\Uninstall.cs    деинсталлятор
setup\build-setup.ps1     сборка Setup-<ver>.exe + ClockOverlayUninstall.exe
make-icon.ps1             генерация иконки
tools\shot.ps1            скриншот окна через PrintWindow (без воровства фокуса)
```

---

## EN

### What it is
A tiny always-on-top clock card that stays above every window and never gets in the way.
Drag it, hide it with a hotkey, control it from the tray.

### Features
- **Mini widget**: green status dot + time, no captions
- **No shell** toggle — the card disappears entirely, leaving only white time with a black outline
- **Drag** with the left mouse button, position is remembered
- **Transparent background** with a black translucent pill (alpha 185), soft rounding (r=7) and a thin neutral hairline border (alpha 44, 72 on hover) — no shadow; the pill no longer darkens on repaint (the window buffer is cleared every frame)
- **Tray menu**: show/hide, settings, exit; double-click the icon to toggle
- **Global hotkey** (default `F8`) — works in any app
- **Settings** in the same style: font size (12 / 14 / 18), colour, no shell, hotkey
- **Run at logon** toggle right in settings (writes `HKCU\...\Run`, no vbs hacks)
- **Text outline** — black halo around digits, always on for readability on any wallpaper
- Config: `%APPDATA%\ClockOverlay\config.properties`

### Install
**Installer (easiest):** grab `ClockOverlay-Setup-2.1.5.exe` from Releases, run it and pick the folder plus the checkboxes (shortcuts, autostart, launch after install). It unpacks the app, creates shortcuts, writes the Run autostart and registers itself in Programs and Features (`ClockOverlayUninstall.exe` lives there too). RU/EN switch in the header.

**Portable:** grab `ClockOverlay-2.1.5-win-x64.zip`, unpack it (e.g. to `C:\Apps\ClockOverlay`) and run `ClockOverlay.exe`.

First run: right-click the card → **Settings** → enable **run at logon** (or tick “Start automatically” in the installer).

No Java needed — the runtime is bundled (jlink). Settings live in `%APPDATA%\ClockOverlay` and are kept on uninstall.

### Build
JDK 21+ with `javac`, `jar`, `jlink`, `jpackage` in `PATH`.

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Version 2.1.5 -Zip
```

Installer (single exe with the payload inside):

```powershell
powershell -ExecutionPolicy Bypass -File .\setup\build-setup.ps1 -Version 2.1.5
```

Output in `setup\out`: `ClockOverlay-Setup-2.1.5.exe` (~33 MB) and `ClockOverlayUninstall.exe`.
Silent mode for tests: `ClockOverlay-Setup-2.1.5.exe /silent "<folder>" [auto]`.

### Notes
- Native key hook: [JNativeHook](https://github.com/kwhat/jnativehook) 2.2.2 (bundled into the fat jar)
- Autostart value: `"<path>\ClockOverlay.exe" --startup` in `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`
- `--startup` starts the app hidden in the tray, `--settings` opens settings immediately (handy for testing)
## Лицензия

MIT — делай что хочешь, только сохраняй копирайт. См. [LICENSE](LICENSE).
