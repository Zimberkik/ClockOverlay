# ClockOverlay

Мини-часы поверх всех окон — тёмная карточка с зелёным акцентом, тумблеры, автозапуск.
A tiny always-on-top clock widget for Windows — dark card UI, green accent, toggles, autostart.

![widget](docs/widget.png)
![no shell](docs/bare.png)
![settings](docs/settings.png)

---

## RU

### Что это
Маленькая плашка с текущим временем, которая висит поверх любых окон и не мешает играть.
Перетаскивается мышью, прячется по хоткею, живёт в трее.

### Возможности
- **Мини-виджет**: зелёная точка-индикатор + время, без лишних подписей
- **Подложка** — тумблер: ВКЛ — чёрный полупрозрачный «пилюль» с точкой и тонкой нейтральной обводкой, ВЫКЛ — только белое время с чёрной обводкой (без тени)
- **Перетаскивание** левой кнопкой, позиция запоминается
- **Прозрачный фон**, чёрная полупрозрачная подложка (alpha 145), мягкое скругление (r=7) и тонкая нейтральная обводка (alpha 44, на hover 72) — без тени
- **Трей**: показать/скрыть, настройки, выход; двойной клик по иконке — скрыть/показать
- **Хоткей** (по умолчанию `F8`) — глобальный, работает в любой программе
- **Настройки** в том же стиле: размер цифр (12 / 14 / 18), цвет, подложка ВКЛ/ВЫКЛ, хоткей
- **Автозапуск в трее** — тумблер прямо в настройках (пишется в `HKCU\...\Run`, без vbs-костылей)
- **Обводка текста** — чёрная кайма вокруг цифр всегда включена (чтобы читалось на любых обоях)
- Настройки хранятся в `%APPDATA%\ClockOverlay\config.properties`

### Установка
1. Скачай `ClockOverlay-2.1-win-x64.zip` из релизов и распакуй, например в `C:\Apps\ClockOverlay`
2. Запусти `ClockOverlay.exe`
3. ПКМ по плашке → **Настройки** → включи **АВТОЗАПУСК В ТРЕЕ**

Java ставить не нужно — внутри свой рантайм (jlink).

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
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Version 2.1 -Zip
```

Скрипт делает: `javac` → fat-jar (+ JNativeHook) → `jlink` (java.base, java.desktop, java.logging) → `jpackage --type app-image` → zip.
Иконка генерится из `make-icon.ps1` в `assets\icon.ico`.

Установка на машину (гасит старый процесс, снимает старый автозапуск, старую папку — в `backups\`):

```powershell
powershell -ExecutionPolicy Bypass -File .\install.ps1
```

### Структура
```
src\ClockOverlay.java     весь код в одном файле
assets\icon.ico           иконка exe (16…256)
docs\*.png                скриншоты
build.ps1                 сборка + zip
install.ps1               установка в C:\Apps\ClockOverlay + автозапуск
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
- **Transparent background** with a black translucent pill (alpha 145), soft rounding (r=7) and a thin neutral hairline border (alpha 44, 72 on hover) — no shadow
- **Tray menu**: show/hide, settings, exit; double-click the icon to toggle
- **Global hotkey** (default `F8`) — works in any app
- **Settings** in the same style: font size (12 / 14 / 18), colour, no shell, hotkey
- **Run at logon** toggle right in settings (writes `HKCU\...\Run`, no vbs hacks)
- **Text outline** — black halo around digits, always on for readability on any wallpaper
- Config: `%APPDATA%\ClockOverlay\config.properties`

### Install
1. Grab `ClockOverlay-2.1-win-x64.zip` from Releases and unpack it, e.g. to `C:\Apps\ClockOverlay`
2. Run `ClockOverlay.exe`
3. Right-click the card → **Настройки** → enable **АВТОЗАПУСК В ТРЕЕ**

No Java needed — the runtime is bundled (jlink).

### Build
JDK 21+ with `javac`, `jar`, `jlink`, `jpackage` in `PATH`.

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Version 2.1 -Zip
```

### Notes
- Native key hook: [JNativeHook](https://github.com/kwhat/jnativehook) 2.2.2 (bundled into the fat jar)
- Autostart value: `"<path>\ClockOverlay.exe" --startup` in `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`
- `--startup` starts the app hidden in the tray, `--settings` opens settings immediately (handy for testing)
