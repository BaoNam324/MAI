---
name: mai-product-ideation
description: Brainstorm, validate, and prioritize high-utility, signature Android AI assistant features for MAI (including self-evolving harness patterns) and register them in PLAN.md.
---

# MAI Product Ideation & Signature Innovation Skill

Use this skill whenever asked to propose new features, invent a unique signature capability for MAI, redesign user flows, or update the **Signature Innovation Lab** in `PLAN.md`.

## 1. Hard Constraint Gate (Before Suggesting Any Feature)
Every proposed feature MUST pass all 4 gates:
1. **Zero-Dependency:** Works in a single `.apk` — NO Root, NO Shizuku, NO Wireless ADB, NO PC companion.
2. **Device Floor:** Works on `minSdk = 26` and 4GB RAM without draining battery in the background.
3. **ROM Reality:** Explicitly states how it behaves on Chinese ROMs (OriginOS, HyperOS, ColorOS) where background services and default Assistant settings are restricted.
4. **Safety & Privacy:** Classifies risk (`low`/`medium`/`high`) and defines guardrail behavior (confirmation dialog, emergency stop, or anonymized local-only processing).

## 2. Signature Innovation Requirement (1 Unique Idea per AI)
Each AI collaborating on MAI should contribute at least one distinctive, high-leverage idea (e.g., fail-closed self-improvement like Harness² in `INN-01`, adaptive haptic language, zero-code routine synthesis, contextual triggers) rather than generic boilerplate.

For every proposal, include:
- **Problem / Everyday Friction:** What real phone task gets dramatically faster, smarter, or hands-free?
- **Core Mechanism & Fail-Closed Quality:** How it works locally/with AI and how it avoids regressions or bloat.
- **Architecture Fit:** Exact target packages (`ai/`, `engine/`, `overlay/`, `voice/`, `data/`) respecting module boundaries.
- **Approach Options & Trade-off:** Compare 2–3 approaches (speed vs. battery vs. API cost) and recommend the cleanest MVP.
- **PLAN.md Sync (Mandatory):** Assign the next `INN-XX` ID in Section 4 (`Signature Innovation Lab`) of `PLAN.md`, add its MVP checklist, set status (`Proposed` / `Approved` / `In Progress` / `Shipped`), and log the update in Section 5 (`Handoff Log`).
