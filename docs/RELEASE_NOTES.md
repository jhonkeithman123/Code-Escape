# Code Escape — Release Notes

## 0.2.0 (2026-11-28)

### Highlights
- Fixed the HTML link question so the prompt shows `<a ______>Home</a>` and the input row frames the field as `<a [input] >Home</a>` on both desktop and Android.
- Named the eight selectable runner characters: male — Primo, Jeo Ong, Nathan, Robbie; female — Yza, Ghelee, Daniela, Bela.
- Improved the mobile typing experience: timer pauses while typing, typed answers survive a timeout, Submit is reachable above the keyboard, and the field stays visible.
- Hardened `./ce clean` to also remove stale build outputs (`build/`, `dist/`, `out/`, scratch under `.tmp/`), with a `--all` option to wipe `output/` too.

### Changes since 0.1.0
- **Core**: `LessonEngine.startNewLesson()` now preserves `syntaxPrefix`/`syntaxSuffix` (fixes data loss that hid the HTML link template on both platforms); added `CharacterNames` helper (display-only, no profile migration); regression test added.
- **Desktop**: `QuestionScreen.formatQuestionHtml()` escapes markup so code templates render literally; input row uses `BorderLayout` with height capped; `CharacterScreen`, `DashboardScreen`, `ProfileScreen` and the monolith show character names; `./ce clean [--all]` improvements.
- **Android**: question screen renders the prompt literally with prefix/suffix framing; mobile typing UX improvements (timer pause while focused, answer preservation on timeout, `imePadding`, `adjustResize`, inline Submit button with gold styling); character names across character select, dashboard, profile, and in-run labels.
- **Tooling/docs**: `ce clean [--all]`, update notes 2–8, release 0.2.0.

### Artifacts
- Desktop: `output/v0.2.0/desktop-exe/CodeEscape/CodeEscape.exe`
- Android: `output/v0.2.0/android/CodeEscape-0.2.0.apk`
- Manifest: `output/v0.2.0/manifest.json`
- Checksums: `output/v0.2.0/checksums.sha256`

### Known limitations
- Android UI was not exercised on a device/emulator (none available); verified by compile + unit tests and code inspection.
- Character names are derived at display time from gender + variant; persisted profiles are unchanged.
- `ce clean --all` also removes `output/` (release artifacts) — use with care.
