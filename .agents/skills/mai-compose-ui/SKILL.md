---
name: mai-compose-ui
description: Design and implement production-grade Jetpack Compose Material 3 UI for MAI (Kotlin 2.0, minSdk 26, targetSdk 35, 60-120fps) with MAI's own distinct identity, loose minimal inspiration, flat UX, and a clean Settings hub.
---

# MAI Compose UI & Design System Skill

Use this skill whenever designing, building, reviewing, or refactoring screens, cards, overlays, or themes in `app/src/main/java/com/mai/agent/ui/`, `onboarding/`, or `overlay/`.

## 1. Visual Identity: MAI's Own Signature & Flat UX
- **Distinct identity (Inspiration only, never a clone):** You may take loose inspiration from clean mobile AI apps (like ChatGPT's spaciousness and calm restraint), **but NEVER copy their exact layout or clone them**. MAI must build its own distinct personality as a native Android automation & voice agent.
- **Dedicated Settings button (Cài đặt):** Always provide a clear, accessible **Settings button** on the main surface opening a clean, flat customization hub where users can configure everything expected of a power AI agent:
  - AI Providers & Models (API keys, endpoints, Web Session Bridge accounts)
  - Voice, TTS engine & Wake Word mode
  - Trigger methods (Smart Sidebar, Volume-Down hold, Floating Bubble, Quick Tile)
  - Safety Guardrails & OEM Permission health
- **NO deep branching navigation ("cành cây"):** Even with full customization in Settings, keep it **flat and scannable** (grouped cards/toggles in 1 clean scrollable Settings screen or bottom sheet — max 2 levels deep, no tangled sub-menu trees).
- **AMOLED-first restraint:** Clean dark canvas (`#0D0D0F`), elevated surfaces (`#18181C`), subtle hairline borders (`#2A2A32`), crisp typography (`#F4F4F6`), reserving MAI's accent colors (`#38BDF8` / `#818CF8` / `#F43F5E` emergency stop) for live AI state, voice orb, and glowing execution edge.
- **Zero AI slop:** No loud purple→pink gradients, no decorative emojis as UI icons (Material Icons / clean vectors only).
- **Glassmorphism restraint:** Use subtle translucent fills (`alpha 0.78-0.90`) and 1dp hairline borders instead of heavy full-screen `Modifier.blur()` on Android 8–12 or 4GB RAM devices.

## 2. Modern Jetpack Compose Rules (Kotlin 2.0+)
1. **Lifecycle-safe state collection:** Always prefer `collectAsStateWithLifecycle()` over `collectAsState()` for `StateFlow` in screens and overlays.
2. **Unidirectional Data Flow (UDF):** Composables receive immutable UI state + event lambdas. Never call Room, OkHttp, or `AccessibilityNodeInfo` directly inside a composable.
3. **Stable recomposition:** Pass `@Immutable` / `@Stable` state classes, provide stable `key = { ... }` in `LazyColumn`/`LazyRow`, and defer rapidly changing values (like voice RMS or animation progress) to lambda modifiers (`Modifier.graphicsLayer { ... }`).
4. **Touch & Accessibility:** Minimum `48.dp` interactive touch targets, clear `contentDescription` on icon-only buttons, edge-to-edge `Scaffold` insets handling (`enableEdgeToEdge()`).
5. **RAM 4GB discipline:** Avoid loading oversized bitmaps into Compose state; keep composables lean and provide `@Preview` functions for standalone review.

## 3. Pre-Delivery UI Checklist
- Looks distinctly like MAI (original identity, calm & spacious, not a clone of any existing app)
- Includes direct Settings access with flat, scannable customization (<= 2 levels, zero spaghetti menu branches)
- Uses theme tokens from `MaiTheme` (no stray hardcoded hex colors inside components)
- Supports Vietnamese diacritics cleanly with comfortable line-height
- Verified no blocking work runs on Main Thread
