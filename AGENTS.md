# TravelGo

Monorepo for HCMC bus transit lookup & routing across three stacks:
- `app/` — Single-module Android app (Package-by-Feature, Kotlin + Jetpack Compose M3, Dagger Hilt KSP, `minSdk = 26`, `targetSdk = 37`, `com.travelgo.app`). No embedded baseline assets or Firebase dependencies; syncs immutable `.zip` snapshots over HTTP (`InitialSyncScreen` on cold start, offline cache thereafter) while keeping user data local in Room v6 (`favorite_stops`, `favorite_routes`, `search_history`, `walk_route_cache`, `geocode_cache`; `favorite_places` dropped in `MIGRATION_5_6`).
- `backend/` — Node.js (`>= 22.0`), TypeScript, Fastify 5 (`@fastify/static` same-origin SPA), `@libsql/client` (local SQLite WAL + FK for dev/test; Turso Cloud in production). Source of truth for transit data (`DRAFT`/`PUBLISHED`/`ARCHIVED` routes), decomposed services (`services/transit/{routeOps,stopOps,directionOps}.ts` behind `TransitService`, `services/publishedDataset.ts`, `validationService.ts`, `releaseService.ts`, `routingSnapService.ts`), `bootstrapServer` lifecycle in `src/app.ts`, and `ReleaseStorage` factory (`storage/createReleaseStorage.ts` switching between `LocalDiskReleaseStorage` and `GitHubReleaseStorage` + `gh-pages`). Initial 118-route `.xyz` seed lives in `backend/seed/raw/`.
- `admin-web/` — React 19 + Vite + TypeScript + Tailwind CSS 4 (`@theme` semantic tokens in `src/index.css`) + Leaflet SPA for managing routes, stops, direction visits/polylines, validation, publish, and rollback. Uses shared primitives in `src/components/ui/` (`Card`, `FormField`, `ModalShell`, `StatusBanner`), feature panels in `src/components/{stops,releases}/`, and custom hooks in `src/hooks/` (`useLeafletMap`, `useDirectionEditor`, `useDirectionSnap`).

## Android package layout (`app/src/main/java/com/travelgo/app`)

- Root (`TravelGoApplication`, `MainActivity`) — Hilt composition root & cold-start `InitialSyncScreen` gate.
- `navigation` — `TravelGoAppEntry`, `MainScaffold`, `TravelGoBottomBar`, `TopLevelDestination`, `NavRoutes`, `TravelGoNavHost`.
- `core.{model,domain,baseline,database,location,di,designsystem}`:
  - `core/model` & `core/domain` — Pure-Kotlin models, `GeoMath`, `DebouncedGeocoder`, `GeocodeRateLimiter`, `ElapsedClock`, `UnifiedSearch`, `SimulatedBusTracker`, repository/service contracts.
  - `core/baseline` — `BaselineDataParser` & `BaselineDataRepository` (test-only `AssetDataRepository` lives in `app/src/test/`).
  - `core/database` — Room v6 (`TravelGoDatabase`, `MIGRATION_1_2`..`MIGRATION_5_6`, entities & DAOs).
  - `core/location` — `AndroidCurrentLocationProvider`, `LocationPermissionController`, `PlatformObservers`, `LocationConstants`.
  - `core/di` — `ClockModule`, `CoroutinesModule`.
  - `core/designsystem` — M3 theme (`Color`, `Type`, `Shape`, `Spacing`, `Theme`), shared `App*` components (`AppCards`, `AppDialogs`, `AppHeaders`, `AppSearchField`, `AppStates`, `BusBadges`, `KeyboardControls`, `MapPreviewOpenButton`, `PlacePickerSheet`, `SearchResultComponents`, `VerticalScrollbar`), and `TravelGoMap` (`map/*`).
