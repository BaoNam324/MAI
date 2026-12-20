---
name: mai-accessibility-engine
description: Engineering guidelines for MAI's Zero-ADB AccessibilityService engine, [1..N] UI tree compression, event-driven execution, and safety guardrails.
---

# MAI Zero-ADB Accessibility Engine Skill

Use this skill when implementing or modifying `app/src/main/java/com/mai/agent/engine/` or `ai/schema/`.

## 1. Core Performance Targets
- **UI Tree Compression:** Filter out non-interactive containers; keep `clickable`, `editable`, `scrollable` nodes indexed `[1..N]` with normalized `0..1000` center coordinates. Target `< 50ms` and `~150-250 tokens` per screen.
- **Execution Priority:**
  1. `intent` / `system_control` (~100ms, skips UI entirely)
  2. Direct node action (`ACTION_CLICK`, `ACTION_SET_TEXT` with full Vietnamese diacritics support, `ACTION_SCROLL_FORWARD/BACKWARD`) (`< 5ms`)
  3. Ultra-short `dispatchGesture()` fallback (`20-30ms` tap, `180ms` swipe)
- **Event-Driven Wait:** Wait on `TYPE_WINDOW_STATE_CHANGED` / `TYPE_WINDOW_CONTENT_CHANGED` with smart debounce (`~250ms`) and bounded timeout instead of blind `delay()`.
- **Early Stream Abort:** Use `StreamJsonParser` to trigger execution as soon as the first balanced JSON envelope completes.

## 2. Mandatory Safety Rules
- Never bypass `SafetyGuardrail` for `risk == "high"`, `confirm == true`, payments, transfers, data deletion, or outgoing messages.
- Validate `snapshot_gen` before node execution; if stale, re-compress screen before clicking.
- Always wire Emergency Stop overlay tap and user touch/power cancellation to immediately abort active batches.
