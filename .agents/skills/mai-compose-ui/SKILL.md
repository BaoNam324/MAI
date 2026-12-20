---
name: mai-compose-ui
description: Design and implement production-grade Jetpack Compose Material 3 UI for MAI (Kotlin 2.0, minSdk 26, targetSdk 35, 60-120fps on 4GB RAM devices) with strict flat UX (no deep branching trees).
---

# MAI Compose UI & Design System Skill

Use this skill whenever designing, building, reviewing, or refactoring screens, cards, overlays, or themes in `app/src/main/java/com/mai/agent/ui/`, `onboarding/`, or `overlay/`.

## 1. Visual Identity & Flat Architecture (Anti-Branching Rule)
- **NO deep branching navigation ("cành cây"):** Never build deeply nested sub-menus, tangled multi-level settings trees, or cluttered tab-inside-tab hierarchies. Keep user journeys **flat (max 2 levels deep: primary canvas/orb → 1 focused bottom sheet or clean screen)**.
- **Seamless feature integration:** When adding new or signature features, integrate them as contextual chips, smart cards, or natural voice/command intents instead of spawning new top-level tabs or nested menu branches.
- **Avoid generic templates:** Do NOT scatter purple→pink gradients, hardcoded `16.dp` literals everywhere, or decorative emojis as UI icons. Use Material Icons / crisp vector icons exclusively.
- **AMOLED-first surface system:** Primary canvas `#0B0D12`, elevated card `#151923`, subtle border `#232938`, primary accent `#38BDF8` (cyan sky), secondary accent `#818CF8` (indigo), danger/stop `#F43F5E`, success `#10B981`.
- **Hierarchy & Contrast:** Maintain WCAG AA contrast (`>= 4.5:1` for body text, `>= 3:1` for large labels). Keep badge meaning semantic with icon + text (never rely on color alone).
- **Glassmorphism restraint:** Use subtle translucent fills (`alpha 0.72-0.88`) and 1dp hairline borders instead of heavy full-screen `Modifier.blur()` on Android 8–12 or 4GB RAM devices.

## 2. Modern Jetpack Compose Rules (Kotlin 2.0+)
1. **Lifecycle-safe state collection:** Always prefer `collectAsStateWithLifecycle()` over `collectAsState()` for `StateFlow` in screens and overlays.
2. **Unidirectional Data Flow (UDF):** Composables receive immutable UI state + event lambdas. Never call Room, OkHttp, or `AccessibilityNodeInfo` directly inside a composable.
3. **Stable recomposition:** Pass `@Immutable` / `@Stable` state classes, provide stable `key = { ... }` in `LazyColumn`/`LazyRow`, and defer rapidly changing values (like voice RMS or animation progress) to lambda modifiers (`Modifier.graphicsLayer { ... }`).
4. **Touch & Accessibility:** Minimum `48.dp` interactive touch targets, clear `contentDescription` on icon-only buttons, edge-to-edge `Scaffold` insets handling (`enableEdgeToEdge()`).
5. **RAM 4GB discipline:** Avoid loading oversized bitmaps into Compose state; keep composables lean and provide `@Preview` functions for standalone review.

## 3. Pre-Delivery UI Checklist
- Navigation stays flat (<= 2 levels, zero spaghetti menu branches)
- Uses theme tokens from `MaiTheme` (no stray hardcoded hex colors inside components)
- Supports Vietnamese diacritics cleanly with comfortable line-height
- Cleanly handles loading, empty, permission-missing, and error states
- Verified no blocking work runs on Main Thread
