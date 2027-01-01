# TravelGo

Hệ thống tra cứu và tìm đường xe buýt hằng ngày tại TP.HCM gồm **ứng dụng Android** (`app/`), **Backend SQLite/Turso CMS API** (`backend/`) và **Web Admin CMS** (`admin-web/`) trong cùng một monorepo. Cơ sở dữ liệu quan hệ tại Backend là nguồn chân lý duy nhất cho **Bộ dữ liệu nền** (khởi tạo 118 tuyến phổ thông); ứng dụng Android tải gói snapshot `.zip` (~800 KB) kèm kiểm tra `SHA-256` ở lần mở đầu tiên, sau đó lưu cache cục bộ để tra cứu và tìm đường hoàn toàn ngoại tuyến mà không yêu cầu đăng nhập.

## Tính năng chính

- **Tra cứu tuyến & chi tiết lộ trình (Android)**: Tìm kiếm tuyến không dấu theo số hiệu, tên tuyến hoặc tên trạm; đánh dấu lưu tuyến yêu thích; xem bản đồ `Chiều đi` / `Chiều về` cùng vị trí xe buýt mô phỏng, giờ hoạt động, giá vé, giãn cách và danh sách trạm dừng.
- **Bản đồ & trạm gần (Android)**: Hiển thị các trạm quanh vị trí hiện tại trên nền OpenStreetMap, xem tuyến đi qua trạm kèm dự báo xe tới (ETA) mô phỏng, tìm trạm/tuyến/địa chỉ trực tiếp trên bản đồ và mở tìm đường nhanh.
- **Tìm đường A→B (Android)**: Cho phép chọn **Số tuyến tối đa** (`1 tuyến` đi thẳng hoặc `2 tuyến` tối đa 1 lần chuyển), tính tối đa 3 phương án sắp xếp theo `Ít chuyển` (`FEWEST_TRANSFERS`) kết hợp đường đi bộ thực tế (OSRM Foot chính + Valhalla dự phòng, cache cục bộ 30 ngày) và vẽ chi tiết từng chặng lên bản đồ.
- **Trạm & tuyến yêu thích (Android)**: Lưu cục bộ bằng Room v6 (`favorite_stops`, `favorite_routes`, `search_history`, `walk_route_cache`, `geocode_cache`; bảng `favorite_places` cũ đã gỡ bỏ qua `MIGRATION_5_6`). Tab **Yêu thích** tách riêng 2 mục `Trạm` và `Tuyến` có ô tìm kiếm nhanh; kèm **Lịch sử tìm đường** gần đây, **Hướng dẫn sử dụng** (biểu giá, quy tắc đi buýt, tính năng) và tuỳ chọn **Giao diện** `Theo hệ thống / Sáng / Tối`.
- **Đồng bộ Snapshot HTTP & ngoại tuyến (Android)**: Lần đầu khởi động hiển thị `InitialSyncScreen` tải gói dữ liệu từ Backend, đối chiếu `SHA-256` và cấu trúc trước khi kích hoạt; các lần sau mở ngay từ cache cục bộ và tự động kiểm tra bản mới ngầm (hỗ trợ kiểm tra thủ công trong **Cài đặt → Dữ liệu tuyến ngoại tuyến** và đổi URL server trong bản debug).
- **Quản trị dữ liệu & phát hành (Backend + Web Admin)**: Đăng nhập bảo vệ bằng mật khẩu quản trị, CRUD **Tuyến** (`DRAFT`/`PUBLISHED`/`ARCHIVED`), quản lý **Trạm** kéo-thả trực tiếp trên bản đồ OpenStreetMap, biên tập **Chiều tuyến** / **Lượt trạm** với **Auto-snap bám đường** và chỉnh tay đỉnh polyline, kiểm định toàn vẹn, **Publish** SemVer và **Rollback** một chạm.

## Công nghệ sử dụng

| Thành phần | Công nghệ |
| --- | --- |
| Android (`app/`) | Kotlin 2.2, AGP 9.4 (`minSdk = 26`, `targetSdk = 37`, `com.travelgo.app`), Jetpack Compose Material 3, Navigation Compose, Dagger Hilt (KSP), `osmdroid`, Room v6, DataStore Preferences, OkHttp, `kotlinx.serialization` |
| Backend (`backend/`) | Node.js (`>= 22.0`), TypeScript 5.8, Fastify 5 (`@fastify/static` same-origin SPA), `@libsql/client` (SQLite cục bộ / Turso Cloud), Zod, JSZip, Vitest |
| Web Admin (`admin-web/`) | React 19, Vite 6, TypeScript 5.8, Tailwind CSS 4 (`@theme` tokens), Leaflet (OpenStreetMap), React Router 7, Vitest + Testing Library |
| Kiểm thử Android | JUnit 4, OkHttp `MockWebServer`, Robolectric, Hilt Testing, Compose UI Test, Android Lint |

