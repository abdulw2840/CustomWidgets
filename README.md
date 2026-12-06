# CustomWidgets

Standalone widget-only Android app (no app drawer launcher icon) extracting and improving all custom home screen widgets from `Lawnchair-Root` and `experimental`, plus a **Boost & Clean** RAM/cache widget, working natively on Pixel Launcher and any other Android launcher.

## Included Widgets (13 Total)

### Ringer Mode Pills (2×1)
1. **Ringer mode** — Classic Nothing OS Color (Red / Dark / Green)
2. **Ringer mode (Monochrome)** — High-contrast Light / Dark monochrome
3. **Ringer mode (Material You)** — Dynamic Android Monet

### Boost & Clean (2×1 Pill / 2×2+ Card)
4. **Boost & Clean** — Live RAM ring gauge + Color action orb
5. **Boost & Clean (Monochrome)** — Light / Dark monochrome gauge & orb
6. **Boost & Clean (Material You)** — Dynamic Monet gauge & orb

### Weather Pills (2×1)
7. **Weather** — Classic Color dynamic glyph + temperature + condition
8. **Weather (Monochrome)** — Light / Dark monochrome pill
9. **Weather (Material You)** — Dynamic Monet pill

### Weather Forecast Cards (2×2+)
10. **Weather forecast** — Atmospheric sky-gradient card with city header, refresh button, hero glyph, H/L/humidity, and 3–4 day forecast tray
11. **Weather forecast (Monochrome)** — Clean Light / Dark monochrome card
12. **Weather forecast (Material You)** — Dynamic Monet card

### Clock (3×2)
13. **Google Sans Clock** — `Google Sans Flex` time and date widget opening Alarms

## Highlights & Non-Root Support
- **Root-capable & non-root friendly**:
  - **Ringer Mode**: UID-0 `setRingerModeInternal` (Silent without triggering DND) when rooted; automatic **Allow DND Policy Access** popup (`PermissionPromptActivity`) when tapped without root.
  - **Boost & Clean**: `pm trim-caches`, safe `/cache` & `/code_cache` cleanup, `am kill-all`, and VM `drop_caches` when rooted; **Usage Access** / **System Storage Cleaner** popup + safe background process trim & own cache cleanup when non-root.
- **Polished Animations**:
  - Ringer Mode: multi-frame interpolated puck slide, Nothing dot-matrix expanding pulse halo, and bell/phone micro-motion.
  - Boost & Clean: sweeping progress arc, dot-matrix pulse, and smooth RAM percentage drop transition.
  - Weather: rotating refresh spinner, glyph settle motion, and tactile haptics across all widgets.
