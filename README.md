# CustomWidgets

Standalone widget-only Android app (no app drawer launcher icon) extracting and improving all custom home screen widgets built across `Lawnchair-Root` and `experimental` so they work natively on Pixel Launcher and any other Android launcher.

## Included Widgets (10 Total)

### Ringer Mode Pills (2×1)
1. **Ringer mode** — Classic Nothing OS Color (Red / Dark / Green)
2. **Ringer mode (Monochrome)** — High-contrast Light / Dark monochrome
3. **Ringer mode (Material You)** — Dynamic Android Monet (`system_accent1/2/3`, `system_neutral1/2`)

### Weather Pills (2×1)
4. **Weather** — Classic Color dynamic glyph + temperature + condition
5. **Weather (Monochrome)** — Light / Dark monochrome pill
6. **Weather (Material You)** — Dynamic Monet pill

### Weather Forecast Cards (2×2+)
7. **Weather forecast** — Atmospheric sky-gradient card with city header, refresh button, hero glyph, H/L/humidity, and 3–4 day forecast tray
8. **Weather forecast (Monochrome)** — Clean Light / Dark monochrome card
9. **Weather forecast (Material You)** — Dynamic Monet card

### Clock (3×2)
10. **Google Sans Clock** — `Google Sans Flex` time and date widget opening Alarms

## Highlights & Improvements
- **No App Drawer icon**: Hidden from the app drawer, appears only under **Widgets -> CustomWidgets**.
- **Exact Canvas look**: High-DPI Canvas renderers (`RingerModePillRenderer`, `WeatherPillRenderer`, `WeatherSquareRenderer`, `WeatherCanvasRenderer`) preserve exact proportions, typography, curves, crescent moons, upright sound bells, and Monet palettes.
- **Root Silent without DND**: `RootRingerService` (`libsu` UID-0 IPC) calls `setRingerModeInternal` so Silent never turns on Do Not Disturb, with Notification Policy fallback.
- **Live Sync & Haptics**: Volume button / Quick Settings ringer changes sync via `RINGER_MODE_CHANGED` + notification-free `JobScheduler` triggers, plus tactile tap haptics and instant optimistic redraw.
- **Launcher Widget Settings**: Configure city, °C/°F unit, auto-refresh interval, theme override, haptics, and clock display options right from your launcher's widget settings.
