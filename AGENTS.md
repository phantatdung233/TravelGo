# TravelGo

Single-module Android app (Kotlin + Jetpack Compose, namespace `com.example.travelgo`).

## Build & test

- Build debug: `./gradlew :app:assembleDebug`
- Unit tests: `./gradlew :app:testDebugUnitTest`
- Instrumented tests: `./gradlew :app:connectedDebugAndroidTest` (needs a device or emulator)

## Agent skills

### Issue tracker

Issues live in GitHub Issues on `phantatdung233/TravelGo`, driven via the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

`triage` uses the five default labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
