# Working preferences

- Use the user's configured Git identity for every commit. Check `git config user.name` and
  `git config user.email` before committing; never use a ChatGPT/Codex identity or add AI co-authors.
- For changes to app behaviour or UI, also test the relevant flow on an Android emulator whenever
  one is available. Read `.claude/skills/test-devices/SKILL.md` for the project's device workflow.
  Prefer the emulator over physical devices, install the current build, exercise the changed flow,
  and inspect screenshots and crashes. Automated unit/Compose tests supplement this device check.
  Report which device/build was tested and any test data left behind; if device testing is blocked,
  explain what prevented it rather than claiming it passed.
