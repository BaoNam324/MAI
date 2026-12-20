---
name: mai-product-ideation
description: Brainstorm, validate, and prioritize one or more distinctive, high-utility Android AI assistant features per AI for MAI while enforcing flat, uncluttered UI design.
---

# MAI Product Ideation & Signature Innovation Skill

Use this skill whenever asked to propose new features, invent distinctive capabilities for MAI, redesign user flows, or update the **Signature Innovation Lab** in `PLAN.md`.

## 1. Hard Constraint Gate (Before Suggesting Any Feature)
Every proposed feature MUST pass all 5 gates:
1. **Zero-Dependency:** Works in a single `.apk` — NO Root, NO Shizuku, NO Wireless ADB, NO PC companion.
2. **Device Floor:** Works on `minSdk = 26` and 4GB RAM without draining battery in the background.
3. **ROM Reality:** Explicitly states how it behaves on Chinese ROMs (OriginOS, HyperOS, ColorOS) where background services and default Assistant settings are restricted.
4. **Flat & Clean Design (Anti-Branching):** Must NOT create deep nested menus or sprawling tree-like UI ("phân nhánh như cành cây"). Surface features cleanly via voice/command intent, contextual chips, or at most 1 focused sheet/card so the app stays sleek and first-party.
5. **Safety & Privacy:** Classifies risk (`low`/`medium`/`high`) and defines guardrail behavior (confirmation dialog, emergency stop, or anonymized local-only processing).

## 2. Signature Innovation Requirement (1+ Special Features per AI)
Each AI collaborating on MAI is encouraged to invent **1 or more truly special, memorable features** — not limited to self-improvement — that make MAI stand out as a daily-driver Android AI assistant (e.g., self-evolving harness, instant screen-context actions, one-tap routine capture, smart notification triage, adaptive voice/haptic UX, etc.).

For every proposal, include:
- **Problem / Everyday Friction:** What real phone task gets dramatically faster, smarter, or hands-free?
- **Core Mechanism:** How it works locally/with AI and how it stays lightweight and reliable.
- **Flat UX Integration:** Exactly how the user accesses it without adding menu clutter or deep navigation branches.
- **Architecture Fit:** Target packages (`ai/`, `engine/`, `overlay/`, `voice/`, `data/`) respecting module boundaries.
- **PLAN.md Sync (Mandatory):** Assign the next `INN-XX` ID in Section 4 (`Signature Innovation Lab`) of `PLAN.md`, add a concise checklist, set status (`Proposed` / `Approved` / `In Progress` / `Shipped`), and log the update in Section 5 (`Handoff Log`).
