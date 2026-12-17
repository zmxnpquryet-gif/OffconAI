# Sea Glass — vendored source

This directory records provenance for the Sea Glass material and component
implementation embedded in `:shared-ui`.

- Upstream: <https://github.com/mttmcknn/sea-glass>
- Published artifact: `dev.mttmcknn:sea-glass:0.1.0` (Maven Central)
- License: Apache-2.0 — see [LICENSE](LICENSE)
- Source snapshot: 0.1.0 metadata/android/skiko sources jars
- Vendored into:
  - `shared-ui/src/commonMain/kotlin/dev/mttmcknn/seaglass/`
  - `shared-ui/src/androidMain/kotlin/dev/mttmcknn/seaglass/`
  - `shared-ui/src/desktopMain/kotlin/dev/mttmcknn/seaglass/`

No optical or rendering code was changed. The optional Material 3 adapters
(`SeaGlassMaterialTheme`, the palette factories that read `MaterialTheme`, and
the Android dynamic-color helper) were removed so `:shared-ui` keeps its
zero-Material dependency policy and neither the Android app nor the desktop
image resolves any new external design dependency. `LocalSeaGlassContentColor`
replaces Material 3's `LocalContentColor`.
