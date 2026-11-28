# Agent Guidelines: Codebase Graph, Analysis & Documentation

To maintain architectural clarity and understand dependencies, this project utilizes **Graphify**. All generated graph outputs, summaries, and structural maps are stored in the `graphify-out/` folder. Changes, severity evaluation, and release steps are documented in `docs/updates/` (see section 3).

---

## 1. Reading Architectural Data

- **Source of Truth:** Always consult the files inside the `graphify-out/` folder when exploring module dependencies, cross-cutting components, or unfamiliar parts of the codebase.
- **Scope:** Rely on these pre-analyzed maps to trace references before making multi-file modifications or refactoring core layers.

---

## 2. Updating the Graph After Changes

- **Trigger condition:** Whenever you make structural changes (such as adding/deleting files, moving classes, or changing significant module imports/dependencies), you must update the graph.
- **Execution:** Run the graphify command to regenerate the contents of the `graphify-out/` folder:

```bash
graphify
```

---

## 3. Documentation & Update Releases

### 3.1 Every change must be documented

- **Mandatory:** Every code, content, config, or asset change (features, fixes, refactors, optimizations) must be recorded in the `docs/` folder before the task is considered complete.
- **Location:** Update notes live in **`docs/updates/`**.
- **File name:** The file name is the **current update number + 1**:
  - Find the highest numbered file in `docs/updates/` (for example `1.md`, `2.md`).
  - The next update is `highest + 1` (for example, if `2.md` exists, create `docs/updates/3.md`).
  - If the folder is empty or does not exist yet, start at `docs/updates/1.md`.
  - Update numbers are sequential and are separate from the semantic version number.
- **Required contents:** Each update document must include:
  - Title, date, and a one-paragraph summary of the work.
  - Changes grouped by module/platform (`core`, `desktop`, `android`, docs/tooling).
  - Verification performed (commands run, tests passed, and anything still pending such as device/emulator checks).
  - Severity evaluation: **major** or **minor** (see 3.2), with a one-line rationale.
  - Known limitations or unverified runtime behavior.
- **Keep phase docs aligned:** Update `docs/STATUS.md` and `docs/TASKS.md` when the change affects phase status, scope, or tracked tasks.

### 3.2 Evaluate the update severity

- **Major update:** a large batch of changes, new features/screens/flows, cross-cutting architecture changes, or changes that can break existing behavior.
- **Minor update:** small fixes, copy/visual tweaks, isolated optimizations, or maintenance with no new behavior.
- Record the evaluation in the update document as `Severity: major` or `Severity: minor`. When in doubt, mark it minor and let the developer escalate it before release.

### 3.3 When the developer says "make an update"

Only run this workflow when the developer explicitly asks to make an update (or uses equivalent wording). Ordinary change tasks end with the update document, not a version bump or release build.

1. **Review the accumulated update doc(s)** since the last release and confirm whether the batch is a major or minor update.
2. **Bump `version.properties`** (the single source of truth):
   - **Major update:** increment the major component (`X.0.0`), e.g. `0.1.0 → 1.0.0`.
   - **Minor update:** increment the minor component (`x.Y.0`), e.g. `0.1.0 → 0.2.0`.
   - Patch releases (`x.y.Z`) are reserved for hotfixes explicitly requested by the developer.
   - While the project is pre-1.0, the developer may prefer a smaller step: a major update may be released as a minor bump (`0.1.0 → 0.2.0`). Record the chosen version in the update document.
3. **Finalize the update document:** add the release version line (for example `Release version: 0.2.0`) and make sure it matches `version.properties`.
4. **Rebuild the release applications:**
   ```powershell
   .\gradlew.bat :desktop:packageRelease :android:packageReleaseArtifacts
   # or, with the helper CLI:
   .\ce release all
   ```
   Release output goes to `output/v<version>/` and must contain `manifest.json`, `checksums.sha256`, the desktop app image, and the Android APK.
5. **Verify and report:** confirm the artifacts exist under `output/v<version>/` and report the new version plus artifact paths in the final summary.
6. **Do not bump the version or rebuild releases** for normal change tasks. Leave `version.properties` and `output/` untouched until the developer requests an update.
