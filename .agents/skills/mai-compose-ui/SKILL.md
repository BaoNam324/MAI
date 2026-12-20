---
name: mai-compose-ui
description: Design and implement production-grade Jetpack Compose Material 3 UI for MAI (Kotlin 2.0, minSdk 26, targetSdk 35, 60-120fps) with ChatGPT-inspired calm minimalism and strict flat UX (no deep branching trees).
---

# MAI Compose UI & Design System Skill

Use this skill whenever designing, building, reviewing, or refactoring screens, cards, overlays, or themes in `app/src/main/java/com/mai/agent/ui/`, `onboarding/`, or `overlay/`.

## 1. Visual Identity: ChatGPT-Inspired Calm Minimalism & Flat UX
- **Design Benchmark (ChatGPT Mobile Feel):** Clean, calm, spacious, and effortless.
  - **Monochrome-first palette:** Deep charcoal/AMOLED canvas (`#0D0D0F`), subtle elevated pills/cards (`#18181C`), hairline borders (`#2A2A32`), crisp off-white typography (`#F4F4F6`), muted secondary text (`#9CA3AF`). Reserve accent colors (`#38BDF8` sky / `#818CF8` indigo / `#F43F5E` emergency stop) strictly for live AI state, voice orb, and active status — never loud neon clutter.
  - **Single-focus layout:** Generous whitespace, bottom-anchored floating pill composer bar (text input + direct voice orb trigger), and a single clean drawer or bottom sheet for history/provider/permissions.
- **NO deep branching navigation ("cành cây"):** Never build deeply nested sub-menus, tangled multi-level settings trees, or tab-inside-tab hierarchies. Keep user journeys **flat (max 2 levels deep: primary canvas/orb → 1 focused bottom sheet or drawer)**.
- **Seamless feature integration:** Surface new or signature features through natural voice/command intents, contextual action pills, or 1 clean sheet instead of spawning new top-level tabs or nested menu branches.
- **Zero AI slop:** No loud purple→pink gradients, no decorative emojis as UI icons (Material Icons / clean vectors only), no cramped wall-of-cards dashboards.
- **Glassmorphism restraint:** Use subtle translucent fills (`alpha 0.78-0.90`) and 1dp hairline borders instead of heavy full-screen `Modifier.blur()` on Android 8–12 or 4GB RAM devices.

## 2. Modern Jetpack Compose Rules (Kotlin 2.0+)
1. **Lifecycle-safe state collection:** Always prefer `collectAsStateWithLifecycle()` over `collectAsState()` for `StateFlow` in screens and overlays.
2. **Unidirectional Data Flow (UDF):** Composables receive immutable UI state + event lambdas. Never call Room, OkHttp, or `AccessibilityNodeInfo` directly inside a composable.
3. **Stable recomposition:** Pass `@Immutable` / `@Stable` state classes, provide stable `key = { ... }` in `LazyColumn`/`LazyRow`, and defer rapidly changing values (like voice RMS or animation progress) to lambda modifiers (`Modifier.graphicsLayer { ... }`).
4. **Touch & Accessibility:** Minimum `48.dp` interactive touch targets, clear `contentDescription` on icon-only buttons, edge-to-edge `Scaffold` insets handling (`enableEdgeToEdge()`).
5. **RAM 4GB discipline:** Avoid loading oversized bitmaps into Compose state; keep composables lean and provide `@Preview` functions for standalone review.

## 3. Pre-Delivery UI Checklist
- Feels as calm, spacious, and effortless as ChatGPT Mobile
- Navigation stays flat (<= 2 levels, zero spaghetti menu branches)
- Uses theme tokens from `MaiTheme` (no stray hardcoded hex colors inside components)
- Supports Vietnamese diacritics cleanly with comfortable line-height
- Verified no blocking work runs on Main Thread
