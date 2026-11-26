# Design System Rules: Ben Browser Material Design 3 (v2.0)

## 1. Visual References & Aesthetic
- Primary Aesthetic: Google Material Design 3 (Material You) — expressive tonal surfaces, Dynamic Color on Android 12+, crisp elevation contrast, zero custom shader hacks.
- Hierarchy Principle: Web content holds dominant visual weight. Navigation chrome sits cleanly in a `surfaceContainer` bottom bar with optional pure-GPU scroll hiding (`translationY`).

## 2. Color Palette
- **Dynamic Color (Android 12+ / API 31+):** `dynamicDarkColorScheme` / `dynamicLightColorScheme` enabled by default.
- **Fallback Baseline Dark Palette:**
  - `background` / `surface`: `#111318`
  - `surfaceContainerLow`: `#191C22`
  - `surfaceContainer`: `#1E2128`
  - `surfaceContainerHigh`: `#282B33`
  - `primary`: `#A8C7FA`, `onPrimary`: `#062E6F`
  - `primaryContainer`: `#0842A0`, `onPrimaryContainer`: `#D3E3FD`
  - `tertiary`: `#7DDBB2` (Protection / uBlock Active)
  - `onSurface`: `#E2E2E9`, `onSurfaceVariant`: `#C4C6D0`, `outlineVariant`: `#44474F`
- **Fallback Baseline Light Palette:**
  - `background` / `surface`: `#F8F9FF`
  - `surfaceContainerLow`: `#F2F3FA`
  - `surfaceContainer`: `#ECEEF5`
  - `surfaceContainerHigh`: `#E6E8F0`
  - `primary`: `#0B57D0`, `onPrimary`: `#FFFFFF`
  - `primaryContainer`: `#D3E3FD`, `onPrimaryContainer`: `#041E49`
  - `tertiary`: `#146C2E`
  - `onSurface`: `#191C20`, `onSurfaceVariant`: `#44474E`, `outlineVariant`: `#C4C6D0`

## 3. Spacing Scale (8pt Grid)
- `4.dp` / `8.dp` / `16.dp` / `24.dp` / `32.dp`

## 4. Border Radius Tiers
- `ExtraSmall` (`4.dp`): Inline progress indicators
- `Small` (`8.dp`): Chips, inputs, compact tags
- `Medium` (`12.dp`): List items, cards, tab tiles
- `Large` (`16.dp`): Favorite quick-access cards, feature banners
- `ExtraLarge` (`28.dp`): Modal bottom sheets (`ModalBottomSheet`)
- `Full` (`999.dp` / `CircleShape`): Hero search pill, icon buttons, status pills

## 5. Typography Scale
- Official M3 Type Scale (`headlineMedium`, `titleMedium`, `bodyLarge`, `labelMedium`). Maximum 2 font weights on screen (`Medium` 500 and `SemiBold` 600).

## 6. Component & Performance Rules
- Use official `androidx.compose.material3` components and `Icons.Rounded.*` (`24.dp` icons in `48.dp` touch targets).
- Never animate `width`/`height` dp values during scroll; animate transforms via `graphicsLayer { ... }`.
- Never attach `layerBackdrop` capture modifiers onto `GeckoView` (`BACKEND_SURFACE_VIEW`).