## Cấu trúc thư mục

```text
TravelGo/
├── .github/workflows/                        # CI 3 stack (ci.yml) & phát hành APK ký số (android-release.yml)
├── app/                                      # Ứng dụng Android (single-module Package-by-Feature)
│   ├── build.gradle.kts                      # Cấu hình build, API_BASE_URL & 4 Gradle guards
│   ├── proguard-rules.pro                    # Quy tắc R8/ProGuard cho bản phát hành
│   └── src/
│       ├── main/
│       │   ├── java/com/travelgo/app/
│       │   │   ├── TravelGoApplication.kt / MainActivity.kt  # Hilt root & điều phối InitialSyncScreen
│       │   │   ├── navigation/               # TravelGoAppEntry, MainScaffold, TravelGoBottomBar, TravelGoNavHost
│       │   │   ├── core/                     # model, domain, baseline, database, location, di, designsystem
│       │   │   └── feature/                  # 10 feature cô lập: home, map, routes, journey, favorites,
│       │   │                                 # placesearch, history, fareguide, dataupdate, settings
│       │   └── res/                          # Font Be Vietnam Pro, vector drawables & tài nguyên
│       ├── debug/                            # AndroidManifest (usesCleartextTraffic debug) & HiltTestActivity
│       ├── test/                             # Unit/Compose/Hilt tests, AssetDataRepository & 22 ca nghiệm thu
│       └── androidTest/                      # Kiểm thử tích hợp/hiệu năng trên thiết bị/máy ảo
├── backend/                                  # Backend SQLite/Turso CMS & Public Snapshot HTTP API
│   ├── .env.example                          # Mẫu biến môi trường (.env)
│   ├── seed/raw/                             # Dữ liệu nguồn gốc (.xyz) nạp khởi tạo 118 tuyến
│   ├── src/                                  # Fastify routes, auth, db, services (transit/, publishedDataset,
│   │                                         # validation, release, routingSnap), storage (createReleaseStorage)
│   └── test/                                 # Vitest integration tests (auth, CRUD, validation, snap, publish/rollback)
├── admin-web/                                # Web Admin CMS SPA (React + Leaflet)
│   └── src/                                  # api, components (ui/, stops/, releases/), hooks, pages, utils & tests
├── docs/
│   ├── adr/                                  # Quyết định kiến trúc (ADR 0001–0009)
│   ├── qa/acceptance-cases.md                # Bảng 22 ca nghiệm thu tìm đường chuẩn
│   ├── backend-admin.md                      # Hướng dẫn cài đặt, vận hành Backend & Web Admin
│   ├── production-deploy.md                  # Hướng dẫn triển khai & vận hành Production miễn phí ($0)
│   └── data-report.md                        # Báo cáo thống kê bộ dữ liệu nền 118 tuyến
├── scripts/
│   └── production-setup-wizard.sh            # Script wizard tương tác thiết lập hạ tầng Production ($0)
├── Dockerfile                                # Docker đa tầng gộp Backend CMS + Web Admin same-origin
├── render.yaml                               # Blueprint triển khai Render Free (nhánh main)
├── gradle/                                   # Version catalog (libs.versions.toml) & Gradle wrapper
├── AGENTS.md                                 # Hướng dẫn build & kiểm chứng cho monorepo
├── DESIGN.md                                 # Hệ thiết kế Material 3 & token Web Admin
├── GLOSSARY.md                               # Thuật ngữ chuẩn của hệ thống
└── README.md
```

## Cài đặt & khởi chạy

**Yêu cầu**:
- **Backend & Web Admin**: Node.js `>= 22.0`, npm.
- **Android**: Android Studio hỗ trợ AGP 9.4+, JDK 17+, thiết bị hoặc máy ảo Android 8.0+ (`API 26+`).

### 1. Khởi chạy Backend & nạp dữ liệu gốc (`1.0.0`)

```bash
cp backend/.env.example backend/.env
cd backend && npm ci && npm run seed && npm run dev
```

