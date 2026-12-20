# Constructor Beta 1.2

## 1.2.1 — local preview, unreleased

### Startup correction

- Initialize ProjectStore before reading projects in both DesktopRepository and ProjectRepository. The previous preview crashed on macOS before showing the window.
- Restore the missing app_icon.png from AppIcon.icns for the desktop window and tray.
- Use Constructor as the application name, window title and tray label. Retain the version in package metadata and the About view.

- The simulator and debugger share condition comparison rules. The simulator chooses the branch from the result, omits the success message on failure, resolves legacy fallback IDs, and limits traversal to 64 distinct blocks.
- Disabled blocks no longer participate in simulator routing, debugger entry selection or Aiogram handlers. The debugger no longer defaults to the first block for unknown input.
- Explicit inline button targets take priority in the simulator and generated Telebot routing. Graph Python, C++ and Telebot use a common fallback for blank callback data and reject ambiguous explicit links.
- The canvas and project diagnostics flag invalid regex patterns, unavailable targets and conflicting button links. Validation reports invalid generator arguments as errors.
- Python framework templates now distinguish regex from exact text triggers. Telebot and Aiogram generate quoted callback buttons using JSON string literals.
- Updated Android versionCode to 4, desktop metadata, visible version labels and packaging metadata.

### Included fixes from the preceding local 1.2 hotfix on 23be2f63

### Visual editor and generated bots

- Preserve alternate reply text when inserting or duplicating blocks. The debugger only follows legacy fallback values that resolve to node IDs.
- The debugger now understands numeric >=, uses zero for missing variables and matches contains without case sensitivity.
- Generated Telebot handlers call indexed steps for ordinary next, success and failure edges. Execution stops at repeats or after 64 steps. Disabled nodes are omitted. An explicit missing target causes generation to fail. Conditional checks now read per-user and shared state and implement equality, inequality, numeric comparisons and substring matching. A failed invoice send stops that step.
- Generated Aiogram and Telebot programs report an error for missing and sample tokens instead of sleeping indefinitely. Telebot calls get_me before polling. Exceptions escaping polling are no longer converted into idle loops.
- Native C++20 and standard-library Python graph runners skip invalid regular expressions and null replies. The native runner also accepts a null next field.

### Projects and recovery

- Android and Desktop share a project store and retain the prior readable workspace as bot_projects.json.previous. If loading fails, the store tries that snapshot. Before a subsequent save it copies the unreadable file to bot_projects.json.damaged-<timestamp>. Recovery is currently silent in the UI.
- The full-workspace import path checks format 2.0, required arrays, project IDs and essential collections. It merges projects by ID in one locked write, preserves unrelated projects and waits for completion before reporting success. An existing project with a matching ID is replaced. Plugins and appearance remain separate writes.
- These local snapshots can contain credentials. Keep them private.

### Desktop and VPS

- Desktop now uses the shared entry point selection for Python and C++, including .cxx. An old process can no longer remove a different process from the tracking map on normal completion.
- Desktop skips pip when requirements match the saved copy in the virtual environment. Recreate the environment when changing interpreters.
- VPS provisioning selects Python or native compiler and libcurl packages, omits the blanket system upgrade, delegates language-specific startup to start.sh, checks service activation or background PID and reports process startup separately from connectivity.

### Scope and remaining work

- This preview has no published release tag. The two older source tarballs are excluded from the updated source ZIP to prevent accidental use of stale copies. The patch leaves them untouched.
- Telebot does not implement full graph equivalence for media, waits, custom operations and all callback patterns. Aiogram, graph Python, C++ and the simulator still differ. The C++ graph runner does not implement all stateful blocks. Invalid regular expressions should also receive an editor diagnostic.
- Stars fulfillment and payment deduplication are incomplete. Do not use this candidate to deliver paid products. Provider readiness, rapid restarts during preparation, cache invalidation beyond requirements changes, recovery notifications and atomic restore across all settings remain open.
- No Discord adapter, hosted worker or multi-tenant service ships in this change.

## 1.2.0 — 2026-12-19

- Published Android, macOS and Windows release assets.
- Added visual bot scenarios, project import, simulator, source editing and runtime management.
- Added checks for imported project structure and possible secrets.

## Previously planned

- Public documentation and onboarding improvements.
