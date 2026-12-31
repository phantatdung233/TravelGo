# TravelGo

Monorepo for HCMC bus transit lookup & routing across three stacks:
- `app/` — Single-module Android app (Package-by-Feature, Kotlin + Jetpack Compose M3, Dagger Hilt KSP, `minSdk = 26`, `targetSdk = 37`, `com.travelgo.app`). No embedded baseline assets or Firebase dependencies; syncs immutable `.zip` snapshots over HTTP (`InitialSyncScreen` on cold start, offline cache thereafter) while keeping user data local in Room v4.
- `backend/` — Node.js (`>= 22.5`), TypeScript, Fastify 5 (`@fastify/static` same-origin SPA), `@libsql/client` (local SQLite WAL + FK for dev/test; Turso Cloud in production). Source of truth for transit data (`DRAFT`/`PUBLISHED`/`ARCHIVED` routes), graph validation, SemVer `.zip` snapshot publishing, monotonic SemVer rollback, road auto-snap proxy, and `ReleaseStorage` abstraction (`LocalDiskReleaseStorage` for dev; `GitHubReleaseStorage` + `gh-pages` for free production). Initial 118-route `.xyz` seed lives in `backend/seed/raw/`.
- `admin-web/` — React 19 + Vite + TypeScript + Tailwind + Leaflet SPA for managing routes, stops, direction visits/polylines, validation, publish, and rollback.

## Android package layout (`app/src/main/java/com/travelgo/app`)

- Root (`TravelGoApplication`, `MainActivity`) — Hilt composition root & cold-start `InitialSyncScreen` gate.
- `navigation` — `MainScaffold`, `TravelGoBottomBar`, `TopLevelDestination`, `TravelGoNavHost`.
- `core.{model,domain,baseline,database,location,designsystem}` — Pure-Kotlin models/contracts, Room v4 + DAOs, baseline snapshot parser/repository, location provider, M3 theme, `App*` components, `TravelGoMap`.
- `feature.{home,map,routes,journey,favorites,placesearch,history,fareguide,dataupdate,settings}` — 10 isolated features (cross-feature imports forbidden; enforced by Gradle guards).
- Test-only 118-route snapshot fixture lives in `app/src/test/resources/baseline/` (never packaged into APKs).

## Build, seed & verification

### Backend (`backend/`)
- Install & seed (`1.0.0` into SQLite + `ReleaseStorage`): `cd backend && npm ci && npm run seed`
- Dev / prod server: `npm run dev` | `npm run build && npm start`
- Full check: `cd backend && npx tsc --noEmit && npm test && npm run build`

### Web Admin (`admin-web/`)
- Install & dev server (`:5173`, proxies `/api` & `/health` to `:3001`): `cd admin-web && npm ci && npm run dev`
- Full check: `cd admin-web && npx tsc --noEmit && npm test && npm run build`

### Android (`app/`)
- Full check + Debug/Release APKs + androidTest compile: `./gradlew check :app:assembleDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin`
- Architecture guards: `./gradlew :app:verifyDomainPurity :app:verifyUiAntiSlop :app:verifyFeatureIsolation`
- Unit & host Compose/Hilt tests (100% offline): `./gradlew :app:testDebugUnitTest`
- Instrumented tests (device/emulator): `./gradlew :app:connectedDebugAndroidTest`
- Live Backend ↔ Android snapshot verification (opt-in against a running seeded backend):
  `./gradlew :app:testDebugUnitTest --tests com.travelgo.app.acceptance.BackendSnapshotContractTest -DTRAVELGO_LIVE_BACKEND_URL=http://127.0.0.1:<port> -DTRAVELGO_LIVE_ADMIN_TOKEN=<password>`

## Android two-phase execution workflow

Run Android feature or refactor work in two phases, in order:

1. **Phase 1: Logic & state first.** Build and test `core/{model,domain}` or `feature/<name>/domain/`, `data/` adapters + `di/` bindings, and screen `UiState` / `@HiltViewModel`.
   - *Completion criterion*: `./gradlew :app:testDebugUnitTest :app:verifyDomainPurity :app:verifyFeatureIsolation` passes.
2. **Phase 2: UI assembly & verification.** Follow `DESIGN.md` using `androidx.compose.material3` primitives and `core/designsystem` (`App*` components, `MaterialTheme.colorScheme`, `MaterialTheme.typography`, `Shapes`, `Spacing`), covering `Loading`, `Empty`, `Error`, and `Success`.
   - *Completion criterion*: `./gradlew check :app:assembleDebug` passes (all 3 guards, Android Lint, and host Compose tests at `1.0` and `1.3` font scales).

## Reference docs (read when relevant)

- Backend & Web Admin setup, API contract, `API_BASE_URL` override, backup, and `ReleaseStorage` (`LocalDiskReleaseStorage` / `GitHubReleaseStorage` / S3/R2): `docs/backend-admin.md`
- Free $0 production architecture, Render/Turso/GitHub Pages & Releases deploy, Android release signing & wizard: `docs/production-deploy.md`
- Material 3 design tokens & anti-slop rules (Android UI work): `DESIGN.md`
- Canonical Vietnamese transit & UI terms: `GLOSSARY.md`
- Architecture Decision Records (trade-offs & superseded decisions): `docs/adr/`
