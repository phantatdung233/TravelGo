# TravelGo

Single-module Android app organized by **Package-by-Feature** with Dagger Hilt (KSP) DI (Kotlin + Jetpack Compose Material 3, `minSdk = 26`, `targetSdk = 37`, namespace & `applicationId` = `com.travelgo.app`).

## Architecture overview

- `com.travelgo.app` — Hilt composition root (`TravelGoApplication`, `MainActivity`).
- `com.travelgo.app.navigation` — `MainScaffold`, `TravelGoBottomBar`, `TopLevelDestination`, `TravelGoNavHost` (UI composition root).
- `com.travelgo.app.core.{model,domain,baseline,database,location,designsystem}` — Shared pure-Kotlin models/contracts, Room v4 database + DAOs, baseline dataset loader, location provider, M3 theme, `App*` components, and `TravelGoMap`.
- `com.travelgo.app.feature.{home,map,routes,journey,favorites,placesearch,history,fareguide,dataupdate,settings}` — 10 isolated top-level features (each with lightweight `domain/`, `data/`, `di/`, `ui/` subpackages as needed; cross-feature imports are forbidden).
- `tools/baseline-data/{raw,scripts}` — Offline Python baseline dataset pipeline.

## Build & verification

- Full check (unit/UI tests + lint + all 3 architecture guards): `./gradlew check`
- Architecture guards individually: `./gradlew :app:verifyDomainPurity :app:verifyUiAntiSlop :app:verifyFeatureIsolation`
- Build debug APK: `./gradlew :app:assembleDebug`
- Unit & host Compose UI tests: `./gradlew :app:testDebugUnitTest`
- Compile instrumented tests: `./gradlew :app:compileDebugAndroidTestKotlin`
- Instrumented tests (emulator/device): `./gradlew :app:connectedDebugAndroidTest`
- Baseline data validation & tests: `python3 -B tools/baseline-data/scripts/validate.py && python3 -B -m unittest discover -s tools/baseline-data/scripts`

## Two-phase execution workflow

Run feature or refactor work in two phases, in order:

1. **Phase 1: Logic & state first.** Build and test `core/{model,domain}` or `feature/<name>/domain/` models and algorithms, `data/` repositories/adapters + `di/` Hilt bindings, and screen `UiState` / `@HiltViewModel`.
   - *Completion criterion*: `./gradlew :app:testDebugUnitTest :app:verifyDomainPurity :app:verifyFeatureIsolation` passes.
2. **Phase 2: UI assembly & verification.** Follow `DESIGN.md` and build Compose UI from `androidx.compose.material3` primitives, `core/designsystem` (`App*` components, `MaterialTheme.colorScheme` roles, `MaterialTheme.typography`, `Shapes`, and `Spacing` tokens), covering `Loading`, `Empty`, `Error`, and `Success`.
   - *Completion criterion*: `./gradlew check :app:assembleDebug` passes (`:app:verifyDomainPurity`, `:app:verifyUiAntiSlop`, `:app:verifyFeatureIsolation`, Android Lint, and host Compose UI tests at `1.0` and `1.3` font scales).

## Design & domain docs

- Design system: `DESIGN.md`
- Domain glossary: `GLOSSARY.md`
- Architecture Decision Records: `docs/adr/`
