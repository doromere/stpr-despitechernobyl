---
trigger: always_on
---

# Despite Chernobyl — Project Rules for Antigravity

## Project Overview
- **Mod:** `Despite Chernobyl` (`despitechernobyl`, v`0.2.0`), Minecraft **1.12.2**, Forge `14.23.5.2860`, JDK 8, UTF-8 compilation (`build.gradle`).
- **Strategy (Line A):** Prototype in Minecraft 1.12.2 with strict separation between pure game rules and Minecraft integration so core logic can later move to another engine if decided after the vertical slice (`docs/10-engine-and-graphics-strategy.md`).

## Architecture Boundary (Strict)
- `src/main/java/ru/despitechernobyl/core/` — pure Java game logic & math. **Never import** `net.minecraft.*`, `net.minecraftforge.*`, `org.lwjgl.*`, or `ru.despitechernobyl.mc.*`. Verified by `CoreIsolationTest` (`gradlew test`).
- `src/main/java/ru/despitechernobyl/mc/` — Minecraft/Forge adapter (blocks, items, capabilities, network packets, commands, `mc/client` rendering/HUD/shaders, `mc/config`).
- Put everything expressible without blocks/players/GL into `core/` and cover it with JUnit 4 tests.

## Source of Truth Docs (Read Relevant Ones Before Editing)
- [CLAUDE.md](../../CLAUDE.md) — detailed project log, implemented systems, author decisions, paused features (e.g., M5 weapons on hold; M1.14 polygon/pixelation fix in queue; emission rework planned later), and rendering gotchas (e.g., never call `GL11.glClearColor` directly without restoring state; `HudVisibility.isHidden()` instead of `hideGUI`; render perf rules).
- [docs/02-roadmap.md](../../docs/02-roadmap.md) — milestones `M0`–`M10` and current status.
- [docs/04-architecture.md](../../docs/04-architecture.md) — package map.
- [docs/07-open-questions.md](../../docs/07-open-questions.md) — resolved decisions and open questions.
- [docs/35-git-guide.md](../../docs/35-git-guide.md) — git workflow for the author.

## Collaboration & Workflow Rules
- **Language & Style:** Communicate in Russian, clearly and simply; explain code structure and "why" along the way. Never write or modify code when the author says «пока ничего не делай».
- **Pre-Mechanic Interview (Mandatory, 2026-11-27):** Before designing or coding ANY new mechanic (or major rework of an existing mechanic), always conduct a survey/interview with the author first to clarify rules, balance, and UI expectations; wait for answers and explicit approval before writing code.
- **UI & Canvas Design Rule:** Do NOT blindly copy-paste the centered gray rectangular `GuiCanvasScreen` panel layout across unrelated screens/actions. Always ask the author for confirmation before changing canvas layout or geometry on a screen.
- **Git Branch:** Active development branch is `claude/ecstatic-rubin-vxwvit`. Do not create Pull Requests unless explicitly asked.
- **Ignore / Heavy Files:** Never commit `run/`, `build/`, `.gradle/`, `.idea/`, or large raw `.blend`/PBR files (>50 MB). Note that `run/config/despitechernobyl-gameplay.cfg` is gitignored.
- **Verification Honesty:** Strictly separate what was verified automatically (`gradlew test`, `gradlew build`, headless client) from what only the author can verify in-game on their GPU/PC (FPS, visual polish, feel).
- **Third-party Assets & Mods:** The author explicitly accepted licensing risks for X-Ray assets (e.g. skyboxes, `fuzz_model`, `prusin.glb`) and external mods (`Custom NPCs`, `WorldEdit` kept separate in `run/mods`, not in repo). Do not lecture or repeatedly remind about licensing unless reaching a major public launch/monetization milestone.
