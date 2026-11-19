# TravelGo

Single-module Android app (Kotlin + Jetpack Compose, namespace `com.example.travelgo`).

## Build & test

- Build debug: `./gradlew :app:assembleDebug`
- Unit tests: `./gradlew :app:testDebugUnitTest`
- Instrumented tests: `./gradlew :app:connectedDebugAndroidTest` (needs a device or emulator)

## Task implementation guides

`docs/tasks/TASK-01.md` … `TASK-13.md` are the single source of truth for what to build.
Before starting work on a ticket, read its file in full (context, step-by-step guide, DoD, edge cases, testing). The matching GitHub issue is generated from that file, so never edit the issue body directly.

## Design docs

`docs/design/DESIGN-BRIEF.md`, `WIREFRAMES.md`, `DELIVERY-PLAN.md`, `FIGMA-ALIGNMENT.md` — UI must follow Material 3 + dynamic color as described there.

## Agent skills

### Issue tracker

Issues live in GitHub Issues on `phantatdung233/TravelGo`, driven via the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

`triage` uses the five default labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