Backend mặc định lắng nghe tại `http://localhost:3001` (sẵn sàng phục vụ bản `1.0.0` tại `/api/releases/latest`).

### 2. Khởi chạy Web Admin

```bash
cd admin-web && npm ci && npm run dev
```

Mở `http://localhost:5173` và đăng nhập bằng `ADMIN_PASSWORD` trong `backend/.env`. Xem hướng dẫn vận hành chi tiết (API, Publish/Rollback, sao lưu SQLite, `ReleaseStorage` với GitHub Releases / S3 / R2) tại [docs/backend-admin.md](./docs/backend-admin.md).

### 3. Biên dịch & chạy ứng dụng Android

```bash
./gradlew :app:assembleDebug
# Hoặc cài trực tiếp lên máy ảo / thiết bị đang kết nối:
./gradlew :app:installDebug
```

- Bản **debug** mặc định kết nối tới `http://10.0.2.2:3001` (localhost máy host từ Android Emulator).
- Khi chạy trên thiết bị thật cùng Wi-Fi, truyền `-PTRAVELGO_API_BASE_URL=...`, đặt biến môi trường `TRAVELGO_API_BASE_URL`, khai báo `api.base.url=http://<LAN-IP>:3001` trong `local.properties`, hoặc đổi trực tiếp trong thẻ **Địa chỉ máy chủ (Debug)** trên `InitialSyncScreen` / **Cài đặt → Dữ liệu tuyến ngoại tuyến** (**Phiên bản dữ liệu**).

## Triển khai Production miễn phí ($0)

Hệ thống hỗ trợ triển khai Production **$0/tháng** (không cần thẻ tín dụng): **Render Free** (1 Docker container gộp Web Admin + Backend CMS tại `admin.<domain>`) + **Turso Cloud** (libSQL) + **GitHub Pages & Releases** (`data.<domain>`, 0 ms cold-start cho Android) + **GitHub Actions** tự build và ký số APK Release khi gắn tag `app-vX.Y.Z`.

- Chạy wizard thiết lập tương tác từng bước:
  ```bash
  ./scripts/production-setup-wizard.sh
  ```
- Xem tài liệu kiến trúc, bảng biến môi trường, quy trình phát hành `dataset-v*` / `app-v*`, xoay khóa và sao lưu tại [docs/production-deploy.md](./docs/production-deploy.md) (xem thêm [scripts/production-setup-wizard.sh](./scripts/production-setup-wizard.sh)).

## Kiểm thử

- **Backend**:
  ```bash
  cd backend && npm run typecheck && npm test && npm run build
  ```
- **Web Admin**:
  ```bash
  cd admin-web && npm run typecheck && npm test && npm run build
  ```
- **Android** (unit/Compose/Hilt tests, 22 ca nghiệm thu, Android Lint, 4 Gradle guards `verifyDomainPurity`, `verifyUiAntiSlop`, `verifyFeatureIsolation`, `verifyReleaseApiBaseUrl`, đóng gói APK Debug/Release & biên dịch `androidTest`):
  ```bash
  ./gradlew check :app:assembleDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin
  ```
- **Kiểm thử tích hợp trên thiết bị/máy ảo kết nối**:
  ```bash
  ./gradlew :app:connectedDebugAndroidTest
  ```

## Dữ liệu nền & ghi công

- Bộ dữ liệu khởi tạo (`1.0.0`) gồm **118 tuyến phổ thông** đầy đủ dữ liệu (đã lọc bỏ 11 tuyến đặc biệt hoặc thiếu dữ liệu), **236 chiều tuyến**, **4.279 trạm** và **9.888 lượt trạm** (xem [docs/data-report.md](./docs/data-report.md)).
- Ứng dụng không theo dõi vị trí xe thời gian thực từ máy chủ; vị trí xe buýt đang di chuyển, ETA và mọi thời lượng chuyến đi đều được tính ước tính tất định trên thiết bị từ bộ dữ liệu nền phục vụ học tập và nghiên cứu.
- Thành viên thực hiện: Minh Đức ([@mduc204](https://github.com/mduc204)), LeeYooDak ([@didatium](https://github.com/didatium)), Phan Tất Dũng ([@phantatdung233](https://github.com/phantatdung233)).
- Bản đồ và dữ liệu địa chỉ sử dụng nguồn từ OpenStreetMap (`© OpenStreetMap contributors`), tuân thủ [OSM Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/) và [Nominatim Usage Policy](https://operations.osmfoundation.org/policies/nominatim/).
