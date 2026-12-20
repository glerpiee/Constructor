# Constructor 1.2.1 / Material 3 Expressive

Baseline 23be2f63 plus isolated startup and generator fixes. Kotlin 2.2.10, Compose Multiplatform 1.9.3, shared Material 3 1.10.0-alpha05, AGP 9.5.1, Gradle 9.6.0. Preserve pinned dependencies. Main CI run 50519536661 successful. Open PR search empty at audit. Desktop and Android unit suites passed locally before redesign.

## Audit and sequence
1. Keep Android and desktop platform pickers, runtime, native installers, VPS launchers and backup APIs separate. Both roots already share navigation, theme, editor, importer and simulator. Use existing MotionScheme, system palette, light/dark, custom seeds and reduced-motion preference.
2. Centralize motion, touch sizes and semantic shapes. Replace repeated modal transitions with bounds measured in the window, fixed destination layout, animated clipping and reversible dismissal.
3. Prioritize creation and import from the projects dashboard. Avoid unmounting form state on window resize. Only show loading during real work.
4. Use a scrolling dashboard with adaptive tile groups and an accessible compact list. Keep existing navigation destination keys. Persist project metadata with backward-compatible defaults.
5. Keep graph coordinates and source ownership stable. Validate snap candidates and use the same policy for auto-connect. Keep the existing undo stacks and multi-selection. Make import review explicit before saving. Preserve the original source for unsupported code.
6. Extend shared controls to chat, terminal, plugins and settings. Avoid per-frame full-tree recomposition. Exercise desktop previews and Android tests, lint, packaging, source checks, then open a draft PR. Never merge automatically.

## Risks
Project JSON is monolithic. Avoid writes on every drag frame. Imported Python is parsed heuristically. The simulator and generated code have distinct capabilities. Rendering does not establish runtime parity. The desktop preview suite is not an Android device test.