- `feature.{home,map,routes,journey,favorites,placesearch,history,fareguide,dataupdate,settings}` — 10 isolated features (cross-feature imports forbidden; enforced by Gradle guards).
- Release R8/ProGuard rules live in `app/proguard-rules.pro`.
- Test-only 118-route snapshot fixture lives in `app/src/test/resources/baseline/` (never packaged into APKs).

## Code style & zero-comment policy

- **Zero comments in application source & test files**: Do NOT add comments (`//`, `/* */`, `/** */`, `{/* */}`, `<!-- -->`) inside `app/src/**`, `backend/src/**`, `backend/test/**`, or `admin-web/src/**`. Keep code self-documenting through clear naming and small functions.
- Operational comments are intentionally retained only in infrastructure/config files: `scripts/production-setup-wizard.sh`, `app/proguard-rules.pro`, `backend/.env.example`, `Dockerfile`, and `.gitignore`.

## Build, seed & verification

### Backend (`backend/`)
- Install & seed (`1.0.0` into SQLite + `ReleaseStorage`): `cd backend && npm ci && npm run seed`
- Dev / prod server: `npm run dev` | `npm run build && npm start`
- Full check: `cd backend && npm run typecheck && npm test && npm run build`

### Web Admin (`admin-web/`)
- Install & dev server (`:5173`, proxies `/api` & `/health` to `:3001`): `cd admin-web && npm ci && npm run dev`
- Full check: `cd admin-web && npm run typecheck && npm test && npm run build`

### Android (`app/`)
- Full check + Debug/Release APKs + androidTest compile: `./gradlew check :app:assembleDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin`
- All 4 Gradle guards (`check` runs the 3 architecture guards; Release build runs `verifyReleaseApiBaseUrl`):
  `./gradlew :app:verifyDomainPurity :app:verifyUiAntiSlop :app:verifyFeatureIsolation :app:verifyReleaseApiBaseUrl`
- Unit & host Compose/Hilt tests (100% offline): `./gradlew :app:testDebugUnitTest`
- Instrumented tests (device/emulator): `./gradlew :app:connectedDebugAndroidTest`
- Live Backend ↔ Android snapshot verification (opt-in against a running seeded backend):
  `./gradlew :app:testDebugUnitTest --tests com.travelgo.app.acceptance.BackendSnapshotContractTest -DTRAVELGO_LIVE_BACKEND_URL=http://127.0.0.1:<port> -DTRAVELGO_LIVE_ADMIN_TOKEN=<password>`

## Android two-phase execution workflow

Run Android feature or refactor work in two phases, in order:

1. **Phase 1: Logic & state first.** Build and test `core/{model,domain}` or `feature/<name>/domain/`, `data/` adapters + `di/` bindings, and screen `UiState` / `@HiltViewModel`.
   - *Completion criterion*: `./gradlew :app:testDebugUnitTest :app:verifyDomainPurity :app:verifyFeatureIsolation` passes.
2. **Phase 2: UI assembly & verification.** Follow `DESIGN.md` using `androidx.compose.material3` primitives and `core/designsystem` (`App*` components, `MaterialTheme.colorScheme`, `MaterialTheme.typography`, `Shapes`, `Spacing`), covering `Loading`, `Empty`, `Error`, and `Success`.
   - *Completion criterion*: `./gradlew check :app:assembleDebug` passes (all 3 architecture guards, Android Lint, and host Compose tests at `1.0` and `1.3` font scales).

## Reference docs (read when relevant)

- Backend & Web Admin setup, API contract, `API_BASE_URL` override, backup, and `ReleaseStorage` (`LocalDiskReleaseStorage` / `GitHubReleaseStorage` / S3/R2): `docs/backend-admin.md`
- Free $0 production architecture, Render/Turso/GitHub Pages & Releases deploy, Android release signing & wizard: `docs/production-deploy.md`
- Material 3 design tokens & anti-slop rules (Android UI & Web Admin `@theme`): `DESIGN.md`
- Canonical Vietnamese transit & UI terms: `GLOSSARY.md`
- Architecture Decision Records (trade-offs & superseded decisions): `docs/adr/`
