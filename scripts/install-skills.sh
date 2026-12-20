#!/usr/bin/env bash
set -euo pipefail

# Install verified community agent skills from skills.sh for local AI coding agents
# (Claude Code, Codex, Cursor, Gemini CLI, etc.)
# Repo-local MAI skills already live under .agents/skills/mai-*

echo "Installing verified UI/UX, Compose, Animation, and Brainstorming skills..."

npx -y skills add nextlevelbuilder/ui-ux-pro-max-skill@ui-ux-pro-max -y || true
npx -y skills add anthropics/skills@frontend-design -y || true
npx -y skills add obra/superpowers@brainstorming -y || true
npx -y skills add anhvt52/jetpack-compose-skills -y || true
npx -y skills add mblode/agent-skills@ui-animation -y || true

echo "Done! All skills installed alongside built-in .agents/skills/mai-* skills."
