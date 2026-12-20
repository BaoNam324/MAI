---
name: mai-product-ideation
description: Brainstorm, validate, and prioritize high-utility Android AI assistant features for MAI before coding, ensuring Zero-Dependency and Chinese ROM compatibility.
---

# MAI Product Ideation & Feature Brainstorming Skill

Use this skill whenever asked to propose new features, redesign user flows, improve daily utility, or expand MAI's roadmap in `PLAN.md`.

## 1. Hard Constraint Gate (Before Suggesting Any Feature)
Every proposed feature MUST pass all 4 gates:
1. **Zero-Dependency:** Works in a single `.apk` — NO Root, NO Shizuku, NO Wireless ADB, NO PC companion.
2. **Device Floor:** Works on `minSdk = 26` and 4GB RAM without draining battery in the background.
3. **ROM Reality:** Explicitly states how it behaves on Chinese ROMs (OriginOS, HyperOS, ColorOS) where background services and default Assistant settings are restricted.
4. **Safety & Privacy:** Classifies risk (`low`/`medium`/`high`) and defines guardrail behavior (confirmation dialog, emergency stop, or local-only processing).

## 2. Structured Brainstorm Format
For each new feature idea, produce:
- **Problem / Everyday Friction:** What real phone task gets dramatically faster or hands-free?
- **Core UX Flow (1–3 steps):** How the user triggers it and what visual/voice feedback they get.
- **Architecture Fit:** Which package owns it (`ai/`, `engine/`, `overlay/`, `voice/`, `data/`) without breaking module boundaries.
- **Approach Options & Trade-off:** Compare 2–3 approaches (speed vs. battery vs. API cost) and recommend the simplest high-impact one.
- **MVP Scope & Acceptance Criteria:** Clear checklist ready to paste into `PLAN.md`.
