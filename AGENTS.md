# TravelGo

Single-module Android app (Kotlin + Jetpack Compose Material 3, `minSdk = 26`, `targetSdk = 37`, namespace `com.example.travelgo`).

## Build & verification

- Full check (unit/UI tests + lint + purity & anti-slop guards): `./gradlew check`
- Build debug APK: `./gradlew :app:assembleDebug`
- Unit & host Compose UI tests: `./gradlew :app:testDebugUnitTest`
- Instrumented tests (emulator/device): `./gradlew :app:connectedDebugAndroidTest`
- Baseline data validation & tests: `python3 -B data/tools/validate.py && python3 -B -m unittest discover -s data/tools`

## Two-phase execution workflow

Run feature or refactor work in two phases, in order:

1. **Phase 1: Logic & state first.** Build and test `domain/` models and algorithms, `data/` repositories and adapters, and screen `UiState` / `ViewModel`.
   - *Completion criterion*: `./gradlew :app:testDebugUnitTest :app:verifyDomainPurity` passes.
2. **Phase 2: UI assembly & verification.** Follow `DESIGN.md` and build Compose UI from `androidx.compose.material3` primitives, `MaterialTheme.colorScheme` roles, `MaterialTheme.typography`, `Shapes`, and `Spacing` tokens, covering `Loading`, `Empty`, `Error`, and `Success`.
   - *Completion criterion*: `./gradlew check :app:assembleDebug` passes (`:app:verifyUiAntiSlop`, Android Lint, and host Compose UI tests at `1.0` and `1.3` font scales).

## Design & domain docs

- Design system: `DESIGN.md`
- Domain glossary: `GLOSSARY.md`
- Architecture Decision Records: `docs/adr/`
