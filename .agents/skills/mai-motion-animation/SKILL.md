---
name: mai-motion-animation
description: Engineer 60-120fps springs, gestures, voice-reactive AGSL/Canvas orb animations, glowing edge borders, and haptic choreography for MAI.
---

# MAI Motion & Animation Engineering Skill

Use this skill whenever adding, tuning, or reviewing animations, overlays, transitions, voice orb visuals, or haptic feedback in MAI.

## 1. Motion Personality: Responsive & Precision-Organic
- **Physical springs over rigid durations:** Use `spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)` for floating cards/bubbles and `Spring.DampingRatioNoBouncy` for status transitions and sheets.
- **Asymmetric timing:** Routine UI entrances `180-280ms`, exits 30–50% faster (`120-180ms`). High-frequency feedback (press scale, emergency stop tap) responds immediately (`0ms` onset).
- **Spatial continuity:** Expand overlays and command bars from their trigger origin; avoid teleporting or scaling from `0f` (use `0.90f-0.96f` floor).

## 2. GPU-Only 60–120fps Rules
1. Animate inside `Modifier.graphicsLayer { alpha = ...; scaleX = ...; scaleY = ...; translationY = ... }` whenever possible to skip layout/recomposition phases.
2. Never animate `Modifier.padding`, `width`, or `height` every frame inside deep layouts during continuous voice RMS updates.
3. **Always support API 26–35:**
   - **Android 13+ (API 33+):** Optional AGSL `RuntimeShader` for the Voice Energy Orb and Glowing Edge Border.
   - **Android 8–12 (API 26–32):** Smooth `Canvas` radial-gradient + harmonic wave ring fallback sharing the exact same state interface (`orbEnergy: Float`, `agentMode: AgentUiMode`).

## 3. Signature MAI Motion Patterns
- **Voice Energy Orb:** Smooth RMS amplitude input with low-pass interpolation (`lerp`) so audio spikes breathe organically rather than jittering.
- **Glowing Edge Border (Agent Active):** Subtle breathing perimeter glow while the Zero-ADB engine executes actions, immediately snapping off when Emergency Stop or user touch cancels execution.
- **Synchronized Haptics:** Trigger subtle `HapticFeedbackType.TextHandleMove` / `LongPress` on voice activation, barge-in interrupt, and Emergency Stop confirmation.
- **Reduced Motion:** Respect system animator duration scale; replace large travel with crisp opacity fades without hiding state feedback.
