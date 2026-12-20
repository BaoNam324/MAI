---
name: mai-motion-animation
description: Engineer 60-120fps ChatGPT-inspired fluid voice orb animations, gentle springs, glowing edge borders, and subtle haptic choreography for MAI.
---

# MAI Motion & Animation Engineering Skill

Use this skill whenever adding, tuning, or reviewing animations, overlays, transitions, voice orb visuals, or haptic feedback in MAI.

## 1. Motion Personality: Calm, Fluid & Precision-Organic (ChatGPT Voice Feel)
- **Effortless, never jittery:** Smooth, calming organic motion inspired by ChatGPT Mobile & Voice Mode — fluid breathing orb, gentle sheet springs, and crisp micro-haptics without noisy arcade bounces.
- **Physical springs over rigid durations:** Use `spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)` for sheets/drawers/status pills and a subtle `dampingRatio = 0.82f` for floating bubble/orb interactions.
- **Asymmetric timing:** Routine UI entrances `180-260ms`, exits 30–50% faster (`120-160ms`). High-frequency feedback (press scale, emergency stop tap) responds immediately (`0ms` onset).
- **Spatial continuity:** Expand overlays and pill command bars from their trigger origin; avoid teleporting or scaling from `0f` (use `0.92f-0.96f` floor).

## 2. GPU-Only 60–120fps Rules
1. Animate inside `Modifier.graphicsLayer { alpha = ...; scaleX = ...; scaleY = ...; translationY = ... }` whenever possible to skip layout/recomposition phases.
2. Never animate `Modifier.padding`, `width`, or `height` every frame inside deep layouts during continuous voice RMS updates.
3. **Always support API 26–35:**
   - **Android 13+ (API 33+):** Optional AGSL `RuntimeShader` for the fluid luminous Voice Orb and Glowing Edge Border.
   - **Android 8–12 (API 26–32):** Smooth `Canvas` layered radial-gradient + harmonic cloud/wave fallback sharing the exact same state interface (`orbEnergy: Float`, `agentMode: AgentUiMode`).

## 3. Signature MAI Motion Patterns
- **Fluid Voice Orb:** Low-pass interpolate `onRmsChanged` (`lerp`) so audio spikes create soft, liquid swells rather than harsh jitter.
- **Glowing Edge Border (Agent Active):** Thin, serene perimeter glow while the Zero-ADB engine executes actions, immediately snapping off when Emergency Stop or user touch cancels execution.
- **Subtle Synchronized Haptics:** Soft, rhythmic haptic ticks on voice listen start, AI turn handoff, barge-in interrupt, and Emergency Stop confirmation.
- **Reduced Motion:** Respect system animator duration scale; replace spatial travel with crisp opacity fades without hiding state feedback.
