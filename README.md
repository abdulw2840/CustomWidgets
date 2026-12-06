# CustomWidgets

Standalone widget-only Android app (no app drawer launcher icon) extracting and improving all custom home screen widgets built in `Lawnchair-Root` so they work on Pixel Launcher and any other Android launcher.

## Included Widgets

1. **Ringer mode** (`Nothing OS` 3-segment capsule: Silent | Vibrate | Sound)
   - Pixel-for-pixel Canvas renderer matching `RingerModePillView` in both Light and Dark mode (`Follow system`, `Light`, or `Dark` via Widget Settings).
   - Responsive resizing with aligned per-segment touch zones and tactile haptic feedback on tap.
   - Instant optimistic update + UID-0 `RootRingerService` (`libsu` + `IAudioService.setRingerModeInternal`) so **Silent** never enables Do Not Disturb (`zen_mode`), with non-root Notification Policy fallback.
   - Live background sync via `AudioManager.RINGER_MODE_CHANGED_ACTION` + notification-free `JobScheduler` content URI triggers when Volume buttons or Quick Settings change ringer mode.

2. **Google Sans Clock**
   - `Google Sans Flex` variable clock & date typography ported from `Lawnchair-Root`.
   - Configurable date visibility and light/dark wallpaper text color via Widget Settings.

3. **At a Glance Weather**
   - `Google Sans Flex` date + live Open-Meteo current weather and WMO icons.
   - Configurable city, °C/°F unit, auto-refresh interval, and wallpaper text color via Widget Settings (or tapping `"Tap to set city"`).

## How to Use
- Install the APK. It intentionally has **no App Drawer launcher icon**.
- Long-press your home screen -> **Widgets** -> **CustomWidgets** -> place any widget.
- Reconfigure any placed widget via your launcher's **Widget settings** (gear icon / reconfigure).
